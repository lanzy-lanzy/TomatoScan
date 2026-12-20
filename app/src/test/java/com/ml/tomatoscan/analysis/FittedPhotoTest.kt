package com.ml.tomatoscan.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FittedPhotoTest {
    @Test fun portraitIgnoresSideMargins() {
        val frame = FittedPhoto(600, 1200, 800, 800)
        assertNull(frame.targetAt(140f, 400f))
        assertEquals(LeafTarget(.25f, .5f), frame.targetAt(300f, 400f))
        assertNull(frame.targetAt(610f, 500f))
    }

    @Test fun landscapeIgnoresTopAndBottomMargins() {
        val frame = FittedPhoto(1200, 600, 800, 800)
        assertNull(frame.targetAt(400f, 140f))
        assertEquals(LeafTarget(.5f, .75f), frame.targetAt(400f, 500f))
        assertNull(frame.targetAt(500f, 610f))
    }

    @Test fun zeroSizeCannotSelectALeaf() {
        assertNull(FittedPhoto(600, 600, 0, 0).targetAt(0f, 0f))
    }
}
