package com.ml.tomatoscan.ui.screens.analysis

import android.content.Context
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ml.tomatoscan.R
import com.ml.tomatoscan.models.ScanResult
import java.text.NumberFormat
import java.util.Locale

internal class ScanSpeech(private val context: Context, private val preferredLocale: Locale) {
    private val ui = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var locale = Locale.US
    private var sequence = 0L
    private var utterance: String? = null
    private var closed = false

    var ready by mutableStateOf(false)
        private set
    var speaking by mutableStateOf(false)
        private set
    var unavailable by mutableStateOf(false)
        private set

    fun open() {
        engine = TextToSpeech(context.applicationContext) { status ->
            // Post even on an immediate callback so the engine field is initialized.
            ui.post { if (!closed) configure(status) }
        }
    }

    private fun configure(status: Int) {
        val tts = engine ?: return
        if (status != TextToSpeech.SUCCESS) {
            unavailable = true
            return
        }
        val offline = tts.voices.orEmpty().filterNot { it.isNetworkConnectionRequired }
        fun language(locale: Locale) = if (locale.language == "fil") "tl" else locale.language
        val chosen = listOf(preferredLocale, Locale.US).firstOrNull { requested ->
            offline.filter { language(it.locale) == language(requested) }
                .sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale == requested }
                    .thenByDescending { it.quality })
                .any { tts.setVoice(it) == TextToSpeech.SUCCESS }
        }
        if (chosen == null) {
            unavailable = true
            return
        }
        locale = chosen
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finish(utteranceId)
            @Deprecated("Compatibility with older speech engines")
            override fun onError(utteranceId: String?) = finish(utteranceId)
            override fun onError(utteranceId: String?, errorCode: Int) = finish(utteranceId)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finish(utteranceId)
        })
        ready = true
    }

    private fun finish(id: String?) {
        ui.post {
            if (!closed && id != null && id == utterance) {
                utterance = null
                speaking = false
            }
        }
    }

    fun speak(scan: ScanResult) {
        val tts = engine?.takeIf { ready } ?: return
        val report = scan.diagnosticReport
        val modelLabel = scan.onDeviceDiagnosis?.takeIf { it.isNotBlank() }
        val reportLabel = report?.diseaseName?.takeIf { it.isNotBlank() }
        val agreement = modelLabel != null && modelLabel.equals(reportLabel, ignoreCase = true)
        val healthy = agreement && modelLabel.equals("Healthy", ignoreCase = true)
        val uncertain = report?.isUncertain == true || !agreement || scan.quality.equals("Uncertain", true)
        val resources = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(locale) }
        ).resources
        fun line(id: Int, vararg args: Any): String = resources.getString(id, *args)

        val summary = when {
            report == null -> line(R.string.scan_voice_failed)
            uncertain -> line(R.string.scan_voice_unclear)
            healthy -> line(R.string.scan_voice_healthy)
            else -> line(R.string.scan_voice_match, modelLabel.orEmpty())
        }
        val score = scan.onDeviceConfidence?.takeIf { it.isFinite() && it in 0f..1f }
        val detail = if (report != null && agreement && score != null) {
            val percent = NumberFormat.getPercentInstance(locale).format(score)
            line(R.string.scan_voice_score, percent)
        } else ""
        tts.setPitch(if (healthy && !uncertain) 1.08f else 1.0f)
        tts.setSpeechRate(if (uncertain) 0.88f else 0.96f)
        val id = "scan-${++sequence}"
        utterance = id
        speaking = true
        if (tts.speak(listOf(summary, detail).filter { it.isNotBlank() }.joinToString(" "),
                TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
            finish(id)
        }
    }

    fun stop() {
        utterance = null
        speaking = false
        engine?.stop()
    }

    fun close() {
        closed = true
        stop()
        engine?.shutdown()
        engine = null
    }
}

@Composable
internal fun rememberScanSpeech(context: Context, locale: Locale): ScanSpeech {
    val speech = remember(context, locale) { ScanSpeech(context, locale) }
    DisposableEffect(speech) {
        speech.open()
        onDispose { speech.close() }
    }
    return speech
}
