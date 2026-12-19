package com.ml.tomatoscan.config

import com.ml.tomatoscan.BuildConfig
import com.ml.tomatoscan.security.CredentialStore

/**
 * Configuration for Google Gemini AI integration.
 *
 * Gemini availability is determined automatically from whether a valid, non-empty
 * API key is stored in [CredentialStore] (encrypted at rest via Android Keystore).
 * No manual "Enable Gemini" toggle or build-time BuildConfig API key is used.
 */
object GeminiConfig {

    /**
     * Gemini model name to use for diagnostic report generation.
     */
    val MODEL_NAME: String
        get() = BuildConfig.GEMINI_MODEL_NAME

    /**
     * Temperature parameter for generation (0.0 = deterministic).
     */
    const val TEMPERATURE = 0.0f

    /**
     * Top-P (nucleus sampling) parameter.
     */
    const val TOP_P = 0.1f

    /**
     * Top-K parameter for token selection.
     */
    const val TOP_K = 1

    /**
     * Maximum number of retry attempts for transient API errors (connectivity/timeout/5xx).
     * Authentication errors are never retried.
     */
    const val MAX_RETRIES = 2

    /**
     * Timeout for individual Gemini API requests in milliseconds.
     */
    const val TIMEOUT_MS = 25_000L

    /**
     * Initial backoff delay in milliseconds before retrying a transient error.
     */
    const val INITIAL_RETRY_DELAY_MS = 800L

    /**
     * Automatically determines whether Gemini integration is enabled based solely
     * on the presence of a plausible, non-empty API key in secure credential storage.
     */
    fun isEnabled(credentialStore: CredentialStore): Boolean = credentialStore.hasGeminiApiKey()
}
