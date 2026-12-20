package com.ml.tomatoscan.ml

import android.graphics.Bitmap
import android.graphics.Rect
import com.ml.tomatoscan.R
import com.ml.tomatoscan.ui.screens.analysis.lightingAdvice
import android.graphics.Color
import android.graphics.RectF
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ml.tomatoscan.data.database.converters.DiagnosticReportConverter
import com.ml.tomatoscan.models.DiagnosticReport
import com.ml.tomatoscan.utils.ImageQualityValidator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LeafScanTest {
    @Test fun modelEvidenceSurvivesHistoryAndLegacyReportsStillOpen() {
        val converter = DiagnosticReportConverter()
        val report = DiagnosticReport("Healthy", "", "", "", "",
            leafConfidence = .86f, modelLabel = "Healthy", modelConfidence = .96f,
            leafBounds = RectF(.1f, .15f, .8f, .9f))
        assertEquals(report, converter.toDiagnosticReport(converter.fromDiagnosticReport(report)))
        val old = requireNotNull(converter.toDiagnosticReport("""{"diseaseName":"Healthy"}"""))
        assertNull(old.modelConfidence)
        assertNull(old.leafBounds)
    }

    @Test fun cameraSamplesBrightnessInsideCropIgnoringRowPadding() {
        val data = java.nio.ByteBuffer.allocate(64 * 32)
        val crop = Rect(0, 0, 32, 32)
        for ((luma, expected) in listOf(0 to R.string.capture_more_light, 125 to null, 235 to R.string.capture_less_glare)) {
            for (y in 0 until 32) for (x in 0 until 32) data.put(y * 64 + x, luma.toByte())
            assertEquals(expected, lightingAdvice(data, 64, 1, crop))
        }
    }

    @Test fun qualityRejectsTinyAndUnusablePhotos() {
        for (color in listOf(Color.BLACK, Color.WHITE, Color.GREEN)) {
            val photo = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
            photo.eraseColor(color)
            val quality = ImageQualityValidator.validateImageQuality(photo)
            assertFalse(quality.isValid)
            assertTrue(quality.suggestions.isNotEmpty())
            assertFalse(photo.isRecycled)
        }
        val tiny = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        assertFalse(ImageQualityValidator.validateImageQuality(tiny).isValid)
        assertFalse(tiny.isRecycled)
    }

    @Test fun singleClassDetectorCanRunOnPortraitAndLandscape() = runBlocking {
        val detector = YoloLeafDetector(InstrumentationRegistry.getInstrumentation().targetContext)
        try {
            for ((w,h) in listOf(480 to 640, 640 to 480)) {
                val bitmap = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.GRAY)
                detector.detectLeaves(bitmap).forEach {
                    assertTrue(it.confidence in detector.getConfidenceThreshold()..1f)
                    assertTrue(RectF(0f,0f,1f,1f).contains(it.boundingBox))
                }
                assertFalse(bitmap.isRecycled)
            }
        } finally {
            detector.close()
        }
    }
}
