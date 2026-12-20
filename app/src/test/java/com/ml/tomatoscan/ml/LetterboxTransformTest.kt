package com.ml.tomatoscan.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LetterboxTransformTest {
    @Test
    fun landscapeRemovesVerticalPadding() {
        val box = LetterboxTransform.create(1600, 800, 640)
            .toSourceBox(.25f, .3125f, .75f, .4375f)
        assertBox(box, .25f, .125f, .75f, .375f)
    }

    @Test
    fun portraitRemovesHorizontalPadding() {
        val box = LetterboxTransform.create(800, 1600, 640)
            .toSourceBox(.3125f, .25f, .4375f, .75f)
        assertBox(box, .125f, .25f, .375f, .75f)
    }

    @Test
    fun resizedSquareKeepsNormalizedCorners() {
        val box = LetterboxTransform.create(1280, 1280, 640)
            .toSourceBox(.15f, .25f, .55f, .75f)
        assertBox(box, .15f, .25f, .55f, .75f)
    }

    @Test
    fun oddResizeUsesActualDimensionsAndIntegerPaddingLikeColab() {
        val transform = LetterboxTransform.create(1001, 500, 640)
        assertEquals(640, transform.scaledWidth)
        assertEquals(319, transform.scaledHeight)
        assertEquals(160f, transform.offsetY, EPSILON)
        val box = transform.toSourceBox(
            .2f, (160f + 319 * .1f) / 640, .8f, (160f + 319 * .9f) / 640
        )
        assertBox(box, .2f, .1f, .8f, .9f)
    }

    @Test
    fun partiallyPaddedBoxIsClipped() {
        val box = LetterboxTransform.create(1600, 800, 640)
            .toSourceBox(-.1f, .2f, .8f, .5f)
        assertBox(box, 0f, 0f, .8f, .5f)
    }

    @Test
    fun entirelyPaddedBoxIsDropped() {
        val transform = LetterboxTransform.create(1600, 800, 640)
        assertNull(transform.toSourceBox(.2f, .1f, .8f, .25f))
    }

    @Test
    fun invalidBoxesAreDropped() {
        val transform = LetterboxTransform.create(640, 640, 640)
        assertNull(transform.toSourceBox(Float.NaN, .2f, .8f, .5f))
        assertNull(transform.toSourceBox(.8f, .2f, .2f, .5f))
    }

    private fun assertBox(
        actual: LetterboxTransform.Box?, left: Float, top: Float, right: Float, bottom: Float
    ) {
        assertNotNull(actual)
        val box = requireNotNull(actual)
        assertEquals(left, box.left, EPSILON)
        assertEquals(top, box.top, EPSILON)
        assertEquals(right, box.right, EPSILON)
        assertEquals(bottom, box.bottom, EPSILON)
    }

    private companion object {
        const val EPSILON = 1e-6f
    }
}
