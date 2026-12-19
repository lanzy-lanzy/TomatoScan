package com.ml.tomatoscan.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.ml.tomatoscan.data.DiseaseKnowledgeBase
import com.ml.tomatoscan.ml.ClassificationResult
import com.ml.tomatoscan.models.DiagnosticReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Offline secondary AI provider backed by a locally installed Llama runtime
 * (Ollama `/api/generate` or llama.cpp OpenAI-compatible `/v1/chat/completions` on localhost).
 *
 * Runs strictly on [Dispatchers.IO] with bounded connect/read timeouts so local inference
 * never blocks the Android UI thread.
 */
class LocalLlamaProvider(
    context: Context,
    private val config: LlamaConfig = LlamaConfig(context),
    private val detector: LlamaRuntimeDetector = LlamaRuntimeDetector(context, config)
) : DiagnosticAiProvider {

    override val providerType: AiProviderType = AiProviderType.LOCAL_LLAMA

    suspend fun getAvailability(): LlamaAvailability = detector.detect()

    override suspend fun isAvailable(): Boolean = detector.detect().isReady

    override suspend fun generateDiagnosticReport(
        croppedLeaf: Bitmap,
        classification: ClassificationResult
    ): AiProviderResult<DiagnosticReport> = withContext(Dispatchers.IO) {
        val availability = detector.detect()
        if (!availability.isReady || availability.resolvedModelName == null) {
            val category = if (!availability.hardwareProfile.isSuitableForLocalLlama) {
                AiErrorCategory.HARDWARE_UNSUPPORTED
            } else {
                AiErrorCategory.MODEL_UNAVAILABLE
            }
            return@withContext AiProviderResult.Failure(
                error = AiProviderError(
                    category = category,
                    userMessage = availability.detailMessage,
                    isFallbackEligible = true
                ),
                provider = AiProviderType.LOCAL_LLAMA
            )
        }

        val modelName = availability.resolvedModelName
        val prompt = buildDiagnosticPrompt(classification)
        val baseUrl = config.getEndpointUrl()

        try {
            val rawResponse = when (availability.apiType) {
                LlamaRuntimeApiType.OLLAMA -> callOllamaGenerate(baseUrl, modelName, prompt)
                LlamaRuntimeApiType.OPENAI_COMPATIBLE -> callOpenAiChat(baseUrl, modelName, prompt)
                LlamaRuntimeApiType.NONE -> null
            }

            if (rawResponse.isNullOrBlank() || rawResponse.length < 40) {
                return@withContext AiProviderResult.Failure(
                    error = AiProviderError(
                        category = AiErrorCategory.INVALID_RESPONSE,
                        userMessage = "Local Llama returned an incomplete diagnostic report.",
                        isFallbackEligible = true
                    ),
                    provider = AiProviderType.LOCAL_LLAMA
                )
            }

            val report = parseReport(rawResponse.trim(), classification, modelName)
            AiProviderResult.Success(
                data = report,
                provider = AiProviderType.LOCAL_LLAMA,
                notice = "Generated offline using Local Llama ($modelName)"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Local Llama inference failed: ${e::class.simpleName}")
            AiProviderResult.Failure(
                error = AiErrorClassifier.classify(e),
                provider = AiProviderType.LOCAL_LLAMA
            )
        }
    }

    override suspend fun validateIsTomatoLeaf(bitmap: Bitmap): AiProviderResult<Pair<Boolean, String>> {
        // Standard local Llama text models are non-multimodal; on-device YOLOv11 handles visual leaf detection.
        return AiProviderResult.Failure(
            error = AiProviderError(
                category = AiErrorCategory.MODEL_UNAVAILABLE,
                userMessage = "Local Llama does not perform image pre-validation; on-device YOLOv11 handles leaf detection.",
                isFallbackEligible = false
            ),
            provider = AiProviderType.LOCAL_LLAMA
        )
    }

    private fun buildDiagnosticPrompt(classification: ClassificationResult): String {
        val disease = classification.diseaseClass.displayName
        val confidencePct = String.format(Locale.US, "%.1f%%", classification.confidence * 100f)
        val guidance = DiseaseKnowledgeBase.forDisease(disease)

        return """
            You are an agricultural plant pathology assistant running offline.
            An on-device YOLOv11 model classified a tomato leaf as:
            - Disease: $disease (${guidance.scientificName})
            - Confidence: $confidencePct
            - Known visual reference: ${guidance.symptoms}
            - Reference management: ${guidance.managementSummary}

            Write a concise, formal 3-5 sentence diagnostic report:
            1. Start with: Based on the image analysis, the tomato leaf is identified as **$disease**.
            2. Summarize the characteristic symptoms.
            3. State the confidence assessment ($confidencePct).
            4. Give actionable field management recommendations.
            Do not add conversational filler or bullet lists.
        """.trimIndent()
    }

    private fun callOllamaGenerate(baseUrl: String, modelName: String, prompt: String): String? {
        val payload = JSONObject().apply {
            put("model", modelName)
            put("prompt", prompt)
            put("stream", false)
            put("options", JSONObject().apply {
                put("temperature", 0.0)
                put("num_predict", 220)
            })
        }
        val body = httpPostJson("$baseUrl/api/generate", payload.toString()) ?: return null
        return JSONObject(body).optString("response", "").trim()
    }

    private fun callOpenAiChat(baseUrl: String, modelName: String, prompt: String): String? {
        val payload = JSONObject().apply {
            put("model", modelName)
            put("temperature", 0.0)
            put("max_tokens", 220)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }
        val body = httpPostJson("$baseUrl/v1/chat/completions", payload.toString()) ?: return null
        val choices = JSONObject(body).optJSONArray("choices") ?: return null
        if (choices.length() == 0) return null
        return choices.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content", "")
            ?.trim()
    }

    private fun httpPostJson(urlString: String, jsonBody: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = LlamaConfig.INFERENCE_CONNECT_TIMEOUT_MS
                readTimeout = LlamaConfig.INFERENCE_READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            connection.outputStream.use { os ->
                os.write(jsonBody.toByteArray(Charsets.UTF_8))
            }
            if (connection.responseCode in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseReport(
        fullReport: String,
        classification: ClassificationResult,
        modelName: String
    ): DiagnosticReport {
        val diseaseName = classification.diseaseClass.displayName
        val guidance = DiseaseKnowledgeBase.forDisease(diseaseName)
        val confidencePct = String.format(Locale.US, "%.1f%%", classification.confidence * 100f)

        val sentences = fullReport.split(". ").map { it.trim() }.filter { it.isNotEmpty() }
        val symptoms = sentences.getOrNull(1) ?: guidance.symptoms
        val recommendation = sentences.lastOrNull()?.takeIf { it.length > 20 } ?: guidance.managementSummary

        return DiagnosticReport(
            diseaseName = diseaseName,
            observedSymptoms = symptoms,
            confidenceLevel = "On-device YOLOv11 confidence: $confidencePct (Offline Local Llama: $modelName)",
            managementRecommendation = recommendation,
            fullReport = fullReport,
            isUncertain = classification.confidence < 0.5f,
            timestamp = System.currentTimeMillis(),
            modelVersion = "llama-offline:$modelName",
            aiProvider = "${AiProviderType.LOCAL_LLAMA.displayName} ($modelName)"
        )
    }

    companion object {
        private const val TAG = "LocalLlamaProvider"
    }
}
