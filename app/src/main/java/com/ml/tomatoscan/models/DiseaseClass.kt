package com.ml.tomatoscan.models

/** Display names are independent of the single-class leaf detector. */
enum class DiseaseClass(val displayName: String) {
    BACTERIAL_SPOT("Bacterial Spot"),
    EARLY_BLIGHT("Early Blight"),
    HEALTHY("Healthy"),
    LATE_BLIGHT("Late Blight"),
    LEAF_MOLD("Leaf Mold"),
    SEPTORIA_LEAF_SPOT("Septoria Leaf Spot"),
    SPIDER_MITES_TWO_SPOTTED_SPIDER_MITE("Two-Spotted Spider Mites"),
    TARGET_SPOT("Target Spot"),
    TOMATO_MOSAIC_VIRUS("Tomato Mosaic Virus"),
    TOMATO_YELLOW_LEAF_CURL_VIRUS("Tomato Yellow Leaf Curl Virus"),
    UNCERTAIN("Uncertain");

    companion object {
        /** EfficientNetV2B0 output order from labels.txt. UNCERTAIN is an app state. */
        val classifierLabels = entries.filterNot { it == UNCERTAIN }

        fun fromModelIndex(index: Int): DiseaseClass =
            classifierLabels.getOrNull(index) ?: UNCERTAIN

        /**
         * Get DiseaseClass from display name string
         * @param displayName The display name to match
         * @return Matching DiseaseClass or UNCERTAIN if not found
         */
        fun fromDisplayName(displayName: String): DiseaseClass {
            return values().find { 
                it.displayName.equals(displayName, ignoreCase = true) 
            } ?: UNCERTAIN
        }
        
        /**
         * Get DiseaseClass from enum name string
         * @param name The enum name to match
         * @return Matching DiseaseClass or UNCERTAIN if not found
         */
        fun fromString(name: String): DiseaseClass {
            return try {
                valueOf(name.uppercase())
            } catch (e: IllegalArgumentException) {
                UNCERTAIN
            }
        }
    }
}
