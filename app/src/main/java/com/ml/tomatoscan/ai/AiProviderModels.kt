package com.ml.tomatoscan.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build

/**
 * Identifies the active AI provider used for diagnostic report generation.
 */
enum class AiProviderType(val displayName: String) {
    GEMINI("Google Gemini"),
    LOCAL_LLAMA("Local Llama (Offline)"),
    ON_DEVICE_FALLBACK("On-Device YOLOv11 + Knowledge Base"),
    NONE("No AI Provider Available")
}

/**
 * Classifies AI provider failures so authentication/security issues are never
 * silently disguised as ordinary network connectivity failures.
 */
enum class AiErrorCategory {
    AUTHENTICATION,
    RATE_LIMIT,
    CONNECTIVITY,
    TIMEOUT,
    SERVER_ERROR,
    MODEL_UNAVAILABLE,
    HARDWARE_UNSUPPORTED,
    INVALID_RESPONSE,
    UNKNOWN
}

/**
 * Structured, sanitized error returned by an AI provider.
 */
data class AiProviderError(
    val category: AiErrorCategory,
    val userMessage: String,
    val isFallbackEligible: Boolean,
    val sanitizedDetail: String? = null
)

/**
 * Result wrapper for AI provider calls, always tagging which provider served the request.
 */
sealed class AiProviderResult<out T> {
    data class Success<T>(
        val data: T,
        val provider: AiProviderType,
        val notice: String? = null
    ) : AiProviderResult<T>()

    data class Failure(
        val error: AiProviderError,
        val provider: AiProviderType
    ) : AiProviderResult<Nothing>()
}

/**
 * Observable snapshot of AI provider configuration, connectivity, and active selection.
 */
data class AiProviderStatus(
    val activeProvider: AiProviderType = AiProviderType.ON_DEVICE_FALLBACK,
    val geminiConfigured: Boolean = false,
    val networkAvailable: Boolean = false,
    val geminiAuthError: String? = null,
    val llamaAvailable: Boolean = false,
    val llamaModelName: String? = null,
    val llamaStatusDetail: String = "Not checked",
    val hardwareSummary: String = "",
    val statusMessage: String = "Checking AI providers..."
)

/**
 * Abstraction for network connectivity checks (enables deterministic JVM unit testing).
 */
fun interface ConnectivityChecker {
    fun isNetworkAvailable(): Boolean
}

/**
 * Android implementation of [ConnectivityChecker] using [ConnectivityManager].
 */
class AndroidConnectivityChecker(private val context: Context) : ConnectivityChecker {
    override fun isNetworkAvailable(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val network = cm.activeNetwork ?: return false
                val capabilities = cm.getNetworkCapabilities(network) ?: return false
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            } else {
                @Suppress("DEPRECATION")
                val info = cm.activeNetworkInfo
                info != null && info.isConnected
            }
        } catch (_: Exception) {
            false
        }
    }
}
