package com.ml.tomatoscan.security

/**
 * Abstraction for secure local credential storage.
 *
 * Implementations must encrypt credentials at rest using platform-native key management
 * (Android Keystore in production) and decrypt them only when needed for authenticated requests.
 */
interface CredentialStore {

    /**
     * Saves or clears the Gemini API key.
     * Passing a blank string clears the stored key and disables Gemini integration.
     */
    fun saveGeminiApiKey(apiKey: String)

    /**
     * Decrypts and returns the Gemini API key on demand, or null if not configured or unreadable.
     * Callers must never log, serialize, or expose the returned value in UI or exceptions.
     */
    fun getGeminiApiKey(): String?

    /**
     * Returns true if a plausible, non-empty Gemini API key is currently stored.
     */
    fun hasGeminiApiKey(): Boolean

    /**
     * Permanently removes the stored Gemini API key from local storage.
     */
    fun clearGeminiApiKey()

    /**
     * Returns a safe, non-sensitive status description suitable for UI display.
     */
    fun getMaskedKeyStatus(): String = CredentialSanitizer.maskedStatus(hasGeminiApiKey())
}
