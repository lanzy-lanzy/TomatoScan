package com.ml.tomatoscan.analysis

/** A normalized position in the upright source image, excluding any preview padding. */
data class LeafTarget(val x: Float, val y: Float) {
    init {
        require(x in 0f..1f && y in 0f..1f)
    }
}

class FittedPhoto(imageWidth: Int, imageHeight: Int, viewWidth: Int, viewHeight: Int) {
    private val scale = minOf(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
    val width = imageWidth * scale
    val height = imageHeight * scale
    val left = (viewWidth - width) / 2
    val top = (viewHeight - height) / 2

    fun targetAt(tapX: Float, tapY: Float): LeafTarget? {
        val x = (tapX - left) / width
        val y = (tapY - top) / height
        return if (x in 0f..1f && y in 0f..1f) LeafTarget(x, y) else null
    }
}
