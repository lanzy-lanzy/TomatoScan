package com.ml.tomatoscan.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import com.ml.tomatoscan.config.ModelConfig
import com.ml.tomatoscan.utils.ModelPerformanceMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * YOLOv11-based implementation of LeafDetector for detecting tomato leaves in images.
 * 
 * This class uses TensorFlow Lite to run a YOLOv11 object detection model that identifies
 * tomato leaf regions in images. It handles preprocessing (640x640 resize), inference,
 * and post-processing with Non-Maximum Suppression (NMS) to filter overlapping detections.
 * 
 * Requirements addressed:
 * - 1.1: Load YOLOv11 model and process images for leaf detection
 * - 1.5: Execute detection within performance constraints
 */
class YoloLeafDetector(private val context: Context) : LeafDetector {
    
    private var interpreter: Interpreter? = null
    private var isChannelsFirst: Boolean = false
    private val confidenceThreshold = ModelConfig.DETECTION_CONFIDENCE_THRESHOLD
    private val inputSize = ModelConfig.YOLO_INPUT_SIZE
    private val nmsThreshold = ModelConfig.NMS_IOU_THRESHOLD
    
    companion object {
        private const val TAG = "YoloLeafDetector"
        private const val PIXEL_SIZE = 3 // RGB
        private const val BYTES_PER_CHANNEL = 4 // Float32
        private const val NUM_THREADS = 4
    }
    
    init {
        loadModel()
    }
    
    /**
     * Loads the YOLOv11 model from assets
     */
    private fun loadModel() {
        try {
            val modelBuffer = FileUtil.loadMappedFile(context, ModelConfig.YOLO_MODEL_PATH)
            val options = Interpreter.Options().apply {
                setNumThreads(NUM_THREADS)
                setUseNNAPI(false) // Disable NNAPI for better compatibility
            }
            val model = Interpreter(modelBuffer, options)
            interpreter = model
            val input = model.getInputTensor(0)
            val output = model.getOutputTensor(0)
            val inputShape = input.shape()
            isChannelsFirst = inputShape.contentEquals(intArrayOf(1, 3, inputSize, inputSize))
            check(input.dataType() == DataType.FLOAT32 && (isChannelsFirst ||
                inputShape.contentEquals(intArrayOf(1, inputSize, inputSize, 3)))) { "Invalid detector input" }
            check(output.dataType() == DataType.FLOAT32 &&
                output.shape().contentEquals(intArrayOf(1, 5, 8400))) { "Expected a single-class YOLO11s detector" }
            Log.d(
                TAG,
                "YOLOv11 model loaded successfully from ${ModelConfig.YOLO_MODEL_PATH} | " +
                    "inputShape=${inputShape.joinToString(",", "[", "]")} | " +
                    "layout=${if (isChannelsFirst) "NCHW" else "NHWC"}"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error loading YOLOv11 model: ${e.message}", e)
            Log.w(TAG, "YOLOv11 detector will not function until model is available at ${ModelConfig.YOLO_MODEL_PATH}")
            interpreter?.close()
            interpreter = null
        }
    }

    
    /**
     * Detects all tomato leaves in the provided image.
     * Performs preprocessing, inference, and NMS post-processing.
     */
    override suspend fun detectLeaves(bitmap: Bitmap): List<DetectionResult> = withContext(Dispatchers.Default) {
        require(bitmap.width > 0 && bitmap.height > 0) {
            "Invalid bitmap: width=${bitmap.width}, height=${bitmap.height}"
        }
        
        val interpreter = interpreter ?: throw IllegalStateException("Model not loaded")
        
        try {
            // Preprocess image to 640x640
            val transform = LetterboxTransform.create(bitmap.width, bitmap.height, inputSize)
            val preprocessedBitmap = preprocessForDetection(bitmap, transform)
            val inputBuffer = try {
                bitmapToByteBuffer(preprocessedBitmap)
            } finally {
                if (preprocessedBitmap !== bitmap) preprocessedBitmap.recycle()
            }
            
            val outputBuffer = Array(1) { Array(5) { FloatArray(8400) } }
            val startTime = System.currentTimeMillis()
            synchronized(interpreter) {
                check(this@YoloLeafDetector.interpreter === interpreter) { "Detector closed" }
                interpreter.run(inputBuffer, outputBuffer)
            }
            val inferenceTime = System.currentTimeMillis() - startTime
            Log.d(TAG, "YOLOv11 inference completed in ${inferenceTime}ms")
            
            // Record performance metrics
            ModelPerformanceMonitor.recordDetectionTime(inferenceTime)
            
            // Remove overlapping candidates before allocating any bitmap crops.
            val candidates = parseDetectionsTransposed(outputBuffer[0], transform)
            val filteredDetections = applyNMS(candidates).map { candidate ->
                DetectionResult(
                    boundingBox = candidate.boundingBox,
                    confidence = candidate.confidence,
                    croppedBitmap = cropBoundingBox(bitmap, candidate.boundingBox)
                )
            }

            Log.d(TAG, "Detected ${filteredDetections.size} leaves after NMS")
            
            // Record confidence if we have detections
            filteredDetections.firstOrNull()?.let { detection ->
                ModelPerformanceMonitor.recordConfidence(detection.confidence)
            }
            
            filteredDetections
            
        } catch (e: Exception) {
            Log.e(TAG, "Error during leaf detection: ${e.message}", e)
            throw e
        }
    }
    
    /**
     * Crops the highest confidence leaf from the image
     */
    override suspend fun cropLeaf(bitmap: Bitmap): Bitmap? {
        val detections = detectLeaves(bitmap)
        return detections.firstOrNull()?.croppedBitmap
    }
    
    override fun getConfidenceThreshold(): Float = confidenceThreshold

    
    /**
     * Preprocesses bitmap for YOLOv11 detection using aspect-ratio-preserving
     * letterbox resizing (640x640 with neutral gray 114 padding, matching Ultralytics YOLO).
     * Prevents squashing non-square photos so leaf lesions keep true geometry.
     */
    private fun preprocessForDetection(bitmap: Bitmap, transform: LetterboxTransform): Bitmap {
        if (bitmap.width == inputSize && bitmap.height == inputSize) {
            return bitmap
        }
        val scaled = Bitmap.createScaledBitmap(bitmap, transform.scaledWidth, transform.scaledHeight, true)

        val letterboxed = Bitmap.createBitmap(inputSize, inputSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(letterboxed)
        canvas.drawColor(Color.rgb(114, 114, 114))
        canvas.drawBitmap(scaled, transform.offsetX, transform.offsetY, Paint(Paint.FILTER_BITMAP_FLAG))
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return letterboxed
    }
    
    /**
     * Converts bitmap to ByteBuffer for model input.
     * Normalizes pixel values to [0, 1] range and automatically matches
     * NCHW ([1, 3, H, W]) or NHWC ([1, H, W, 3]) tensor layout.
     */
    private fun bitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val byteBuffer = ByteBuffer.allocateDirect(
            BYTES_PER_CHANNEL * inputSize * inputSize * PIXEL_SIZE
        )
        byteBuffer.order(ByteOrder.nativeOrder())

        val intValues = IntArray(inputSize * inputSize)
        bitmap.getPixels(intValues, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)

        if (isChannelsFirst) {
            // NCHW planar layout: R plane, then G plane, then B plane
            for (value in intValues) {
                byteBuffer.putFloat(((value shr 16) and 0xFF) / 255.0f) // R
            }
            for (value in intValues) {
                byteBuffer.putFloat(((value shr 8) and 0xFF) / 255.0f)  // G
            }
            for (value in intValues) {
                byteBuffer.putFloat((value and 0xFF) / 255.0f)          // B
            }
        } else {
            // NHWC interleaved layout: RGBRGB...
            for (value in intValues) {
                byteBuffer.putFloat(((value shr 16) and 0xFF) / 255.0f) // R
                byteBuffer.putFloat(((value shr 8) and 0xFF) / 255.0f)  // G
                byteBuffer.putFloat((value and 0xFF) / 255.0f)          // B
            }
        }

        byteBuffer.rewind()
        return byteBuffer
    }

    
    private data class Candidate(val boundingBox: RectF, val confidence: Float)

    private fun parseDetectionsTransposed(
        output: Array<FloatArray>,
        transform: LetterboxTransform
    ): List<Candidate> {
        val detections = mutableListOf<Candidate>()
        for (i in output[4].indices) {
            val confidence = output[4][i]
            check(confidence in 0f..1f) { "Invalid detector score" }
            if (confidence < confidenceThreshold) continue

            // YOLOv11 outputs [cx, cy, w, h] (normalized 0..1, or 0..inputSize if pixel-scaled)
            val rawCx = output[0][i]
            val rawCy = output[1][i]
            val rawW = output[2][i]
            val rawH = output[3][i]
            val scale = if (rawW > 1.5f || rawH > 1.5f || rawCx > 1.5f || rawCy > 1.5f) {
                1f / inputSize.toFloat()
            } else {
                1f
            }
            val cx = rawCx * scale
            val cy = rawCy * scale
            val w = rawW * scale
            val h = rawH * scale
            val box = transform.toSourceBox(
                cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f
            ) ?: continue
            val (left, top, right, bottom) = box
            
            detections.add(Candidate(RectF(left, top, right, bottom), confidence))
        }
        return detections
    }

    /**
     * Applies Non-Maximum Suppression to filter overlapping detections
     * Keeps only the highest confidence detection for overlapping boxes
     */
    private fun applyNMS(detections: List<Candidate>): List<Candidate> {
        if (detections.isEmpty()) return emptyList()
        
        val selected = mutableListOf<Candidate>()
        val sorted = detections.sortedByDescending { it.confidence }
        
        for (detection in sorted) {
            var shouldSelect = true
            
            // Check if this detection overlaps significantly with any selected detection
            for (selectedDetection in selected) {
                val iou = calculateIoU(detection.boundingBox, selectedDetection.boundingBox)
                if (iou > nmsThreshold) {
                    shouldSelect = false
                    break
                }
            }
            
            if (shouldSelect) {
                selected.add(detection)
            }
        }
        
        return selected
    }
    
    /**
     * Calculates Intersection over Union (IoU) between two bounding boxes
     */
    private fun calculateIoU(box1: RectF, box2: RectF): Float {
        val intersectionLeft = max(box1.left, box2.left)
        val intersectionTop = max(box1.top, box2.top)
        val intersectionRight = min(box1.right, box2.right)
        val intersectionBottom = min(box1.bottom, box2.bottom)
        
        if (intersectionRight < intersectionLeft || intersectionBottom < intersectionTop) {
            return 0f
        }
        
        val intersectionArea = (intersectionRight - intersectionLeft) * (intersectionBottom - intersectionTop)
        val box1Area = (box1.right - box1.left) * (box1.bottom - box1.top)
        val box2Area = (box2.right - box2.left) * (box2.bottom - box2.top)
        val unionArea = box1Area + box2Area - intersectionArea
        
        return if (unionArea > 0) intersectionArea / unionArea else 0f
    }

    
    /**
     * Crops a bounding box region from the original bitmap with padding.
     * Adds 10% padding around the detected region and handles edge cases.
     * 
     * Requirements addressed:
     * - 1.1: Extract bounding box region from original image
     * - 1.2: Add padding around detected region (10% margin)
     * - Handle edge cases (detection near image boundaries)
     */
    private fun cropBoundingBox(bitmap: Bitmap, boundingBox: RectF): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        
        // Convert normalized coordinates to pixel coordinates
        val left = (boundingBox.left * width).toInt()
        val top = (boundingBox.top * height).toInt()
        val right = (boundingBox.right * width).toInt()
        val bottom = (boundingBox.bottom * height).toInt()
        
        // Calculate box dimensions
        val boxWidth = right - left
        val boxHeight = bottom - top
        
        // Add 10% padding
        val paddingX = (boxWidth * ModelConfig.CROP_PADDING_PERCENT).toInt()
        val paddingY = (boxHeight * ModelConfig.CROP_PADDING_PERCENT).toInt()
        
        // Apply padding while handling edge cases (near image boundaries)
        val paddedLeft = max(0, left - paddingX)
        val paddedTop = max(0, top - paddingY)
        val paddedRight = min(width, right + paddingX)
        val paddedBottom = min(height, bottom + paddingY)
        
        // Calculate final crop dimensions
        val cropWidth = paddedRight - paddedLeft
        val cropHeight = paddedBottom - paddedTop
        
        require(cropWidth > 0 && cropHeight > 0) { "Empty leaf crop" }
        return Bitmap.createBitmap(bitmap, paddedLeft, paddedTop, cropWidth, cropHeight)
    }

    /**
     * Releases resources when detector is no longer needed
     */
    fun close() {
        val model = interpreter ?: return
        synchronized(model) {
            if (interpreter === model) {
                interpreter = null
                model.close()
            }
        }
        Log.d(TAG, "YoloLeafDetector resources released")
    }
}
