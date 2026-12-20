package com.ml.tomatoscan.config

import com.ml.tomatoscan.models.DiseaseClass

/**
 * Configuration for ML models (YOLOv11 and TFLite)
 * Contains model paths, input sizes, and thresholds
 */
object ModelConfig {
    /**
     * Path to YOLOv11 leaf detection model in assets
     * Model: YOLO11s leaf detector (640x640, NCHW FLOAT32)
     */
    const val YOLO_MODEL_PATH = "tomatoscan_yolo11s_leaf_float32.tflite"

    /**
     * Path to TFLite disease classification model in assets
     * Model: EfficientNetV2-B0 classifier (320x320, NHWC FLOAT32)
     */
    const val TFLITE_MODEL_PATH = "tomatoscan_efficientnetv2b0_float32.tflite"

    /**
     * Input image size for YOLOv11 detector (width and height)
     * Model expects 640x640 input
     */
    const val YOLO_INPUT_SIZE = 640

    /**
     * Input image size for TFLite classifier (width and height)
     * EfficientNetV2-B0 model expects 320x320 input
     */
    const val TFLITE_INPUT_SIZE = 320

    /**
     * Minimum confidence threshold for accepting predictions
     * Predictions below this threshold are marked as UNCERTAIN
     */
    const val CONFIDENCE_THRESHOLD = 0.40f

    /**
     * Confidence threshold for YOLOv11 leaf detection
     * A score above this cutoff is not proof of plant species.
     */
    const val DETECTION_CONFIDENCE_THRESHOLD = 0.6f

    /**
     * IoU (Intersection over Union) threshold for NMS (Non-Maximum Suppression)
     */
    const val NMS_IOU_THRESHOLD = 0.45f

    /**
     * Padding percentage to add around detected leaf bounding box
     */
    const val CROP_PADDING_PERCENT = 0.1f

    val DISEASE_CLASSES = DiseaseClass.classifierLabels.map { it.displayName }
    const val CLASSIFIER_VERSION = "efficientnetv2b0-465bfb7192f8"
    const val CLASSIFIER_TEST_ACCURACY = 0.99653179f

    // Full run 20261219-224050, evaluated on 57 held-out PlantDoc images.
    const val MODEL_VERSION = "yolo11s-leaf-c7adbfd191c2"
    const val MODEL_TRAINING_DATE = "2026-12-19"
    const val MODEL_ARCHITECTURE = "YOLO11s"
    const val MODEL_PARAMETERS = "9.4M"
    const val MODEL_GFLOPS = 21.3f
    const val MODEL_MAP50 = 0.872412f
    const val MODEL_MAP50_95 = 0.518862f

    /**
     * Validates that required model files exist in assets
     * Note: This should be called at app startup to ensure models are available
     */
    fun validateModelPaths(): List<String> {
        val missingModels = mutableListOf<String>()
        
        // Note: Actual file existence check should be done with AssetManager
        // This is a placeholder for the validation logic
        // Example: if (!assetManager.list("models")?.contains("yolov11_tomato_leaf.tflite")) { ... }
        
        return missingModels
    }
}
