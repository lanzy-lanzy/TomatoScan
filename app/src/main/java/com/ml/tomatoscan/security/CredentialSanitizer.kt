package com.ml.tomatoscan.security

/**
 * Utility for sanitizing sensitive credentials from logs, exception messages,
 * and UI-facing error text, and for validating API key formatting.
 */
object CredentialSanitizer {

    private val PLACEHOLDER_VALUES = setOf(
        "YOUR_API_KEY_HERE",
        "YOUR_GEMINI_API_KEY",
        "PLACEHOLDER",
        "REPLACE_ME",
        "API_KEY",
        "NONE",
        "NULL"
    )

    // Matches Google API keys (AIza...) and common key= / Bearer tokens
    private val GOOGLE_API_KEY_REGEX = Regex("""AIza[0-9A-Za-z_\-]{16,}""")
    private val QUERY_KEY_REGEX = Regex("""(?i)([?&](?:key|api_key|apikey|token)=)([^&\s]+)""")
    private val BEARER_TOKEN_REGEX = Regex("""(?i)(Bearer\s+)([A-Za-z0-9._\-]{12,})""")

    /**
     * Returns true if the supplied candidate looks like a usable, non-placeholder API key.
     * Note: Full validity can only be confirmed by the remote API; this prevents empty,
     * whitespace-only, or placeholder strings from triggering unnecessary network calls.
     */
    fun isPlausibleApiKey(rawKey: String?): Boolean {
        if (rawKey == null) return false
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return false
        if (PLACEHOLDER_VALUES.contains(trimmed.uppercase())) return false
        if (trimmed.any { it.isWhitespace() }) return false
        return trimmed.length >= 20
    }

    /**
     * Redacts any API keys or bearer tokens from a message before logging or UI display.
     * Also explicitly scrubs a specific [knownSecret] if provided.
     */
    fun sanitize(message: String?, knownSecret: String? = null): String {
        if (message.isNullOrEmpty()) return ""
        var sanitized = message
        if (!knownSecret.isNullOrBlank() && knownSecret.length >= 6) {
            sanitized = sanitized.replace(knownSecret, "[REDACTED]")
        }
        sanitized = GOOGLE_API_KEY_REGEX.replace(sanitized, "[REDACTED_API_KEY]")
        sanitized = QUERY_KEY_REGEX.replace(sanitized, "$1[REDACTED]")
        sanitized = BEARER_TOKEN_REGEX.replace(sanitized, "$1[REDACTED]")
        return sanitized
    }

    /**
     * Returns a non-sensitive status label for UI display.
     * Never exposes any characters of the stored credential.
     */
    fun maskedStatus(isConfigured: Boolean): String {
        return if (isConfigured) {
            "Configured (Encrypted in Android Keystore)"
        } else {
            "Not configured — Gemini disabled"
        }
    }
}
