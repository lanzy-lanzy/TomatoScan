package com.ml.tomatoscan.ml

/** The actual bitmap size and placement used to draw the letterboxed model input. */
internal class LetterboxTransform private constructor(
    private val inputSize: Int,
    val scaledWidth: Int,
    val scaledHeight: Int,
) {
    val offsetX = ((inputSize - scaledWidth) / 2).toFloat()
    val offsetY = ((inputSize - scaledHeight) / 2).toFloat()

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
            val longest = maxOf(width, height)
            return LetterboxTransform(
                inputSize,
                (width * inputSize / longest).coerceIn(1, inputSize),
                (height * inputSize / longest).coerceIn(1, inputSize),
            )
        }
    }
}
