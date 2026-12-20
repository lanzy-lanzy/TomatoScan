package com.ml.tomatoscan.ai

import android.graphics.Bitmap
import com.ml.tomatoscan.ml.ClassificationResult
import com.ml.tomatoscan.models.DiagnosticReport
import com.ml.tomatoscan.security.CredentialStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * AI provider router orchestrating primary cloud AI (Google Gemini) with automatic
 * offline fallback to on-device EfficientNetV2B0 TFLite + [com.ml.tomatoscan.data.DiseaseKnowledgeBase].
 *
 * Routing matrix:
 * - Online + Valid Gemini API Key        -> Primary: Google Gemini
 * - Offline                              -> On-Device EfficientNetV2B0 TFLite (0 wasted network calls)
 * - Gemini Unconfigured                  -> On-Device EfficientNetV2B0 TFLite
 * - Gemini Transient Failure (5xx/net)   -> Automatic fallback to On-Device EfficientNetV2B0 TFLite
 * - Gemini Authentication Failure        -> Surface auth error transparently (never masked as offline)
 * - Connectivity Restored                -> Automatic recovery back to Google Gemini
 */
class AiProviderRouter(
    private val credentialStore: CredentialStore,
    private val connectivityChecker: ConnectivityChecker,
    private val primaryProvider: DiagnosticAiProvider
) {

    private val _status = MutableStateFlow(AiProviderStatus())
    val status: StateFlow<AiProviderStatus> = _status.asStateFlow()

    @Volatile
    private var lastGeminiAuthError: String? = null

    /**
     * Call whenever the user saves or clears their Gemini API key in Settings.
     * Clears any stale authentication error state and refreshes active provider status.
     */
    suspend fun onCredentialsUpdated(): AiProviderStatus {
        lastGeminiAuthError = null
        return refreshStatus()
    }

    /**
     * Re-evaluates API key configuration and internet connectivity, updating [status].
     * When connectivity is restored, automatically switches active provider back to Google Gemini
     * (unless an unresolved authentication error exists).
     */
    suspend fun refreshStatus(): AiProviderStatus {
        val geminiConfigured = credentialStore.hasGeminiApiKey()
        val networkAvailable = connectivityChecker.isNetworkAvailable()
        val authError = if (geminiConfigured) lastGeminiAuthError else null

        val (activeProvider, message) = when {
            geminiConfigured && authError != null -> {
                AiProviderType.NONE to authError
            }
            geminiConfigured && networkAvailable -> {
                AiProviderType.GEMINI to "Google Gemini active (Online & API key configured)"
            }
            geminiConfigured && !networkAvailable -> {
                AiProviderType.ON_DEVICE_TFLITE to "Offline — using on-device EfficientNetV2B0 TFLite (auto-recovers to Gemini when online)"
            }
            else -> {
                AiProviderType.ON_DEVICE_TFLITE to "On-device EfficientNetV2B0 TFLite active (add a Gemini API key in Settings for cloud reports)"
            }
        }

        val updated = AiProviderStatus(
            activeProvider = activeProvider,
            geminiConfigured = geminiConfigured,
            networkAvailable = networkAvailable,
            geminiAuthError = authError,
            statusMessage = message
        )
        _status.value = updated
        return updated
    }

    /**
     * Attempts diagnostic report generation with Google Gemini when configured and online.
     * Returns [AiProviderResult.Failure] with classified error details when falling back to
     * on-device EfficientNetV2B0 TFLite or when an authentication error occurs.
     */
    suspend fun generateDiagnosticReport(
        croppedLeaf: Bitmap,
        classification: ClassificationResult
    ): AiProviderResult<DiagnosticReport> {
        val geminiConfigured = credentialStore.hasGeminiApiKey()
        val networkAvailable = connectivityChecker.isNetworkAvailable()

        // Avoid hammering Gemini repeatedly when an unresolved auth error is already cached
        if (geminiConfigured && lastGeminiAuthError != null) {
            refreshStatus()
            return AiProviderResult.Failure(
                error = AiProviderError(
                    category = AiErrorCategory.AUTHENTICATION,
                    userMessage = lastGeminiAuthError!!,
                    isFallbackEligible = false
                ),
                provider = AiProviderType.GEMINI
            )
        }

        // Primary path: Google Gemini when API key is configured AND internet is available
        if (geminiConfigured && networkAvailable) {
            when (val primaryResult = primaryProvider.generateDiagnosticReport(croppedLeaf, classification)) {
                is AiProviderResult.Success -> {
                    lastGeminiAuthError = null
                    updateActiveStatus(
                        activeProvider = AiProviderType.GEMINI,
                        geminiConfigured = true,
                        networkAvailable = true,
                        authError = null,
                        message = "Google Gemini active (Online)"
                    )
                    return primaryResult
                }
                is AiProviderResult.Failure -> {
                    if (primaryResult.error.category == AiErrorCategory.AUTHENTICATION ||
                        !primaryResult.error.isFallbackEligible
                    ) {
                        // Do NOT silently mask authentication/security errors as offline connectivity failures
                        lastGeminiAuthError = primaryResult.error.userMessage
                        updateActiveStatus(
                            activeProvider = AiProviderType.NONE,
                            geminiConfigured = true,
                            networkAvailable = networkAvailable,
                            authError = primaryResult.error.userMessage,
                            message = primaryResult.error.userMessage
                        )
                        return primaryResult
                    }

                    // Transient failure -> fall back to on-device EfficientNetV2B0 TFLite
                    updateActiveStatus(
                        activeProvider = AiProviderType.ON_DEVICE_TFLITE,
                        geminiConfigured = true,
                        networkAvailable = networkAvailable,
                        authError = null,
                        message = "Gemini temporarily unavailable — using on-device EfficientNetV2B0 TFLite"
                    )
                    return primaryResult
                }
            }
        }

        // Offline or Gemini unconfigured -> 0 wasted Gemini calls; fall back cleanly to on-device TFLite
        val fallbackMessage = if (!geminiConfigured) {
            "Gemini API key not configured — using on-device EfficientNetV2B0 TFLite."
        } else {
            "Device offline — using on-device EfficientNetV2B0 TFLite."
        }

        updateActiveStatus(
            activeProvider = AiProviderType.ON_DEVICE_TFLITE,
            geminiConfigured = geminiConfigured,
            networkAvailable = networkAvailable,
            authError = null,
            message = fallbackMessage
        )

        return AiProviderResult.Failure(
            error = AiProviderError(
                category = if (!networkAvailable) AiErrorCategory.CONNECTIVITY else AiErrorCategory.MODEL_UNAVAILABLE,
                userMessage = fallbackMessage,
                isFallbackEligible = true
            ),
            provider = AiProviderType.ON_DEVICE_TFLITE
        )
    }

    /**
     * Runs optional leaf pre-validation ONLY when Gemini is configured, online, and not in auth error.
     */
    suspend fun validateIsTomatoLeaf(bitmap: Bitmap): AiProviderResult<Pair<Boolean, String>>? {
        if (!credentialStore.hasGeminiApiKey()) return null
        if (lastGeminiAuthError != null) return null
        if (!connectivityChecker.isNetworkAvailable()) return null

        val result = primaryProvider.validateIsTomatoLeaf(bitmap)
        if (result is AiProviderResult.Failure &&
            result.error.category == AiErrorCategory.AUTHENTICATION
        ) {
            lastGeminiAuthError = result.error.userMessage
            updateActiveStatus(
                activeProvider = AiProviderType.NONE,
                geminiConfigured = true,
                networkAvailable = true,
                authError = result.error.userMessage,
                message = result.error.userMessage
            )
        }
        return result
    }

    private fun updateActiveStatus(
        activeProvider: AiProviderType,
        geminiConfigured: Boolean,
        networkAvailable: Boolean,
        authError: String?,
        message: String
    ) {
        _status.value = AiProviderStatus(
            activeProvider = activeProvider,
            geminiConfigured = geminiConfigured,
            networkAvailable = networkAvailable,
            geminiAuthError = authError,
            statusMessage = message
        )
    }
}
