package com.ml.tomatoscan.ai

import android.graphics.Bitmap
import com.ml.tomatoscan.ml.ClassificationResult
import com.ml.tomatoscan.models.DiagnosticReport

/**
 * Common interface for generative AI providers (Google Gemini primary, Local Llama fallback).
 */
interface DiagnosticAiProvider {

    val providerType: AiProviderType

    /**
     * Checks whether this provider is currently configured and ready to serve requests.
     */
    suspend fun isAvailable(): Boolean

    /**
     * Generates a structured 3–5 sentence formal diagnostic report for a classified tomato leaf.
     */
    suspend fun generateDiagnosticReport(
        croppedLeaf: Bitmap,
        classification: ClassificationResult
    ): AiProviderResult<DiagnosticReport>

    /**
     * Optionally validates whether [bitmap] contains a tomato leaf before YOLO inference.
     * Providers without vision support should return a [AiErrorCategory.MODEL_UNAVAILABLE] failure.
     */
    suspend fun validateIsTomatoLeaf(bitmap: Bitmap): AiProviderResult<Pair<Boolean, String>>
}
