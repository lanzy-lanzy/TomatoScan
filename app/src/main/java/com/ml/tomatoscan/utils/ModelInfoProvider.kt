package com.ml.tomatoscan.utils

import com.ml.tomatoscan.config.ModelConfig
import com.ml.tomatoscan.data.DiseaseKnowledgeBase

/**
 * Provides comprehensive information about the trained model for display in the app.
 * 
 * This helps users understand:
 * - What the model can detect
 * - How it was trained
 * - Expected accuracy and performance
 * - Best practices for use
 */
object ModelInfoProvider {
    
    /**
     * Gets a formatted model information string for display
     */
    fun getModelInfo(): String {
        return """
            🍅 TomatoScan Model Information
            
            ${getQuickSummary()}
            Detection input: ${ModelConfig.YOLO_INPUT_SIZE}px
            Classification input: ${ModelConfig.TFLITE_INPUT_SIZE}px

            Classifier labels
            ${ModelConfig.DISEASE_CLASSES.joinToString(", ")}

            Detection threshold: ${ModelConfig.DETECTION_CONFIDENCE_THRESHOLD}
            Classification threshold: ${ModelConfig.CONFIDENCE_THRESHOLD}
        """.trimIndent()
    }

    fun getTrainingDetails(): String {
        return """
            Detector: ${ModelConfig.MODEL_ARCHITECTURE}, 458 training photos on PlantDoc, 57 test photos
            Classifier: EfficientNetV2B0, fine-tuned on 8,906 training images
            Validation images: 957
            Test images: 990 (865 distinct sources unseen during training and validation)
        """.trimIndent()
    }

    /**
     * Gets usage recommendations for users
     */
    fun getUsageRecommendations(): String {
        val recommendations = AugmentationInfo.getCaptureRecommendations()
        return """
            📸 Best Practices for Accurate Results:
            
            ${recommendations.mapIndexed { index, rec -> "${index + 1}. $rec" }.joinToString("\n")}
            
            Understanding a scan
            A detection score describes how confidently the detector located a leaf.
            A classification score describes how strongly the model favors one condition.
            Compare the symptoms and inspect other leaves before deciding what to do.

            Model Limitations:
            • Recognizes only the listed classes
            • Requires clear leaf images
            • Works best with single leaf in frame
            • May struggle with severely damaged leaves
        """.trimIndent()
    }
    
    /**
     * Gets a short summary for quick reference
     */
    fun getQuickSummary(): String {
        return """
            Detector: ${ModelConfig.MODEL_VERSION}
            Classifier: ${ModelConfig.CLASSIFIER_VERSION} (${ModelConfig.DISEASE_CLASSES.size} classes)
            ${getPerformanceExpectations()}
        """.trimIndent()
    }

    fun getDiseaseClassInfo(): Map<String, String> =
        ModelConfig.DISEASE_CLASSES.associateWith { DiseaseKnowledgeBase.forDisease(it).symptoms }

    fun getPerformanceExpectations(): String {
        val detection = String.format("%.2f%%", ModelConfig.MODEL_MAP50_95 * 100)
        val classification = String.format("%.2f%%", ModelConfig.CLASSIFIER_TEST_ACCURACY * 100)
        return "Detector mAP50-95: $detection. Classifier accuracy on 865 distinct test sources: $classification. Field results may vary."
    }
}
