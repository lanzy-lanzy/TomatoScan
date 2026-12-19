package com.ml.tomatoscan.ai

import android.graphics.Bitmap
import com.ml.tomatoscan.ml.ClassificationResult
import com.ml.tomatoscan.models.DiagnosticReport
import com.ml.tomatoscan.security.CredentialStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Intelligent AI provider router orchestrating primary (Google Gemini) and secondary
 * (Local Llama offline) providers with automatic failover, connectivity recovery,
 * non-silent authentication error reporting, and infinite-loop prevention.
 *
 * Routing matrix:
 * - Online + Valid Gemini API Key        -> Primary: Google Gemini
 * - Offline + Local Llama Available      -> Secondary: Local Llama (no wasted Gemini call)
 * - Gemini Transient Failure + Llama OK  -> Secondary: Local Llama
 * - Gemini Authentication Failure        -> Surface auth error transparently (never disguised as offline)
 * - No Gemini + No Local Llama           -> Return explicit Failure so pipeline/UI reports unavailability clearly
 */
class AiProviderRouter(
    private val credentialStore: CredentialStore,
    private val connectivityChecker: ConnectivityChecker,
    private val primaryProvider: DiagnosticAiProvider,
    private val secondaryProvider: DiagnosticAiProvider,
    private val hardwareProfileProvider: HardwareProfileProvider? = null,
    private val llamaDetailProvider: (suspend () -> String)? = null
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
     * Re-evaluates API key configuration, internet connectivity, and local Llama availability,
     * updating [status]. When connectivity is restored, automatically switches active provider
     * back to Google Gemini (unless an unresolved authentication error exists).
     */
    suspend fun refreshStatus(): AiProviderStatus {
        val geminiConfigured = credentialStore.hasGeminiApiKey()
        val networkAvailable = connectivityChecker.isNetworkAvailable()
        val llamaReady = secondaryProvider.isAvailable()
        val hwSummary = hardwareProfileProvider?.getProfile()?.summary().orEmpty()
        val llamaDetail = llamaDetailProvider?.invoke()
            ?: if (llamaReady) "Local Llama runtime detected and ready" else "Local Llama runtime not detected"

        val authError = if (geminiConfigured) lastGeminiAuthError else null

        val (activeProvider, message) = when {
            geminiConfigured && authError != null -> {
                AiProviderType.NONE to authError
            }
            geminiConfigured && networkAvailable -> {
                AiProviderType.GEMINI to "Google Gemini active (Online & API key configured)"
            }
            llamaReady -> {
                val reason = if (!geminiConfigured) "Gemini API key not configured" else "Device offline"
                AiProviderType.LOCAL_LLAMA to "Local Llama active ($reason)"
            }
            geminiConfigured && !networkAvailable -> {
                AiProviderType.ON_DEVICE_FALLBACK to "Offline — Gemini unavailable & Local Llama not installed (using on-device YOLOv11)"
            }
            else -> {
                AiProviderType.ON_DEVICE_FALLBACK to "No AI provider configured (using on-device YOLOv11 + Knowledge Base)"
            }
        }

        val updated = AiProviderStatus(
            activeProvider = activeProvider,
            geminiConfigured = geminiConfigured,
            networkAvailable = networkAvailable,
            geminiAuthError = authError,
            llamaAvailable = llamaReady,
            llamaStatusDetail = llamaDetail,
            hardwareSummary = hwSummary,
            statusMessage = message
        )
        _status.value = updated
        return updated
    }

    /**
     * Routes a diagnostic report request through primary -> secondary providers.
     * Guarantees each provider is attempted at most once (no infinite fallback loops).
     */
    suspend fun generateDiagnosticReport(
        croppedLeaf: Bitmap,
        classification: ClassificationResult
    ): AiProviderResult<DiagnosticReport> {
        val attemptedProviders = mutableSetOf<AiProviderType>()
        val geminiConfigured = credentialStore.hasGeminiApiKey()
        val networkAvailable = connectivityChecker.isNetworkAvailable()

        // If Gemini previously failed with an auth error, avoid hammering the API repeatedly
        // until the user updates the API key in Settings.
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

        // 1. Primary path: Google Gemini when API key is configured AND internet is available
        if (geminiConfigured && networkAvailable && attemptedProviders.add(AiProviderType.GEMINI)) {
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
                        // Do NOT silently mask authentication/security errors as offline connectivity failures.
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
                    // Otherwise (connectivity / timeout / rate-limit / 5xx), fall through to Local Llama
                }
            }
        }

        // 2. Secondary path: Local Llama offline provider (attempted at most once)
        if (attemptedProviders.add(AiProviderType.LOCAL_LLAMA) && secondaryProvider.isAvailable()) {
            when (val secondaryResult = secondaryProvider.generateDiagnosticReport(croppedLeaf, classification)) {
                is AiProviderResult.Success -> {
                    val reason = if (!networkAvailable) "Offline" else "Gemini temporarily unavailable"
                    updateActiveStatus(
                        activeProvider = AiProviderType.LOCAL_LLAMA,
                        geminiConfigured = geminiConfigured,
                        networkAvailable = networkAvailable,
                        authError = null,
                        message = "Local Llama active ($reason)"
                    )
                    return secondaryResult
                }
                is AiProviderResult.Failure -> {
                    // Fall through to meaningful error below
                }
            }
        }

        // 3. Neither Gemini nor Local Llama succeeded -> return meaningful error
        val unavailabilityMessage = when {
            !geminiConfigured ->
                "No AI provider available: Gemini API key is not configured and no local Llama runtime is installed."
            !networkAvailable ->
                "No AI provider available: device is offline and no local Llama runtime is installed."
            else ->
                "No AI provider available: Gemini is currently unreachable and no local Llama runtime is installed."
        }

        updateActiveStatus(
            activeProvider = AiProviderType.ON_DEVICE_FALLBACK,
            geminiConfigured = geminiConfigured,
            networkAvailable = networkAvailable,
            authError = null,
            message = unavailabilityMessage
        )

        return AiProviderResult.Failure(
            error = AiProviderError(
                category = if (!networkAvailable) AiErrorCategory.CONNECTIVITY else AiErrorCategory.MODEL_UNAVAILABLE,
                userMessage = unavailabilityMessage,
                isFallbackEligible = false
            ),
            provider = AiProviderType.NONE
        )
    }

    /**
     * Runs optional leaf pre-validation ONLY when Gemini is configured, online, and not in auth error.
     * Avoids unnecessary API calls when offline or unconfigured.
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
        val current = _status.value
        _status.value = current.copy(
            activeProvider = activeProvider,
            geminiConfigured = geminiConfigured,
            networkAvailable = networkAvailable,
            geminiAuthError = authError,
            llamaAvailable = activeProvider == AiProviderType.LOCAL_LLAMA || current.llamaAvailable,
            statusMessage = message
        )
    }
}
