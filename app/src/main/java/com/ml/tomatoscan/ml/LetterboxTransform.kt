package com.ml.tomatoscan.ml

import kotlin.math.min

/** The actual bitmap size and placement used to draw the letterboxed model input. */
internal class LetterboxTransform private constructor(
    private val inputSize: Int,
    val scaledWidth: Int,
    val scaledHeight: Int,
) {
    val offsetX = (inputSize - scaledWidth) / 2f
    val offsetY = (inputSize - scaledHeight) / 2f

    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float)

    /**
     * Maps normalized model-input corners to normalized source-image corners.
     * Clips partial overlaps and drops boxes with no area inside the source image.
     */
    fun toSourceBox(left: Float, top: Float, right: Float, bottom: Float): Box? {
        if (!left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) {
            return null
        }
        fun sourceX(x: Float) = ((x * inputSize - offsetX) / scaledWidth).coerceIn(0f, 1f)
        fun sourceY(y: Float) = ((y * inputSize - offsetY) / scaledHeight).coerceIn(0f, 1f)

        val box = Box(sourceX(left), sourceY(top), sourceX(right), sourceY(bottom))
        return box.takeIf { it.left < it.right && it.top < it.bottom }
    }

    companion object {
        fun create(width: Int, height: Int, inputSize: Int): LetterboxTransform {
            require(width > 0 && height > 0 && inputSize > 0)
            val scale = min(inputSize.toFloat() / width, inputSize.toFloat() / height)
            return LetterboxTransform(
                inputSize,
                (width * scale).toInt().coerceIn(1, inputSize),
                (height * scale).toInt().coerceIn(1, inputSize),
            )
        }
    }
}
