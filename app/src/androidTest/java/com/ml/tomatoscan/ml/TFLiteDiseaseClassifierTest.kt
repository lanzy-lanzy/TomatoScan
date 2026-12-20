package com.ml.tomatoscan.ml

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ml.tomatoscan.config.ModelConfig
import com.ml.tomatoscan.data.DiseaseKnowledgeBase
import com.ml.tomatoscan.models.DiseaseClass
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
class TFLiteDiseaseClassifierTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun labelsMatchExportAndHaveOfflineGuidance() {
        val labels = InstrumentationRegistry.getInstrumentation().context.assets
            .open("classifier_labels.txt").bufferedReader().use { it.readLines() }
        assertEquals(labels, DiseaseClass.classifierLabels.map { it.name.lowercase() })
        labels.indices.forEach { index ->
            val name = DiseaseClass.fromModelIndex(index).displayName
            assertNotEquals("Diagnostic", DiseaseKnowledgeBase.forDisease(name).category)
        }
        assertEquals(DiseaseClass.UNCERTAIN, DiseaseClass.fromModelIndex(labels.size))
    }

    @Test
    fun classifierMatchesRawRgbWithCenteredZeroPadding() = runBlocking {
        val leaf = Bitmap.createBitmap(320, 160, Bitmap.Config.ARGB_8888)
        leaf.eraseColor(Color.rgb(32, 153, 75))

        // Build the expected tensor independently of the production bitmap conversion.
        val input = ByteBuffer.allocateDirect(320 * 320 * 3 * 4).order(ByteOrder.nativeOrder())
        for (y in 0 until 320) {
            repeat(320) {
                if (y in 80 until 240) {
                    input.putFloat(32f).putFloat(153f).putFloat(75f)
                } else {
                    input.putFloat(0f).putFloat(0f).putFloat(0f)
                }
            }
        }
        input.rewind()
        val expected = arrayOf(FloatArray(10))
        Interpreter(FileUtil.loadMappedFile(context, ModelConfig.TFLITE_MODEL_PATH)).use {
            it.run(input, expected)
        }
        val classifier = TFLiteDiseaseClassifier(context)
        try {
            val result = classifier.classify(leaf)
            val scores = result.allProbabilities.values.toFloatArray()
            assertArrayEquals(expected.single(), scores, 0.0001f)
            assertEquals(1f, scores.sum(), 0.0001f)
            assertEquals(scores.max(), result.confidence, 0f)
            assertEquals(result.confidence, result.allProbabilities.getValue(result.diseaseClass), 0f)
        } finally {
            classifier.close()
        }
    }
}
