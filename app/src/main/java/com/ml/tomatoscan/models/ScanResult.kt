package com.ml.tomatoscan.models

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import java.util.Locale

@Parcelize
data class ScanResult(
    val imageUrl: String = "",
    val quality: String = "",
    val confidence: Float = 0.0f,
    val timestamp: Long = 0L,
    // New fields for disease analysis
    val diseaseDetected: String = "",
    val severity: String = "",
    val description: String = "",
    val recommendations: List<String> = emptyList(),
    val treatmentOptions: List<String> = emptyList(),
    val preventionMeasures: List<String> = emptyList(),
    // Formal diagnostic report from pipeline
    val diagnosticReport: DiagnosticReport? = null,
    // Present only for a fresh on-device prediction. Report text is not a model score.
    val onDeviceDiagnosis: String? = null,
    val onDeviceConfidence: Float? = null
) : Parcelable {

    /**
     * Confidence normalized to a 0..100 percentage scale, consistent across
     * Analysis, Diagnostic Report, and History screens.
     */
    val confidencePercentage: Float
        get() {
            val normalized = when {
                confidence > 1.0f -> confidence
                confidence > 0.0f -> confidence * 100f
                else -> {
                    val reportText = diagnosticReport?.confidenceLevel ?: ""
                    val match = Regex("(\\d+(?:\\.\\d+)?)\\s*%").find(reportText)
                    match?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: 0f
                }
            }
            return normalized.coerceIn(0f, 100f)
        }

    /**
     * Formatted percentage string (e.g., "98.2%") for consistent display everywhere.
     */
    val formattedConfidence: String
        get() = String.format(Locale.US, "%.1f%%", confidencePercentage)
}
