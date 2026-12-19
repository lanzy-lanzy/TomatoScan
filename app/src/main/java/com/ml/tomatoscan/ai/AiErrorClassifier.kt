package com.ml.tomatoscan.ai

import com.ml.tomatoscan.security.CredentialSanitizer
import kotlinx.coroutines.TimeoutCancellationException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Classifies exceptions and HTTP status codes from AI providers into structured
 * [AiProviderError] values while redacting any sensitive credential material.
 *
 * Key invariant: Authentication and security errors are NEVER marked fallback-eligible
 * so they are surfaced transparently instead of being masked as connectivity issues.
 */
object AiErrorClassifier {

    fun classify(throwable: Throwable, knownSecret: String? = null): AiProviderError {
        val rawMessage = buildString {
            append(throwable::class.simpleName ?: "Exception")
            if (!throwable.message.isNullOrBlank()) {
                append(": ")
                append(throwable.message)
            }
            throwable.cause?.message?.let { causeMsg ->
                if (causeMsg.isNotBlank() && !contains(causeMsg)) {
                    append(" (cause: ")
                    append(causeMsg)
                    append(")")
                }
            }
        }
        val sanitized = CredentialSanitizer.sanitize(rawMessage, knownSecret)
        val lower = sanitized.lowercase()

        // 1. Timeout errors -> fallback eligible
        if (throwable is TimeoutCancellationException ||
            throwable is SocketTimeoutException ||
            lower.contains("timed out") ||
            lower.contains("timeout")
        ) {
            return AiProviderError(
                category = AiErrorCategory.TIMEOUT,
                userMessage = "AI service request timed out. Switching to offline fallback if available.",
                isFallbackEligible = true,
                sanitizedDetail = sanitized
            )
        }

        // 2. Authentication / API key / Security errors -> NOT silently treated as connectivity
        if (isAuthenticationError(lower)) {
            return AiProviderError(
                category = AiErrorCategory.AUTHENTICATION,
                userMessage = "Gemini API key was rejected, expired, or lacks permission. Please verify or update your API key in Settings.",
                isFallbackEligible = false,
                sanitizedDetail = sanitized
            )
        }

        // 3. Connectivity / Network errors -> fallback eligible
        if (throwable is UnknownHostException ||
            throwable is ConnectException ||
            throwable is NoRouteToHostException ||
            throwable is SocketException ||
            lower.contains("unable to resolve host") ||
            lower.contains("failed to connect") ||
            lower.contains("network is unreachable") ||
            lower.contains("no internet") ||
            lower.contains("offline")
        ) {
            return AiProviderError(
                category = AiErrorCategory.CONNECTIVITY,
                userMessage = "Internet connection unavailable. Using offline AI fallback if installed.",
                isFallbackEligible = true,
                sanitizedDetail = sanitized
            )
        }

        // 4. SSL / TLS security errors -> do not mask as ordinary connectivity
        if (throwable is SSLException) {
            return AiProviderError(
                category = AiErrorCategory.AUTHENTICATION,
                userMessage = "Secure connection to Gemini failed (TLS/certificate error). Please check device date/time and network security.",
                isFallbackEligible = false,
                sanitizedDetail = sanitized
            )
        }

        // 5. Rate limit / Quota errors -> fallback eligible
        if (lower.contains("429") ||
            lower.contains("quota") ||
            lower.contains("rate limit") ||
            lower.contains("resource_exhausted") ||
            lower.contains("too many requests")
        ) {
            return AiProviderError(
                category = AiErrorCategory.RATE_LIMIT,
                userMessage = "Gemini API quota or rate limit exceeded. Switching to offline fallback if available.",
                isFallbackEligible = true,
                sanitizedDetail = sanitized
            )
        }

        // 6. Server 5xx errors -> fallback eligible
        if (lower.contains("500") ||
            lower.contains("502") ||
            lower.contains("503") ||
            lower.contains("504") ||
            lower.contains("service unavailable") ||
            lower.contains("internal error") ||
            lower.contains("overloaded")
        ) {
            return AiProviderError(
                category = AiErrorCategory.SERVER_ERROR,
                userMessage = "Gemini service is temporarily unavailable. Switching to offline fallback if available.",
                isFallbackEligible = true,
                sanitizedDetail = sanitized
            )
        }

        // 7. Unknown errors -> conservative: allow fallback for report generation but preserve detail
        return AiProviderError(
            category = AiErrorCategory.UNKNOWN,
            userMessage = "AI service encountered an unexpected error.",
            isFallbackEligible = true,
            sanitizedDetail = sanitized
        )
    }

    fun classifyHttpStatus(statusCode: Int, responseSnippet: String? = null, knownSecret: String? = null): AiProviderError {
        val sanitized = CredentialSanitizer.sanitize(responseSnippet, knownSecret)
        return when (statusCode) {
            401, 403 -> AiProviderError(
                category = AiErrorCategory.AUTHENTICATION,
                userMessage = "Authentication failed (HTTP $statusCode). Please check your API key in Settings.",
                isFallbackEligible = false,
                sanitizedDetail = sanitized
            )
            429 -> AiProviderError(
                category = AiErrorCategory.RATE_LIMIT,
                userMessage = "AI provider rate limit exceeded (HTTP 429).",
                isFallbackEligible = true,
                sanitizedDetail = sanitized
            )
            in 500..599 -> AiProviderError(
                category = AiErrorCategory.SERVER_ERROR,
                userMessage = "AI provider server error (HTTP $statusCode).",
                isFallbackEligible = true,
                sanitizedDetail = sanitized
            )
            else -> AiProviderError(
                category = AiErrorCategory.UNKNOWN,
                userMessage = "AI provider returned HTTP $statusCode.",
                isFallbackEligible = true,
                sanitizedDetail = sanitized
            )
        }
    }

    /**
     * Returns true if a classified error is safe to retry transiently.
     * Authentication errors are NEVER retried.
     */
    fun isRetryable(error: AiProviderError): Boolean {
        return when (error.category) {
            AiErrorCategory.CONNECTIVITY,
            AiErrorCategory.TIMEOUT,
            AiErrorCategory.SERVER_ERROR -> true
            AiErrorCategory.AUTHENTICATION,
            AiErrorCategory.RATE_LIMIT,
            AiErrorCategory.MODEL_UNAVAILABLE,
            AiErrorCategory.HARDWARE_UNSUPPORTED,
            AiErrorCategory.INVALID_RESPONSE,
            AiErrorCategory.UNKNOWN -> false
        }
    }

    private fun isAuthenticationError(lowerMessage: String): Boolean {
        return lowerMessage.contains("api_key_invalid") ||
            lowerMessage.contains("api key not valid") ||
            lowerMessage.contains("invalid api key") ||
            lowerMessage.contains("api key expired") ||
            lowerMessage.contains("permission_denied") ||
            lowerMessage.contains("permission denied") ||
            lowerMessage.contains("unauthenticated") ||
            lowerMessage.contains("unauthorized") ||
            lowerMessage.contains("401") ||
            lowerMessage.contains("403")
    }
}
