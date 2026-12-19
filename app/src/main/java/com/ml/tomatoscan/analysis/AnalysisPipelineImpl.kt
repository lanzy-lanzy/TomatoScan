package com.ml.tomatoscan.analysis

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.ml.tomatoscan.ai.AiErrorCategory
import com.ml.tomatoscan.ai.AiProviderResult
import com.ml.tomatoscan.ai.AiProviderRouter
import com.ml.tomatoscan.ai.AiProviderType
import com.ml.tomatoscan.ai.AndroidConnectivityChecker
import com.ml.tomatoscan.ai.AndroidHardwareChecker
import com.ml.tomatoscan.ai.LlamaConfig
import com.ml.tomatoscan.ai.LlamaRuntimeDetector
import com.ml.tomatoscan.ai.LocalLlamaProvider
import com.ml.tomatoscan.data.GeminiApi
import com.ml.tomatoscan.data.ResultCache
import com.ml.tomatoscan.ml.ClassificationResult
import com.ml.tomatoscan.ml.DetectionResult
import com.ml.tomatoscan.ml.DiseaseClassifier
import com.ml.tomatoscan.ml.LeafDetector
import com.ml.tomatoscan.models.AnalysisError
import com.ml.tomatoscan.models.DiagnosticReport
import com.ml.tomatoscan.security.SecureCredentialManager
import com.ml.tomatoscan.utils.ImageQualityValidator
import com.ml.tomatoscan.utils.ModelPerformanceMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Implementation of the complete tomato leaf analysis pipeline.
 * 
 * This class orchestrates the three-stage analysis process:
 * 1. YOLOv11 leaf detection and cropping
 * 2. TFLite disease classification
 * 3. Intelligent AI report generation via [AiProviderRouter] (Google Gemini primary -> Local Llama offline fallback -> On-device knowledge base)
 * 
 * The pipeline includes comprehensive error handling, result caching for consistency,
 * and performance monitoring.
 * 
 * @property context Android application context
 * @property leafDetector YOLOv11 leaf detection service
 * @property diseaseClassifier TFLite disease classification service
 * @property geminiApi Gemini AI diagnostic report generation service
 * @property resultCache Cache for storing and retrieving analysis results
 * @property aiProviderRouter Optional pre-configured AI provider router (defaults to Gemini -> Local Llama)
 */
class AnalysisPipelineImpl(
    private val context: Context,
    private val leafDetector: LeafDetector,
    private val diseaseClassifier: DiseaseClassifier,
    private val geminiApi: GeminiApi,
    private val resultCache: ResultCache,
    aiProviderRouter: AiProviderRouter? = null
) : AnalysisPipeline {

    private val router: AiProviderRouter = aiProviderRouter ?: run {
        val llamaConfig = LlamaConfig(context)
        val llamaDetector = LlamaRuntimeDetector(context, llamaConfig, AndroidHardwareChecker(context))
        val localLlama = LocalLlamaProvider(context, llamaConfig, llamaDetector)
        AiProviderRouter(
            credentialStore = SecureCredentialManager(context),
            connectivityChecker = AndroidConnectivityChecker(context),
            primaryProvider = geminiApi,
            secondaryProvider = localLlama,
            hardwareProfileProvider = AndroidHardwareChecker(context),
            llamaDetailProvider = { llamaDetector.detect().detailMessage }
        )
    }
    
    companion object {
        private const val TAG = "AnalysisPipeline"
        private const val CONFIDENCE_THRESHOLD = 0.5f
    }
    
    /**
     * Executes the complete analysis pipeline with all three stages.
     * 
     * Requirements addressed:
     * - 1.1: Process images through YOLOv11 detector to identify and crop leaf regions
     * - 1.2: Pass cropped image to TFLite classifier for preliminary disease prediction
     * - 2.1: Classify disease from validated set of conditions
     * - 3.1: Gemini receives cropped image and preliminary classification for validation
     * - 1.5: Complete pipeline within 5 seconds per image
     * - 2.5: Execute TFLite inference within 2 seconds
     */
    override suspend fun analyze(inputImage: Bitmap): AnalysisResult = withContext(Dispatchers.Default) {
        val startTime = System.currentTimeMillis()
        
        try {
            Log.d(TAG, "Starting analysis pipeline...")
            
            // Check cache first for consistency
            val cachedReport = resultCache.getCachedResult(inputImage)
            if (cachedReport != null) {
                Log.d(TAG, "Returning cached result for consistency")
                val processingTime = System.currentTimeMillis() - startTime
                // Note: We don't have detection/classification results from cache,
                // but we have the final report which is what matters for consistency
                // Return as a special success case with null intermediate results
                return@withContext AnalysisResult(
                    success = true,
                    detectionResult = null,
                    classificationResult = null,
                    diagnosticReport = cachedReport,
                    error = null,
                    processingTimeMs = processingTime
                )
            }
            
            // Stage 0: Validate image quality
            Log.d(TAG, "Stage 0: Validating image quality...")
            val qualityReport = ImageQualityValidator.validateImageQuality(inputImage)
            if (!qualityReport.isValid) {
                val error = AnalysisError.PoorImageQuality(qualityReport.issues)
                AnalysisErrorHandler.logError(error, mapOf(
                    "stage" to "quality_validation",
                    "imageWidth" to inputImage.width,
                    "imageHeight" to inputImage.height,
                    "qualityScore" to qualityReport.score
                ))
                val processingTime = System.currentTimeMillis() - startTime
                return@withContext AnalysisResult.failure(
                    error = error,
                    processingTimeMs = processingTime
                )
            }
            
            // Stage 0.5: Automatic Gemini pre-validation when API key is configured & online
            val preValidationStartTime = System.currentTimeMillis()
            when (val preValidationResult = router.validateIsTomatoLeaf(inputImage)) {
                is AiProviderResult.Success -> {
                    val (isTomatoLeaf, reason) = preValidationResult.data
                    val preValidationTime = System.currentTimeMillis() - preValidationStartTime
                    Log.d(TAG, "Gemini pre-validation completed in ${preValidationTime}ms: $reason")
                    if (!isTomatoLeaf) {
                        val error = AnalysisError.NoLeafDetected()
                        AnalysisErrorHandler.logError(error, mapOf(
                            "stage" to "gemini_pre_validation",
                            "reason" to reason,
                            "preValidationTime" to preValidationTime,
                            "imageWidth" to inputImage.width,
                            "imageHeight" to inputImage.height
                        ))
                        val processingTime = System.currentTimeMillis() - startTime
                        return@withContext AnalysisResult.failure(
                            error = error,
                            processingTimeMs = processingTime
                        )
                    }
                }
                is AiProviderResult.Failure -> {
                    Log.w(TAG, "Gemini pre-validation skipped due to ${preValidationResult.error.category}; proceeding with on-device YOLOv11")
                }
                null -> {
                    Log.d(TAG, "Gemini pre-validation skipped (API key not configured or device offline)")
                }
            }
            
            // Stage 1: YOLOv11 leaf detection and cropping (single inference pass)
            Log.d(TAG, "Stage 1: Detecting and cropping leaf...")
            val detectionStartTime = System.currentTimeMillis()
            
            val detections = leafDetector.detectLeaves(inputImage)
            val detectionResult = detections.firstOrNull()
            val croppedLeaf = detectionResult?.croppedBitmap
            if (detectionResult == null || croppedLeaf == null) {
                val error = AnalysisError.NoLeafDetected()
                AnalysisErrorHandler.logError(error, mapOf(
                    "stage" to "leaf_detection",
                    "imageWidth" to inputImage.width,
                    "imageHeight" to inputImage.height,
                    "detectionTime" to (System.currentTimeMillis() - detectionStartTime)
                ))
                val processingTime = System.currentTimeMillis() - startTime
                return@withContext AnalysisResult.failure(
                    error = error,
                    processingTimeMs = processingTime
                )
            }
            
            val detectionTime = System.currentTimeMillis() - detectionStartTime
            Log.d(TAG, "Leaf detected and cropped in ${detectionTime}ms, confidence: ${detectionResult.confidence}")
            
            // Validate that the detected object is actually a tomato leaf
            // The YOLO model is trained ONLY on tomato leaves, so low confidence means it's not a tomato leaf
            if (detectionResult.confidence < 0.6f) {
                val error = AnalysisError.NoLeafDetected()
                AnalysisErrorHandler.logError(error, mapOf(
                    "stage" to "leaf_validation",
                    "reason" to "Not a tomato leaf - detection confidence too low",
                    "confidence" to detectionResult.confidence,
                    "threshold" to 0.6f,
                    "imageWidth" to inputImage.width,
                    "imageHeight" to inputImage.height
                ))
                val processingTime = System.currentTimeMillis() - startTime
                return@withContext AnalysisResult.failure(
                    error = error,
                    processingTimeMs = processingTime
                )
            }
            
            // Stage 2: Extract disease classification directly from on-device TFLite (YOLOv11) output
            Log.d(TAG, "Stage 2: Extracting disease classification from on-device TFLite detection...")
            val classificationStartTime = System.currentTimeMillis()
            
            // ALWAYS use class probabilities from the on-device TFLite YOLO model (tomato_yolo11s_best.tflite)
            val classificationResult = if (detectionResult.classProbabilities != null && detectionResult.classProbabilities.isNotEmpty()) {
                Log.d(TAG, "Using on-device TFLite class probabilities for classification")
                extractClassificationFromDetection(detectionResult)
            } else {
                Log.e(TAG, "TFLite YOLO detection missing class probabilities - this should not happen!")
                throw IllegalStateException("TFLite YOLO model did not provide class probabilities")
            }
            
            val classificationTime = System.currentTimeMillis() - classificationStartTime
            Log.d(TAG, "TFLite disease classified in ${classificationTime}ms: ${classificationResult.diseaseClass.displayName}, confidence: ${classificationResult.confidence}")
            
            // Preserve the on-device TFLite classification & confidence as the authoritative result
            val finalClassificationResult = classificationResult
            
            // Check if confidence is too low
            if (finalClassificationResult.confidence < CONFIDENCE_THRESHOLD) {
                val error = AnalysisError.LowConfidence(finalClassificationResult.confidence)
                AnalysisErrorHandler.logError(error, mapOf(
                    "stage" to "classification",
                    "diseaseClass" to finalClassificationResult.diseaseClass.displayName,
                    "confidence" to finalClassificationResult.confidence,
                    "threshold" to CONFIDENCE_THRESHOLD,
                    "classificationTime" to classificationTime
                ))
                val processingTime = System.currentTimeMillis() - startTime
                return@withContext AnalysisResult.failure(
                    error = error,
                    processingTimeMs = processingTime,
                    detectionResult = detectionResult,
                    classificationResult = finalClassificationResult
                )
            }
            
            // Stage 3: Intelligent AI report generation (Google Gemini -> Local Llama -> On-device fallback)
            Log.d(TAG, "Stage 3: Generating formal diagnostic report via AI provider router...")
            val reportStartTime = System.currentTimeMillis()

            val diagnosticReport = when (val aiResult = router.generateDiagnosticReport(croppedLeaf, finalClassificationResult)) {
                is AiProviderResult.Success -> {
                    Log.d(TAG, "Diagnostic report generated by ${aiResult.provider.displayName}")
                    aiResult.data
                }
                is AiProviderResult.Failure -> {
                    val aiError = aiResult.error
                    val analysisError = AnalysisError.GeminiUnavailable(aiError.userMessage)
                    AnalysisErrorHandler.logError(analysisError, mapOf(
                        "stage" to "report_generation",
                        "provider" to aiResult.provider.name,
                        "category" to aiError.category.name,
                        "diseaseClass" to finalClassificationResult.diseaseClass.displayName
                    ))
                    Log.w(TAG, "AI providers unavailable (${aiError.category}); using on-device YOLOv11 fallback report")
                    val notice = if (aiError.category == AiErrorCategory.AUTHENTICATION) {
                        "Gemini Authentication Error: ${aiError.userMessage}"
                    } else {
                        aiError.userMessage
                    }
                    createFallbackReport(finalClassificationResult, providerNotice = notice)
                }
            }
            
            val reportTime = System.currentTimeMillis() - reportStartTime
            Log.d(TAG, "Diagnostic report generated in ${reportTime}ms")
            
            // Cache the result for future consistency
            resultCache.cacheResult(inputImage, diagnosticReport)
            Log.d(TAG, "Result cached for consistency")
            
            val totalProcessingTime = System.currentTimeMillis() - startTime
            Log.d(TAG, "Analysis pipeline completed in ${totalProcessingTime}ms")
            
            // Record performance metrics
            ModelPerformanceMonitor.recordTotalTime(totalProcessingTime)
            ModelPerformanceMonitor.recordSuccess()
            
            // Log performance statistics every 10 successful inferences
            val stats = ModelPerformanceMonitor.getStatistics()
            if (stats.totalInferences % 10L == 0L) {
                ModelPerformanceMonitor.logStatistics()
            }
            
            AnalysisResult.success(
                detectionResult = detectionResult,
                classificationResult = finalClassificationResult,
                diagnosticReport = diagnosticReport,
                processingTimeMs = totalProcessingTime
            )
            
        } catch (e: Exception) {
            val error = AnalysisError.UnknownError(e)
            AnalysisErrorHandler.logError(error, mapOf(
                "stage" to "pipeline",
                "exception" to e::class.simpleName.toString(),
                "imageWidth" to inputImage.width,
                "imageHeight" to inputImage.height
            ))
            Log.e(TAG, "Unexpected error in analysis pipeline", e)
            val processingTime = System.currentTimeMillis() - startTime
            
            // Record failure
            ModelPerformanceMonitor.recordFailure()
            
            AnalysisResult.failure(
                error = error,
                processingTimeMs = processingTime
            )
        }
    }
    
    /**
     * Executes the pipeline in TFLite-only mode without Gemini validation.
     * 
     * Requirements addressed:
     * - 5.3: Fall back to TFLite prediction with disclaimer when Gemini fails
     * - 6.5: Operate in TFLite-only mode when Gemini API is unavailable
     */
    override suspend fun analyzeFallback(inputImage: Bitmap): AnalysisResult = withContext(Dispatchers.Default) {
        val startTime = System.currentTimeMillis()
        
        try {
            Log.d(TAG, "Starting fallback analysis pipeline (TFLite-only)...")
            
            // Stage 1: Validate image quality
            val qualityReport = ImageQualityValidator.validateImageQuality(inputImage)
            if (!qualityReport.isValid) {
                val error = AnalysisError.PoorImageQuality(qualityReport.issues)
                AnalysisErrorHandler.logError(error, mapOf(
                    "stage" to "quality_validation",
                    "mode" to "fallback",
                    "imageWidth" to inputImage.width,
                    "imageHeight" to inputImage.height,
                    "qualityScore" to qualityReport.score
                ))
                val processingTime = System.currentTimeMillis() - startTime
                return@withContext AnalysisResult.failure(
                    error = error,
                    processingTimeMs = processingTime
                )
            }
            
            // Stage 2: YOLOv11 leaf detection and cropping (single inference pass)
            Log.d(TAG, "Stage 1: Detecting and cropping leaf...")
            val detections = leafDetector.detectLeaves(inputImage)
            val detectionResult = detections.firstOrNull()
            val croppedLeaf = detectionResult?.croppedBitmap
            if (detectionResult == null || croppedLeaf == null) {
                val error = AnalysisError.NoLeafDetected()
                AnalysisErrorHandler.logError(error, mapOf(
                    "stage" to "leaf_detection",
                    "mode" to "fallback",
                    "imageWidth" to inputImage.width,
                    "imageHeight" to inputImage.height
                ))
                val processingTime = System.currentTimeMillis() - startTime
                return@withContext AnalysisResult.failure(
                    error = error,
                    processingTimeMs = processingTime
                )
            }
            
            // Stage 3: Extract disease classification from YOLO output
            Log.d(TAG, "Stage 2: Extracting disease classification from detection...")
            val classificationResult = if (detectionResult?.classProbabilities != null && detectionResult.classProbabilities.isNotEmpty()) {
                Log.d(TAG, "Using YOLO class probabilities for classification")
                extractClassificationFromDetection(detectionResult)
            } else {
                Log.e(TAG, "YOLO detection missing class probabilities - this should not happen!")
                throw IllegalStateException("YOLO model did not provide class probabilities")
            }
            
            Log.d(TAG, "Disease classified: ${classificationResult.diseaseClass.displayName}, confidence: ${classificationResult.confidence}")
            
            // Check if confidence is too low
            if (classificationResult.confidence < CONFIDENCE_THRESHOLD) {
                val error = AnalysisError.LowConfidence(classificationResult.confidence)
                AnalysisErrorHandler.logError(error, mapOf(
                    "stage" to "classification",
                    "mode" to "fallback",
                    "diseaseClass" to classificationResult.diseaseClass.displayName,
                    "confidence" to classificationResult.confidence,
                    "threshold" to CONFIDENCE_THRESHOLD
                ))
                val processingTime = System.currentTimeMillis() - startTime
                return@withContext AnalysisResult.failure(
                    error = error,
                    processingTimeMs = processingTime,
                    detectionResult = detectionResult,
                    classificationResult = classificationResult
                )
            }
            
            // Stage 4: Generate fallback report (no Gemini validation)
            Log.d(TAG, "Stage 3: Generating fallback report...")
            val diagnosticReport = createFallbackReport(classificationResult)
            
            val totalProcessingTime = System.currentTimeMillis() - startTime
            Log.d(TAG, "Fallback analysis pipeline completed in ${totalProcessingTime}ms")
            
            AnalysisResult.success(
                detectionResult = detectionResult,
                classificationResult = classificationResult,
                diagnosticReport = diagnosticReport,
                processingTimeMs = totalProcessingTime
            )
            
        } catch (e: Exception) {
            val error = AnalysisError.UnknownError(e)
            AnalysisErrorHandler.logError(error, mapOf(
                "stage" to "pipeline",
                "mode" to "fallback",
                "exception" to e::class.simpleName.toString(),
                "imageWidth" to inputImage.width,
                "imageHeight" to inputImage.height
            ))
            Log.e(TAG, "Unexpected error in fallback analysis pipeline", e)
            val processingTime = System.currentTimeMillis() - startTime
            AnalysisResult.failure(
                error = error,
                processingTimeMs = processingTime
            )
        }
    }
    
    /**
     * Extracts disease classification from YOLO detection result.
     * The YOLO model outputs both detection and classification in one pass.
     */
    private fun extractClassificationFromDetection(detectionResult: DetectionResult): ClassificationResult {
        val classProbabilities = detectionResult.classProbabilities ?: emptyMap()
        
        // Find the class with highest probability
        var maxProb = 0f
        var maxClassIdx = 0
        for ((classIdx, prob) in classProbabilities) {
            if (prob > maxProb) {
                maxProb = prob
                maxClassIdx = classIdx
            }
        }
        
        // Map class index to DiseaseClass
        // YOLOv11 model (best_int8.tflite) trained on 6 disease classes
        // Order matches the training data from PlantVillage dataset:
        // 0: Tomato_Bacterial_spot
        // 1: Tomato_Early_blight
        // 2: Tomato_Late_blight
        // 3: Tomato_Septoria_leaf_spot
        // 4: Tomato_Tomato_mosaic_virus
        // 5: Tomato_healthy
        val diseaseClasses = listOf(
            com.ml.tomatoscan.models.DiseaseClass.BACTERIAL_SPOT,       // Index 0
            com.ml.tomatoscan.models.DiseaseClass.EARLY_BLIGHT,         // Index 1
            com.ml.tomatoscan.models.DiseaseClass.LATE_BLIGHT,          // Index 2
            com.ml.tomatoscan.models.DiseaseClass.SEPTORIA_LEAF_SPOT,   // Index 3
            com.ml.tomatoscan.models.DiseaseClass.TOMATO_MOSAIC_VIRUS,  // Index 4
            com.ml.tomatoscan.models.DiseaseClass.HEALTHY               // Index 5
        )
        
        // Log all probabilities for debugging with class names
        Log.d(TAG, "=== YOLO Class Probabilities ===")
        for ((idx, prob) in classProbabilities.entries.sortedBy { it.key }) {
            val className = if (idx < diseaseClasses.size) {
                diseaseClasses[idx].displayName
            } else {
                "Unknown"
            }
            Log.d(TAG, "  Index $idx ($className): ${String.format("%.4f", prob)} (${(prob * 100).toInt()}%)")
        }
        
        val diseaseClass = if (maxClassIdx < diseaseClasses.size) {
            diseaseClasses[maxClassIdx]
        } else {
            com.ml.tomatoscan.models.DiseaseClass.UNCERTAIN
        }
        
        Log.d(TAG, "  Winner: Index $maxClassIdx (${diseaseClass.displayName}) = ${String.format("%.4f", maxProb)} (${(maxProb * 100).toInt()}%)")
        
        // Convert to map with DiseaseClass keys
        val allProbabilities = mutableMapOf<com.ml.tomatoscan.models.DiseaseClass, Float>()
        for ((idx, prob) in classProbabilities) {
            if (idx < diseaseClasses.size) {
                allProbabilities[diseaseClasses[idx]] = prob
            }
        }
        
        return ClassificationResult(
            diseaseClass = diseaseClass,
            confidence = maxProb,
            allProbabilities = allProbabilities
        )
    }
    
    /**
     * Creates a fallback diagnostic report based on TFLite prediction.
     * Used when Gemini API is unavailable or fails.
     * 
     * Maintains consistent report structure with a disclaimer about lack of formal validation.
     * Includes model training information for transparency.
     */
    private fun createFallbackReport(
        classificationResult: com.ml.tomatoscan.ml.ClassificationResult,
        providerNotice: String? = null
    ): DiagnosticReport {
        val diseaseName = classificationResult.diseaseClass.displayName
        val confidence = String.format(java.util.Locale.US, "%.1f%%", classificationResult.confidence * 100)
        val guidance = com.ml.tomatoscan.data.DiseaseKnowledgeBase.forDisease(diseaseName)

        val noticeBlock = if (!providerNotice.isNullOrBlank()) "\n\nAI Provider Status: $providerNotice" else ""
        val fullReport = "On-device YOLOv11 TFLite analysis identified this tomato leaf as $diseaseName " +
                "(${guidance.scientificName}) with $confidence confidence.\n\n" +
                "Observed Symptoms: ${guidance.symptoms}\n\n" +
                "Recommended Action: ${guidance.managementSummary}$noticeBlock"

        return DiagnosticReport(
            diseaseName = diseaseName,
            observedSymptoms = guidance.symptoms,
            confidenceLevel = "On-device TFLite confidence: $confidence (${com.ml.tomatoscan.config.ModelConfig.MODEL_VERSION})",
            managementRecommendation = guidance.managementSummary,
            fullReport = fullReport,
            isUncertain = classificationResult.confidence < CONFIDENCE_THRESHOLD,
            timestamp = System.currentTimeMillis(),
            modelVersion = com.ml.tomatoscan.config.ModelConfig.MODEL_VERSION,
            aiProvider = AiProviderType.ON_DEVICE_FALLBACK.displayName
        )
    }
}
