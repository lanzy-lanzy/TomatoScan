package com.ml.tomatoscan.data

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.google.ai.client.generativeai.type.generationConfig
import com.ml.tomatoscan.BuildConfig
import com.ml.tomatoscan.ai.AiErrorCategory
import com.ml.tomatoscan.ai.AiErrorClassifier
import com.ml.tomatoscan.ai.AiProviderError
import com.ml.tomatoscan.ai.AiProviderResult
import com.ml.tomatoscan.ai.AiProviderType
import com.ml.tomatoscan.ai.AndroidConnectivityChecker
import com.ml.tomatoscan.ai.ConnectivityChecker
import com.ml.tomatoscan.ai.DiagnosticAiProvider
import com.ml.tomatoscan.config.GeminiConfig
import com.ml.tomatoscan.ml.ClassificationResult
import com.ml.tomatoscan.models.DiagnosticReport
import com.ml.tomatoscan.models.DiseaseClass
import com.ml.tomatoscan.security.CredentialSanitizer
import com.ml.tomatoscan.security.CredentialStore
import com.ml.tomatoscan.security.SecureCredentialManager
import com.ml.tomatoscan.utils.ImagePreprocessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class TomatoAnalysisResult(
    val diseaseDetected: String,
    val confidence: Float,
    val severity: String,
    val description: String,
    val recommendations: List<String>,
    val treatmentOptions: List<String>,
    val preventionMeasures: List<String>
)

/**
 * Google Gemini AI client implementing [DiagnosticAiProvider].
 *
 * Security & Reliability:
 * - Decrypts the user-configured Gemini API key on-demand from [CredentialStore]
 *   (Android Keystore AES-256-GCM) only when making authenticated requests.
 * - Never embeds or reads plaintext API keys from BuildConfig or static singletons.
 * - Sanitizes all log and error messages to prevent accidental credential leakage.
 * - Enforces explicit request timeouts ([GeminiConfig.TIMEOUT_MS]) and bounded
 *   exponential backoff retries for transient failures only (never retries auth errors).
 */
class GeminiApi(
    private val context: Context,
    private val credentialStore: CredentialStore = SecureCredentialManager(context),
    private val connectivityChecker: ConnectivityChecker = AndroidConnectivityChecker(context)
) : DiagnosticAiProvider {

    private val analysisCache = AnalysisCache(context)

    override val providerType: AiProviderType = AiProviderType.GEMINI

    companion object {
        private const val TAG = "GeminiApi"
        private const val MODEL_VERSION = "1.0.0"
    }

    /**
     * Instantiates a [GenerativeModel] using the on-demand decrypted API key.
     * Returns null if no valid API key is configured.
     */
    private fun createModelOnDemand(apiKey: String): GenerativeModel {
        return GenerativeModel(
            modelName = GeminiConfig.MODEL_NAME,
            apiKey = apiKey,
            generationConfig = generationConfig {
                temperature = GeminiConfig.TEMPERATURE
                topK = GeminiConfig.TOP_K
                topP = GeminiConfig.TOP_P
            }
        )
    }

    /**
     * Executes a Gemini API block with on-demand key decryption, explicit timeout,
     * bounded retry for transient failures, and strict error classification/sanitization.
     */
    private suspend fun <T> executeAuthenticatedRequest(
        block: suspend (GenerativeModel) -> T
    ): AiProviderResult<T> = withContext(Dispatchers.IO) {
        val apiKey = credentialStore.getGeminiApiKey()
        if (apiKey.isNullOrBlank()) {
            return@withContext AiProviderResult.Failure(
                error = AiProviderError(
                    category = AiErrorCategory.MODEL_UNAVAILABLE,
                    userMessage = "Gemini API key is not configured.",
                    isFallbackEligible = true
                ),
                provider = AiProviderType.GEMINI
            )
        }

        if (!connectivityChecker.isNetworkAvailable()) {
            return@withContext AiProviderResult.Failure(
                error = AiProviderError(
                    category = AiErrorCategory.CONNECTIVITY,
                    userMessage = "Internet connection unavailable.",
                    isFallbackEligible = true
                ),
                provider = AiProviderType.GEMINI
            )
        }

        val model = try {
            createModelOnDemand(apiKey)
        } catch (e: Exception) {
            val classified = AiErrorClassifier.classify(e, knownSecret = apiKey)
            Log.e(TAG, "Failed to initialize Gemini client: ${classified.sanitizedDetail}")
            return@withContext AiProviderResult.Failure(classified, AiProviderType.GEMINI)
        }

        var lastError: AiProviderError? = null
        var attempt = 0
        var backoffMs = GeminiConfig.INITIAL_RETRY_DELAY_MS

        while (attempt <= GeminiConfig.MAX_RETRIES) {
            try {
                val result = withTimeout(GeminiConfig.TIMEOUT_MS) {
                    block(model)
                }
                return@withContext AiProviderResult.Success(result, AiProviderType.GEMINI)
            } catch (e: Exception) {
                val classified = AiErrorClassifier.classify(e, knownSecret = apiKey)
                lastError = classified
                Log.w(
                    TAG,
                    "Gemini request failed (attempt ${attempt + 1}/${GeminiConfig.MAX_RETRIES + 1}, " +
                        "category=${classified.category}): ${classified.sanitizedDetail}"
                )

                // Never retry authentication, quota, or non-transient failures
                if (!AiErrorClassifier.isRetryable(classified) || attempt >= GeminiConfig.MAX_RETRIES) {
                    break
                }
                delay(backoffMs)
                backoffMs *= 2
                attempt++
            }
        }

        AiProviderResult.Failure(
            error = lastError ?: AiProviderError(
                category = AiErrorCategory.UNKNOWN,
                userMessage = "Gemini API request failed.",
                isFallbackEligible = true
            ),
            provider = AiProviderType.GEMINI
        )
    }

    /**
     * Checks if the Gemini service is available:
     * automatically enabled when a valid non-empty API key is configured AND network is available.
     */
    fun isAvailableSync(): Boolean {
        if (!GeminiConfig.isEnabled(credentialStore)) {
            return false
        }
        return connectivityChecker.isNetworkAvailable()
    }

    override suspend fun isAvailable(): Boolean = isAvailableSync()

    /**
     * Generates a formal diagnostic report via [DiagnosticAiProvider] contract.
     */
    override suspend fun generateDiagnosticReport(
        croppedLeaf: Bitmap,
        classification: ClassificationResult
    ): AiProviderResult<DiagnosticReport> = withContext(Dispatchers.IO) {
        if (classification.confidence < 0.5f) {
            val uncertain = createUncertainReport(
                "Low classification confidence (${String.format(Locale.US, "%.1f%%", classification.confidence * 100)})"
            )
            return@withContext AiProviderResult.Success(uncertain, AiProviderType.GEMINI)
        }

        val prompt = createFormalDiagnosticPrompt(classification)
        val inputContent = content {
            image(croppedLeaf)
            text(prompt)
        }

        when (val responseResult = executeAuthenticatedRequest { model -> model.generateContent(inputContent) }) {
            is AiProviderResult.Success -> {
                val responseText = responseResult.data.text ?: ""
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Received diagnostic report (${responseText.length} chars)")
                }
                val parsed = parseDiagnosticReport(responseText, classification)
                if (parsed != null) {
                    AiProviderResult.Success(parsed, AiProviderType.GEMINI)
                } else {
                    AiProviderResult.Failure(
                        error = AiProviderError(
                            category = AiErrorCategory.INVALID_RESPONSE,
                            userMessage = "Gemini returned an incomplete diagnostic report.",
                            isFallbackEligible = true
                        ),
                        provider = AiProviderType.GEMINI
                    )
                }
            }
            is AiProviderResult.Failure -> responseResult
        }
    }

    /**
     * Pre-validates if the image contains a tomato leaf before running YOLO detection.
     */
    override suspend fun validateIsTomatoLeaf(bitmap: Bitmap): AiProviderResult<Pair<Boolean, String>> =
        withContext(Dispatchers.IO) {
            val smallBitmap = Bitmap.createScaledBitmap(bitmap, 512, 512, true)
            try {
                val prompt = """
                    You are an expert botanist. Analyze this image and answer with ONLY "YES" or "NO":

                    Is this image a photograph of a tomato plant leaf?

                    Answer YES if:
                    - The image shows a tomato leaf (healthy or diseased)
                    - The leaf is clearly visible and recognizable as a tomato leaf

                    Answer NO if:
                    - The image shows a different type of plant
                    - The image shows non-plant objects (hands, keyboards, furniture, etc.)
                    - The image is too blurry or unclear to identify
                    - The image shows something other than a leaf

                    Respond with ONLY one word: YES or NO
                """.trimIndent()

                val inputContent = content {
                    image(smallBitmap)
                    text(prompt)
                }

                when (val responseResult = executeAuthenticatedRequest { model -> model.generateContent(inputContent) }) {
                    is AiProviderResult.Success -> {
                        val responseText = responseResult.data.text?.trim()?.uppercase(Locale.US) ?: ""
                        val isTomatoLeaf = responseText.contains("YES")
                        val reason = if (isTomatoLeaf) {
                            "Gemini confirmed: Image contains a tomato leaf"
                        } else {
                            "Gemini rejected: Image does not appear to be a tomato leaf"
                        }
                        AiProviderResult.Success(Pair(isTomatoLeaf, reason), AiProviderType.GEMINI)
                    }
                    is AiProviderResult.Failure -> responseResult
                }
            } finally {
                if (!smallBitmap.isRecycled && smallBitmap !== bitmap) {
                    smallBitmap.recycle()
                }
            }
        }

    /**
     * Legacy helper retained for backward compatibility with older callers.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    suspend fun analyzeTomatoLeaf(bitmap: Bitmap): TomatoAnalysisResult = withContext(Dispatchers.IO) {
        val cachedResult = analysisCache.getCachedResult(bitmap)
        if (cachedResult != null) {
            return@withContext cachedResult
        }

        val preprocessedBitmap = ImagePreprocessor.preprocessForAnalysis(bitmap)
        val prompt = """
            You are an expert agricultural plant pathologist with specialized training in tomato diseases.
            Analyze this tomato leaf image and respond ONLY in valid JSON with fields:
            diseaseDetected, confidence, severity, description, recommendations, treatmentOptions, preventionMeasures.
        """.trimIndent()

        val inputContent = content {
            image(preprocessedBitmap)
            text(prompt)
        }

        when (val responseResult = executeAuthenticatedRequest { model -> model.generateContent(inputContent) }) {
            is AiProviderResult.Success -> {
                try {
                    val responseText = responseResult.data.text ?: "{}"
                    val cleanedResponse = cleanJsonResponse(responseText)
                    val jsonResponse = JSONObject(cleanedResponse)

                    val result = TomatoAnalysisResult(
                        diseaseDetected = jsonResponse.optString("diseaseDetected", "Unknown"),
                        confidence = jsonResponse.optDouble("confidence", 0.0).toFloat(),
                        severity = jsonResponse.optString("severity", "Unknown"),
                        description = jsonResponse.optString("description", "No description available"),
                        recommendations = parseJsonArray(jsonResponse.optJSONArray("recommendations")),
                        treatmentOptions = parseJsonArray(jsonResponse.optJSONArray("treatmentOptions")),
                        preventionMeasures = parseJsonArray(jsonResponse.optJSONArray("preventionMeasures"))
                    )
                    analysisCache.cacheResult(bitmap, result)
                    result
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to parse Gemini JSON: ${CredentialSanitizer.sanitize(e.message)}")
                    errorAnalysisResult("Unable to parse AI response.")
                }
            }
            is AiProviderResult.Failure -> errorAnalysisResult(responseResult.error.userMessage)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    suspend fun analyzeImage(bitmap: Bitmap): Pair<String, Float> {
        val result = analyzeTomatoLeaf(bitmap)
        val quality = when {
            result.diseaseDetected.equals("Healthy", ignoreCase = true) -> "Excellent"
            result.severity.equals("Mild", ignoreCase = true) -> "Good"
            result.severity.equals("Moderate", ignoreCase = true) -> "Fair"
            else -> "Poor"
        }
        return Pair(quality, result.confidence)
    }

    private fun errorAnalysisResult(message: String): TomatoAnalysisResult = TomatoAnalysisResult(
        diseaseDetected = "Analysis Error",
        confidence = 0f,
        severity = "Unknown",
        description = message,
        recommendations = listOf("Please try again with a clearer image", "Ensure good lighting conditions"),
        treatmentOptions = listOf("Consult with a local agricultural expert"),
        preventionMeasures = listOf("Regular monitoring", "Proper plant spacing", "Good air circulation")
    )

    private fun cleanJsonResponse(response: String): String {
        var cleaned = response.trim()
        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')
        if (firstBrace != -1 && lastBrace != -1 && lastBrace > firstBrace) {
            cleaned = cleaned.substring(firstBrace, lastBrace + 1)
        }
        return cleaned
    }

    private fun parseJsonArray(jsonArray: JSONArray?): List<String> {
        if (jsonArray == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until jsonArray.length()) {
            list.add(jsonArray.optString(i, ""))
        }
        return list.filter { it.isNotBlank() }
    }

    private fun createFormalDiagnosticPrompt(preliminaryResult: ClassificationResult): String {
        val diseaseClass = preliminaryResult.diseaseClass
        val confidence = String.format(Locale.US, "%.1f%%", preliminaryResult.confidence * 100)

        return """
            You are a plant pathology expert specializing in tomato leaf diseases.

            A TensorFlow Lite model has analyzed this tomato leaf image and predicted:
            - Disease: ${diseaseClass.displayName}
            - Confidence: $confidence

            Your task is to validate this prediction and generate a formal diagnostic report.

            REPORT STRUCTURE (3-5 sentences):
            1. Disease Identification: Start with "Based on the image analysis, the tomato leaf is identified as **[Disease Name]**."
            2. Observed Symptoms: Describe the specific visual symptoms you observe (e.g., lesion patterns, discoloration, texture).
            3. Confidence Assessment: State your confidence level in this diagnosis (e.g., "High confidence", "Moderate confidence").
            4. Management Recommendation: Provide specific management or treatment recommendations.

            FORMATTING REQUIREMENTS:
            - Use bold formatting (**Disease Name**) for the disease name
            - Write in formal, academic tone
            - Be concise: 3-5 sentences total
            - Do not use conversational language
            - Focus on observable evidence

            Generate the formal diagnostic report now:
        """.trimIndent()
    }

    private fun parseDiagnosticReport(
        responseText: String,
        preliminaryResult: ClassificationResult
    ): DiagnosticReport? {
        return try {
            val fullReport = responseText.trim()
            if (fullReport.length < 50) return null

            val diseaseNameRegex = """\*\*([^*]+)\*\*""".toRegex()
            val diseaseName = diseaseNameRegex.find(fullReport)
                ?.groupValues?.get(1)?.trim()
                ?: preliminaryResult.diseaseClass.displayName

            val sentences = fullReport.split(". ").map { it.trim() }.filter { it.isNotEmpty() }

            DiagnosticReport(
                diseaseName = diseaseName,
                observedSymptoms = extractObservedSymptoms(sentences),
                confidenceLevel = extractConfidenceLevel(sentences),
                managementRecommendation = extractManagementRecommendation(sentences),
                fullReport = fullReport,
                isUncertain = false,
                timestamp = System.currentTimeMillis(),
                modelVersion = "${GeminiConfig.MODEL_NAME} ($MODEL_VERSION)",
                aiProvider = AiProviderType.GEMINI.displayName
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing diagnostic report: ${CredentialSanitizer.sanitize(e.message)}")
            null
        }
    }

    private fun extractObservedSymptoms(sentences: List<String>): String {
        val symptomKeywords = listOf("exhibit", "show", "display", "observe", "lesion", "spot", "discolor", "pattern")
        return sentences.find { sentence ->
            symptomKeywords.any { keyword -> sentence.contains(keyword, ignoreCase = true) }
        } ?: "Visual symptoms consistent with the identified disease."
    }

    private fun extractConfidenceLevel(sentences: List<String>): String {
        val confidenceKeywords = listOf("confidence", "certain", "likely", "probable")
        return sentences.find { sentence ->
            confidenceKeywords.any { keyword -> sentence.contains(keyword, ignoreCase = true) }
        } ?: "Moderate confidence based on visual analysis."
    }

    private fun extractManagementRecommendation(sentences: List<String>): String {
        val actionKeywords = listOf("recommend", "apply", "remove", "treat", "spray", "prune", "improve")
        return sentences.findLast { sentence ->
            actionKeywords.any { keyword -> sentence.contains(keyword, ignoreCase = true) }
        } ?: "Consult with agricultural expert for specific treatment recommendations."
    }

    private fun createUncertainReport(reason: String): DiagnosticReport {
        val fullReport = "The analysis result is **Uncertain** due to poor image quality, lighting, or focus. A clearer photo is recommended for a more reliable diagnosis."
        return DiagnosticReport(
            diseaseName = "Uncertain",
            observedSymptoms = "Unable to clearly identify symptoms due to image quality issues.",
            confidenceLevel = "Low confidence - $reason",
            managementRecommendation = "Please capture a clearer image with better lighting and focus for accurate diagnosis.",
            fullReport = fullReport,
            isUncertain = true,
            timestamp = System.currentTimeMillis(),
            modelVersion = MODEL_VERSION,
            aiProvider = AiProviderType.GEMINI.displayName
        )
    }
}
