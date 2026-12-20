package com.ml.tomatoscan.data.database.converters

import androidx.room.TypeConverter
import com.ml.tomatoscan.models.DiagnosticReport
import org.json.JSONObject

/**
 * Type converter for DiagnosticReport to store in Room database.
 * Converts DiagnosticReport objects to JSON strings and vice versa.
 */
class DiagnosticReportConverter {
    
    @TypeConverter
    fun fromDiagnosticReport(report: DiagnosticReport?): String? {
        if (report == null) {
            return null
        }
        
        return try {
            val json = JSONObject()
            json.put("diseaseName", report.diseaseName)
            json.put("observedSymptoms", report.observedSymptoms)
            json.put("confidenceLevel", report.confidenceLevel)
            json.put("managementRecommendation", report.managementRecommendation)
            json.put("fullReport", report.fullReport)
            json.put("isUncertain", report.isUncertain)
            json.put("timestamp", report.timestamp)
            json.put("modelVersion", report.modelVersion)
            json.put("aiProvider", report.aiProvider)
            json.put("leafConfidence", report.leafConfidence)
            json.put("modelLabel", report.modelLabel)
            json.put("modelConfidence", report.modelConfidence)
            report.leafBounds?.let {
                json.put("leafBounds", org.json.JSONArray(listOf(it.left, it.top, it.right, it.bottom)))
            }
            json.toString()
        } catch (e: Exception) {
            android.util.Log.e("DiagnosticReportConverter", "Error converting diagnostic report to JSON", e)
            null
        }
    }
    
    @TypeConverter
    fun toDiagnosticReport(json: String?): DiagnosticReport? {
        if (json == null || json.isBlank()) {
            return null
        }
        
        return try {
            val jsonObject = JSONObject(json)
            fun score(key: String) = jsonObject.optDouble(key).toFloat().takeIf { it in 0f..1f }
            val bounds = jsonObject.optJSONArray("leafBounds")?.takeIf { it.length() == 4 }?.let { array ->
                val b = FloatArray(4) { array.optDouble(it).toFloat() }
                if (b.all { it in 0f..1f } && b[0] < b[2] && b[1] < b[3])
                    android.graphics.RectF(b[0], b[1], b[2], b[3]) else null
            }
            DiagnosticReport(
                leafConfidence = score("leafConfidence"),
                modelConfidence = score("modelConfidence"),
                modelLabel = jsonObject.optString("modelLabel").takeIf { it.isNotBlank() },
                leafBounds = bounds,
                diseaseName = jsonObject.optString("diseaseName", "Unknown"),
                observedSymptoms = jsonObject.optString("observedSymptoms", ""),
                confidenceLevel = jsonObject.optString("confidenceLevel", ""),
                managementRecommendation = jsonObject.optString("managementRecommendation", ""),
                fullReport = jsonObject.optString("fullReport", ""),
                isUncertain = jsonObject.optBoolean("isUncertain", false),
                timestamp = jsonObject.optLong("timestamp", System.currentTimeMillis()),
                modelVersion = jsonObject.optString("modelVersion", "1.0.0"),
                aiProvider = jsonObject.optString("aiProvider", "On-Device YOLOv11")
            )
        } catch (e: Exception) {
            android.util.Log.e("DiagnosticReportConverter", "Error parsing diagnostic report JSON", e)
            null
        }
    }
}
