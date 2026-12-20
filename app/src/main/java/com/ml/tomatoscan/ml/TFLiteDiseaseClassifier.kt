package com.ml.tomatoscan.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.ml.tomatoscan.config.ModelConfig
import com.ml.tomatoscan.models.DiseaseClass
import com.ml.tomatoscan.utils.ImagePreprocessor
import com.ml.tomatoscan.utils.ModelPerformanceMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** EfficientNetV2B0 classifier for a single cropped tomato leaf. */
class TFLiteDiseaseClassifier(context: Context) : DiseaseClassifier {
    private val size = ModelConfig.TFLITE_INPUT_SIZE
    private val labels = DiseaseClass.classifierLabels
    private val interpreter = Interpreter(
        FileUtil.loadMappedFile(context, ModelConfig.TFLITE_MODEL_PATH),
        Interpreter.Options().setNumThreads(4)
    )

    init {
        val input = interpreter.getInputTensor(0)
        val output = interpreter.getOutputTensor(0)
        if (input.dataType() != DataType.FLOAT32 || !input.shape().contentEquals(intArrayOf(1, size, size, 3)) ||
            output.dataType() != DataType.FLOAT32 || !output.shape().contentEquals(intArrayOf(1, labels.size))
        ) {
            interpreter.close()
            error("Classifier requires Float32 [1, $size, $size, 3] input and [1, ${labels.size}] output")
        }
    }

    override suspend fun classify(bitmap: Bitmap): ClassificationResult = withContext(Dispatchers.Default) {
        val start = System.currentTimeMillis()
        val input = classifierInput(bitmap)
        val output = arrayOf(FloatArray(labels.size))
        synchronized(interpreter) {
            interpreter.run(input, output)
        }
        ModelPerformanceMonitor.recordClassificationTime(System.currentTimeMillis() - start)

        val scores = output.single()
        check(scores.all { it in 0f..1f }) { "Invalid classifier probabilities" }
        val best = scores.indices.maxBy { scores[it] }
        ClassificationResult(
            diseaseClass = labels[best],
            confidence = scores[best],
            allProbabilities = labels.indices.associate { labels[it] to scores[it] }
        )
    }

    private fun classifierInput(bitmap: Bitmap): ByteBuffer {
        val image = ImagePreprocessor.preprocessForClassification(bitmap)
        val pixels = IntArray(size * size)
        image.getPixels(pixels, 0, size, 0, 0, size, size)
        image.recycle()

        // The export includes scaling. Supply interleaved RGB values in [0, 255].
        val input = ByteBuffer.allocateDirect(pixels.size * 3 * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
        for (pixel in pixels) {
            input.putFloat(Color.red(pixel).toFloat())
            input.putFloat(Color.green(pixel).toFloat())
            input.putFloat(Color.blue(pixel).toFloat())
        }
        input.rewind()
        return input
    }

    override fun getSupportedClasses(): List<DiseaseClass> = labels

    override fun close() = synchronized(interpreter) { interpreter.close() }
}
