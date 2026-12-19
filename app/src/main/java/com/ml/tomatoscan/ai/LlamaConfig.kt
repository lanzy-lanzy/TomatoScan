package com.ml.tomatoscan.ai

import android.content.Context

/**
 * Configuration for the local offline Llama runtime (e.g., Ollama or llama.cpp server
 * running locally on-device via Termux/local daemon, or a local GGUF model directory).
 *
 * TomatoScan NEVER automatically downloads multi-GB model weights without explicit user consent.
 */
class LlamaConfig(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getEndpointUrl(): String {
        return prefs.getString(KEY_ENDPOINT_URL, DEFAULT_ENDPOINT_URL)
            ?.trim()
            ?.trimEnd('/')
            .takeUnless { it.isNullOrBlank() }
            ?: DEFAULT_ENDPOINT_URL
    }

    fun setEndpointUrl(url: String) {
        val normalized = url.trim().trimEnd('/')
        prefs.edit()
            .putString(KEY_ENDPOINT_URL, normalized.ifBlank { DEFAULT_ENDPOINT_URL })
            .apply()
    }

    fun getPreferredModel(): String {
        return prefs.getString(KEY_MODEL_NAME, DEFAULT_MODEL_NAME)
            ?.trim()
            .takeUnless { it.isNullOrBlank() }
            ?: DEFAULT_MODEL_NAME
    }

    fun setPreferredModel(modelName: String) {
        val normalized = modelName.trim()
        prefs.edit()
            .putString(KEY_MODEL_NAME, normalized.ifBlank { DEFAULT_MODEL_NAME })
            .apply()
    }

    fun resetDefaults() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "llama_runtime_prefs"
        private const val KEY_ENDPOINT_URL = "endpoint_url"
        private const val KEY_MODEL_NAME = "preferred_model"

        const val DEFAULT_ENDPOINT_URL = "http://127.0.0.1:11434"
        const val DEFAULT_MODEL_NAME = "llama3.2:1b"
        const val HEALTH_CHECK_TIMEOUT_MS = 1_500
        const val INFERENCE_CONNECT_TIMEOUT_MS = 3_000
        const val INFERENCE_READ_TIMEOUT_MS = 25_000
        const val GGUF_RELATIVE_DIR = "models/llama"
    }
}
