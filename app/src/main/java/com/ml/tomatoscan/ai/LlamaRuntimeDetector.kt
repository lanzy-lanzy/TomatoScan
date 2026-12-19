package com.ml.tomatoscan.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Protocol flavor detected on the local Llama HTTP runtime.
 */
enum class LlamaRuntimeApiType {
    OLLAMA,
    OPENAI_COMPATIBLE,
    NONE
}

/**
 * Snapshot of local Llama runtime, installed models, GGUF files, and hardware readiness.
 */
data class LlamaAvailability(
    val isReady: Boolean,
    val apiType: LlamaRuntimeApiType,
    val resolvedModelName: String?,
    val installedModels: List<String>,
    val localGgufFiles: List<String>,
    val hardwareProfile: DeviceHardwareProfile,
    val detailMessage: String
)

/**
 * Detects whether a local Llama runtime and required model are installed and reachable,
 * without blocking the main UI thread or downloading any model weights automatically.
 */
open class LlamaRuntimeDetector(
    private val context: Context,
    private val config: LlamaConfig = LlamaConfig(context),
    private val hardwareChecker: HardwareProfileProvider = AndroidHardwareChecker(context)
) {

    open suspend fun detect(): LlamaAvailability = withContext(Dispatchers.IO) {
        val hardware = hardwareChecker.getProfile()
        val ggufFiles = findLocalGgufFiles()
        val baseUrl = config.getEndpointUrl()
        val preferredModel = config.getPreferredModel()

        // Only probe loopback/local endpoints for safety (prevents accidental remote exfiltration)
        if (!isLocalEndpoint(baseUrl)) {
            return@withContext LlamaAvailability(
                isReady = false,
                apiType = LlamaRuntimeApiType.NONE,
                resolvedModelName = null,
                installedModels = emptyList(),
                localGgufFiles = ggufFiles,
                hardwareProfile = hardware,
                detailMessage = "Local Llama endpoint must use localhost / 127.0.0.1 for offline privacy."
            )
        }

        // 1. Try Ollama-compatible /api/tags
        val ollamaModels = probeOllamaModels(baseUrl)
        if (ollamaModels != null) {
            val resolved = selectModel(ollamaModels, preferredModel)
            return@withContext if (resolved != null) {
                LlamaAvailability(
                    isReady = true,
                    apiType = LlamaRuntimeApiType.OLLAMA,
                    resolvedModelName = resolved,
                    installedModels = ollamaModels,
                    localGgufFiles = ggufFiles,
                    hardwareProfile = hardware,
                    detailMessage = "Local Llama ready ($resolved via Ollama)"
                )
            } else {
                LlamaAvailability(
                    isReady = false,
                    apiType = LlamaRuntimeApiType.OLLAMA,
                    resolvedModelName = null,
                    installedModels = emptyList(),
                    localGgufFiles = ggufFiles,
                    hardwareProfile = hardware,
                    detailMessage = "Local Ollama runtime running, but no Llama model is installed. Install one manually (e.g. llama3.2:1b)."
                )
            }
        }

        // 2. Try llama.cpp / OpenAI-compatible /v1/models
        val openAiModels = probeOpenAiCompatibleModels(baseUrl)
        if (openAiModels != null) {
            val resolved = selectModel(openAiModels, preferredModel)
            return@withContext if (resolved != null) {
                LlamaAvailability(
                    isReady = true,
                    apiType = LlamaRuntimeApiType.OPENAI_COMPATIBLE,
                    resolvedModelName = resolved,
                    installedModels = openAiModels,
                    localGgufFiles = ggufFiles,
                    hardwareProfile = hardware,
                    detailMessage = "Local Llama ready ($resolved via llama.cpp server)"
                )
            } else {
                LlamaAvailability(
                    isReady = false,
                    apiType = LlamaRuntimeApiType.OPENAI_COMPATIBLE,
                    resolvedModelName = null,
                    installedModels = emptyList(),
                    localGgufFiles = ggufFiles,
                    hardwareProfile = hardware,
                    detailMessage = "Local llama.cpp server detected, but no model is loaded."
                )
            }
        }

        // 3. Report whether GGUF files exist locally even if no runtime daemon is active
        val detail = when {
            ggufFiles.isNotEmpty() ->
                "GGUF model found (${ggufFiles.first()}), but local Llama runtime is not running at $baseUrl."
            !hardware.isSuitableForLocalLlama ->
                "Not installed (device RAM is below recommended 4 GB for local Llama; on-device YOLOv11 remains active)."
            else ->
                "Not installed (start a local Llama runtime at $baseUrl to enable offline LLM reports)."
        }

        LlamaAvailability(
            isReady = false,
            apiType = LlamaRuntimeApiType.NONE,
            resolvedModelName = null,
            installedModels = emptyList(),
            localGgufFiles = ggufFiles,
            hardwareProfile = hardware,
            detailMessage = detail
        )
    }

    internal fun findLocalGgufFiles(): List<String> {
        val dir = File(context.filesDir, LlamaConfig.GGUF_RELATIVE_DIR)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) && it.length() > 0L }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }

    internal fun isLocalEndpoint(urlString: String): Boolean {
        return try {
            val host = URL(urlString).host.lowercase()
            host == "127.0.0.1" || host == "localhost" || host == "::1"
        } catch (_: Exception) {
            false
        }
    }

    private fun probeOllamaModels(baseUrl: String): List<String>? {
        val body = httpGet("$baseUrl/api/tags") ?: return null
        return try {
            val json = JSONObject(body)
            val modelsArray = json.optJSONArray("models") ?: return emptyList()
            buildList {
                for (i in 0 until modelsArray.length()) {
                    val item = modelsArray.optJSONObject(i)
                    val name = item?.optString("name", "")?.trim()
                    if (!name.isNullOrEmpty()) add(name)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun probeOpenAiCompatibleModels(baseUrl: String): List<String>? {
        val body = httpGet("$baseUrl/v1/models") ?: return null
        return try {
            val json = JSONObject(body)
            val dataArray = json.optJSONArray("data") ?: return emptyList()
            buildList {
                for (i in 0 until dataArray.length()) {
                    val item = dataArray.optJSONObject(i)
                    val id = item?.optString("id", "")?.trim()
                    if (!id.isNullOrEmpty()) add(id)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun selectModel(installed: List<String>, preferred: String): String? {
        if (installed.isEmpty()) return null
        return installed.firstOrNull { it.equals(preferred, ignoreCase = true) }
            ?: installed.firstOrNull { it.contains("llama", ignoreCase = true) }
            ?: installed.first()
    }

    private fun httpGet(urlString: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = LlamaConfig.HEALTH_CHECK_TIMEOUT_MS
                readTimeout = LlamaConfig.HEALTH_CHECK_TIMEOUT_MS
            }
            if (connection.responseCode in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
