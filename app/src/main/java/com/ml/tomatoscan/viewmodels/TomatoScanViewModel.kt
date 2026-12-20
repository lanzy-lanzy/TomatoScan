package com.ml.tomatoscan.viewmodels

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import com.ml.tomatoscan.ai.AiProviderRouter
import com.ml.tomatoscan.ai.AiProviderStatus
import com.ml.tomatoscan.ai.AndroidConnectivityChecker
import com.ml.tomatoscan.analysis.LeafTarget
import com.ml.tomatoscan.analysis.AnalysisPipelineImpl
import com.ml.tomatoscan.data.GeminiApi
import com.ml.tomatoscan.data.HistoryRepository
import com.ml.tomatoscan.data.ResultCacheImpl
import com.ml.tomatoscan.ml.TFLiteDiseaseClassifier
import com.ml.tomatoscan.ml.YoloLeafDetector
import com.ml.tomatoscan.models.AnalysisError
import com.ml.tomatoscan.models.ScanResult
import com.ml.tomatoscan.security.SecureCredentialManager
import com.ml.tomatoscan.utils.DatabaseImageFetcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.util.Date

class TomatoScanViewModel(application: Application) : AndroidViewModel(application) {

    private val credentialManager = SecureCredentialManager(application)
    private val connectivityChecker = AndroidConnectivityChecker(application)
    private val geminiApi = GeminiApi(application, credentialManager, connectivityChecker)
    private val aiProviderRouter = AiProviderRouter(
        credentialStore = credentialManager,
        connectivityChecker = connectivityChecker,
        primaryProvider = geminiApi
    )
    private val historyRepository: HistoryRepository = HistoryRepository(application)

    val aiProviderStatus: StateFlow<AiProviderStatus> = aiProviderRouter.status

    init {
        refreshAiProviderStatus()
    }

    fun refreshAiProviderStatus() {
        viewModelScope.launch {
            aiProviderRouter.refreshStatus()
        }
    }

    fun onAiCredentialsUpdated() {
        viewModelScope.launch {
            aiProviderRouter.onCredentialsUpdated()
        }
    }
    
    // Initialize pipeline components lazily to avoid blocking app startup
    private val leafDetectorLazy = lazy {
        try {
            YoloLeafDetector(application)
        } catch (e: Exception) {
            android.util.Log.e("TomatoScanViewModel", "Failed to initialize YoloLeafDetector", e)
            throw e
        }
    }
    private val leafDetector by leafDetectorLazy

    private val diseaseClassifierLazy = lazy {
        try {
            TFLiteDiseaseClassifier(application)
        } catch (e: Exception) {
            android.util.Log.e("TomatoScanViewModel", "Failed to initialize TFLiteDiseaseClassifier", e)
            throw e
        }
    }
    private val diseaseClassifier by diseaseClassifierLazy
    
    private val database by lazy { 
        com.ml.tomatoscan.data.database.TomatoScanDatabase.getDatabase(application)
    }
    
    private val resultCache by lazy { 
        ResultCacheImpl(database.resultCacheDao())
    }
    
    private var scanJob: Job? = null
    private val _stage = MutableStateFlow("Preparing photo")
    val stage: StateFlow<String> = _stage

    private val analysisPipeline by lazy {
        AnalysisPipelineImpl(
            context = application,
            leafDetector = leafDetector,
            diseaseClassifier = diseaseClassifier,
            geminiApi = geminiApi,
            resultCache = resultCache,
            aiProviderRouter = aiProviderRouter,
            onStage = { _stage.value = it }
        )
    }

    val imageLoader: ImageLoader = ImageLoader.Builder(application)
        .components {
            add(DatabaseImageFetcher.Factory(application))
        }
        .build()

    private val _scanResult = MutableStateFlow<ScanResult?>(null)
    val scanResult: StateFlow<ScanResult?> = _scanResult
    
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    private val _isHistoryLoading = MutableStateFlow(false)
    val isHistoryLoading: StateFlow<Boolean> = _isHistoryLoading

    val scanHistory: StateFlow<List<ScanResult>> = historyRepository.getHistory()
        .onStart { _isHistoryLoading.value = true }
        .onEach { _isHistoryLoading.value = false }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _analysisImageUri = MutableStateFlow<Uri?>(null)
    val analysisImageUri: StateFlow<Uri?> = _analysisImageUri

    private val _directCameraMode = MutableStateFlow(false)
    val directCameraMode: StateFlow<Boolean> = _directCameraMode



    fun setAnalysisImageUri(uri: Uri?) {
        clearAnalysisState()
        _analysisImageUri.value = uri
    }

    fun setDirectCameraMode(enabled: Boolean) {
        _directCameraMode.value = enabled
    }

    fun analyzeImage(bitmap: Bitmap, imageUri: Uri, target: LeafTarget? = null) {
        if (_isLoading.value) return
        _analysisImageUri.value = imageUri
        _stage.value = "Preparing photo"
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            _isLoading.value = true
            _errorMessage.value = null // Clear previous errors
            
            try {
                android.util.Log.d("TomatoScanViewModel", "Starting tomato leaf disease analysis with pipeline...")
                
                // Execute the analysis pipeline
                val pipelineResult = withContext(Dispatchers.Default) { analysisPipeline.analyze(bitmap, target) }
                
                if (pipelineResult.success && pipelineResult.diagnosticReport != null) {
                    // Map AnalysisResult to ScanResult
                    val diagnosticReport = pipelineResult.diagnosticReport
                    val classificationResult = pipelineResult.classificationResult
                    val resolvedConfidence = classificationResult?.confidence ?: diagnosticReport.modelConfidence ?: 0f
                    val label = classificationResult?.diseaseClass?.displayName ?: diagnosticReport.modelLabel
                    val uncertain = diagnosticReport.isUncertain ||
                        !diagnosticReport.diseaseName.equals(label, ignoreCase = true)
                    val quality = if (uncertain) "Uncertain" else "Analyzed"

                    val guidance = com.ml.tomatoscan.data.DiseaseKnowledgeBase.forDisease(diagnosticReport.diseaseName)
                    val parsedRecs = parseRecommendations(diagnosticReport.managementRecommendation)
                    val result = ScanResult(
                        imageUrl = imageUri.toString(),
                        quality = quality,
                        confidence = resolvedConfidence,
                        timestamp = Date().time,
                        diseaseDetected = diagnosticReport.diseaseName,
                        severity = if (!uncertain && label == "Healthy") "Healthy" else "Unknown",
                        description = diagnosticReport.fullReport,
                        recommendations = if (parsedRecs.size >= 2) parsedRecs else guidance.recommendations,
                        treatmentOptions = guidance.treatmentOptions,
                        preventionMeasures = guidance.preventionMeasures,
                        diagnosticReport = diagnosticReport,
                        onDeviceDiagnosis = label,
                        onDeviceConfidence = classificationResult?.confidence ?: diagnosticReport.modelConfidence
                    )
                    
                    android.util.Log.d("TomatoScanViewModel", "Analysis complete - Disease: ${result.diseaseDetected}, Confidence: ${result.confidence}")
                    android.util.Log.d("TomatoScanViewModel", "Processing time: ${pipelineResult.processingTimeMs}ms")
                    
                    _scanResult.value = result
                    
                    // Save to local Room database with image and diagnostic report
                    try {
                        historyRepository.saveToHistory(result, imageUri, bitmap)
                        android.util.Log.d("TomatoScanViewModel", "Saved to Room database successfully")
                    } catch (e: Exception) {
                        android.util.Log.e("TomatoScanViewModel", "Failed to save to Room database", e)
                    }
                    
                } else {
                    // Handle pipeline failure
                    val error = pipelineResult.error ?: AnalysisError.UnknownError(Exception("Unknown pipeline error"))
                    android.util.Log.e("TomatoScanViewModel", "Pipeline failed: ${error.message}")
                    
                    // Map error to user-friendly message and emit error state
                    _errorMessage.value = mapErrorToMessage(error)
                    
                    // Create error result for UI display
                    val errorResult = ScanResult(
                        imageUrl = imageUri.toString(),
                        quality = "Error",
                        confidence = 0f,
                        timestamp = Date().time,
                        diseaseDetected = when (error) {
                            is AnalysisError.LowConfidence -> "Leaf found, condition unclear"
                            is AnalysisError.NoLeafDetected -> "No leaf found"
                            is AnalysisError.PoorImageQuality -> "Photo needs another look"
                            else -> "Scan unavailable"
                        },
                        leafConfidence = pipelineResult.detectionResult?.confidence,
                        leafBounds = pipelineResult.detectionResult?.boundingBox,
                        onDeviceConfidence = pipelineResult.classificationResult?.confidence,
                        severity = "Unknown",
                        description = mapErrorToMessage(error),
                        recommendations = getErrorRecommendations(error),
                        treatmentOptions = listOf("Consult with a local agricultural expert"),
                        preventionMeasures = listOf("Regular monitoring", "Proper plant spacing")
                    )
                    _scanResult.value = errorResult
                }
                
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("TomatoScanViewModel", "Analysis failed with unexpected error: ${e.message}", e)
                e.printStackTrace()
                
                val error = AnalysisError.UnknownError(e)
                _errorMessage.value = mapErrorToMessage(error)
                
                // Create error result with disease analysis structure
                val errorResult = ScanResult(
                    imageUrl = imageUri.toString(),
                    quality = "Error",
                    confidence = 0f,
                    timestamp = Date().time,
                    diseaseDetected = "Analysis Error",
                    severity = "Unknown",
                    description = mapErrorToMessage(error),
                    recommendations = listOf("Please try again with a clearer image", "Ensure good lighting conditions"),
                    treatmentOptions = listOf("Consult with a local agricultural expert"),
                    preventionMeasures = listOf("Regular monitoring", "Proper plant spacing")
                )
                _scanResult.value = errorResult
            } finally {
                if (scanJob === coroutineContext[Job]) {
                    _isLoading.value = false
                    scanJob = null
                }
                android.util.Log.d("TomatoScanViewModel", "Loading state cleared")
            }
        }
        scanJob = job
        job.start()
    }

    /**
     * Parses management recommendations into a list format.
     * Splits recommendations by common delimiters for UI display.
     */
    private fun parseRecommendations(recommendation: String): List<String> {
        // Split by periods or semicolons and filter out empty strings
        return recommendation.split(Regex("[.;]"))
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.length > 10 } // Filter out very short fragments
            .take(5) // Limit to 5 recommendations
    }
    
    /**
     * Maps AnalysisError to user-friendly error messages.
     * Requirement 5.1, 5.2, 5.3, 5.4: Provide clear feedback for different error types
     */
    private fun mapErrorToMessage(error: AnalysisError): String {
        return when (error) {
            is AnalysisError.NoLeafDetected -> error.message
            is AnalysisError.PoorImageQuality -> error.message
            is AnalysisError.LowConfidence -> error.message
            is AnalysisError.GeminiUnavailable -> error.message
            is AnalysisError.InvalidImage -> error.message
            is AnalysisError.UnknownError -> "The scan could not finish. Please try again or restart the app."
        }
    }
    
    /**
     * Gets context-specific recommendations based on error type.
     * Provides actionable guidance to help users resolve issues.
     */
    private fun getErrorRecommendations(error: AnalysisError): List<String> {
        return when (error) {
            is AnalysisError.NoLeafDetected -> listOf(
                "Ensure the tomato leaf is clearly visible in the frame",
                "Avoid capturing multiple leaves or cluttered backgrounds",
                "Center the leaf in the image"
            )
            is AnalysisError.PoorImageQuality -> listOf(
                "Use better lighting conditions",
                "Hold the camera steady to avoid blur",
                "Move closer to the leaf for better detail",
                "Clean the camera lens"
            )
            is AnalysisError.LowConfidence -> listOf(
                "Capture a clearer image with better focus",
                "Ensure good lighting without shadows",
                "Try photographing a different part of the leaf"
            )
            is AnalysisError.GeminiUnavailable -> listOf(
                "Check your internet connection",
                "Try again in a few moments",
                "Basic classification is still available"
            )
            is AnalysisError.InvalidImage -> listOf(
                "Select a valid image file",
                "Ensure the image is not corrupted",
                "Try capturing a new photo"
            )
            is AnalysisError.UnknownError -> listOf(
                "Please try again",
                "Restart the app if the problem persists",
                "Contact support if the issue continues"
            )
        }
    }

    fun clearAnalysisState() {
        if (_isLoading.value && _scanResult.value == null) scanJob?.cancel()
        scanJob = null
        _isLoading.value = false
        _scanResult.value = null
        _analysisImageUri.value = null
        _directCameraMode.value = false
        _errorMessage.value = null
    }
    
    fun clearError() {
        _errorMessage.value = null
    }

    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            // Data is already live from Room, so we just show the indicator for a bit for good UX.
            delay(1500)
            _isRefreshing.value = false
        }
    }



    fun deleteFromHistory(scanResult: ScanResult) {
        viewModelScope.launch {
            try {
                historyRepository.deleteFromHistory(scanResult)
                android.util.Log.d("TomatoScanViewModel", "Deleted item from history")
            } catch (e: Exception) {
                android.util.Log.e("TomatoScanViewModel", "Failed to delete from history", e)
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            try {
                historyRepository.clearHistory()
                android.util.Log.d("TomatoScanViewModel", "Cleared all history")
            } catch (e: Exception) {
                android.util.Log.e("TomatoScanViewModel", "Failed to clear history", e)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (leafDetectorLazy.isInitialized()) {
            leafDetector.close()
        }
        if (diseaseClassifierLazy.isInitialized()) {
            diseaseClassifier.close()
        }
    }
}
