package com.ml.tomatoscan.data

/**
 * Offline guidance for the tomato leaf classifier outputs.
 */
data class DiseaseGuidance(
    val displayName: String,
    val scientificName: String,
    val category: String,
    val symptoms: String,
    val managementSummary: String,
    val recommendations: List<String>,
    val treatmentOptions: List<String>,
    val preventionMeasures: List<String>
)

object DiseaseKnowledgeBase {

    private val entries: Map<String, DiseaseGuidance> = mapOf(
        "bacterial spot" to DiseaseGuidance(
            displayName = "Bacterial Spot",
            scientificName = "Xanthomonas spp.",
            category = "Bacterial",
            symptoms = "Small, dark brown to black water-soaked spots on leaves that often develop yellow halos and merge into ragged blighted patches.",
            managementSummary = "Apply copper-based bactericide sprays early, remove heavily infected foliage, and avoid overhead watering to limit bacterial splash.",
            recommendations = listOf(
                "Isolate and prune heavily spotted lower leaves immediately.",
                "Avoid handling wet plants to prevent spreading bacteria between rows.",
                "Switch from overhead sprinklers to drip or base watering."
            ),
            treatmentOptions = listOf(
                "Apply fixed copper bactericide (e.g., copper hydroxide) every 7–10 days during wet weather.",
                "Combine copper sprays with mancozeb where labeled for improved bacterial control.",
                "Remove severely affected leaves and dispose of them away from compost piles."
            ),
            preventionMeasures = listOf(
                "Use certified disease-free seeds and resistant tomato varieties.",
                "Sanitize pruning shears and stakes with 10% bleach or 70% alcohol between plants.",
                "Rotate away from tomatoes and peppers for at least 2–3 seasons."
            )
        ),
        "early blight" to DiseaseGuidance(
            displayName = "Early Blight",
            scientificName = "Alternaria solani",
            category = "Fungal",
            symptoms = "Dark brown circular lesions with distinct concentric target-like rings, starting on older lower leaves and surrounded by yellowing tissue.",
            managementSummary = "Prune affected lower leaves, mulch the soil to block spore splash, and apply a protective fungicide such as chlorothalonil or copper.",
            recommendations = listOf(
                "Remove infected lower leaves to slow upward fungal spread.",
                "Apply organic mulch (straw or wood chips) around the plant base.",
                "Stake or cage plants to keep foliage off the soil and improve airflow."
            ),
            treatmentOptions = listOf(
                "Apply protectant fungicides containing chlorothalonil, mancozeb, or copper octanoate every 7–10 days.",
                "For organic management, use Bacillus subtilis biofungicide or neem oil at first sign of lesions.",
                "Maintain balanced potassium and nitrogen nutrition so foliage resists rapid defoliation."
            ),
            preventionMeasures = listOf(
                "Water at the soil line early in the morning so leaves dry quickly.",
                "Space plants 60–90 cm apart to promote air circulation.",
                "Clear all crop debris at season end and rotate crops for 2–3 years."
            )
        ),
        "late blight" to DiseaseGuidance(
            displayName = "Late Blight",
            scientificName = "Phytophthora infestans",
            category = "Oomycete",
            symptoms = "Large, irregular dark green-to-brown water-soaked blotches that rapidly turn papery black, often with white fuzzy mold on leaf undersides in humid conditions.",
            managementSummary = "Act immediately—Late Blight spreads rapidly in cool, wet weather. Remove infected tissue right away and apply targeted oomycete fungicides.",
            recommendations = listOf(
                "Inspect neighboring tomato and potato plants immediately for rapid spread.",
                "Bag and destroy heavily infected leaves or plants—never compost them.",
                "Monitor humidity and avoid any evening or overhead irrigation."
            ),
            treatmentOptions = listOf(
                "Apply protective fungicides (chlorothalonil, mancozeb, or copper) immediately before rain events.",
                "Use targeted oomycete fungicides (e.g., mandipropamid or cyazofamid) for severe outbreaks.",
                "Reapply after heavy rainfall according to product label intervals."
            ),
            preventionMeasures = listOf(
                "Plant late-blight-resistant tomato cultivars when available.",
                "Eliminate volunteer tomato and potato plants that harbor overwintering spores.",
                "Maximize greenhouse ventilation and maintain wide row spacing."
            )
        ),
        "septoria leaf spot" to DiseaseGuidance(
            displayName = "Septoria Leaf Spot",
            scientificName = "Septoria lycopersici",
            category = "Fungal",
            symptoms = "Numerous small (2–3 mm) circular spots with dark brown borders and light gray or tan centers containing tiny black fruiting bodies.",
            managementSummary = "Remove spotted lower leaves promptly, prevent rain splash with mulch, and protect remaining healthy foliage with regular fungicide sprays.",
            recommendations = listOf(
                "Strip infected lower leaves up to the first healthy cluster.",
                "Mulch soil thoroughly to stop spores splashing from soil onto leaves.",
                "Avoid working in the garden while foliage is wet with dew or rain."
            ),
            treatmentOptions = listOf(
                "Apply chlorothalonil, copper fungicide, or potassium bicarbonate every 7–10 days.",
                "Ensure thorough coverage of both upper and lower leaf surfaces.",
                "Continue protective sprays during warm, humid periods until spread stops."
            ),
            preventionMeasures = listOf(
                "Remove nightshade weeds (like horsenettle) that act as alternate hosts.",
                "Use drip irrigation instead of overhead watering.",
                "Rotate crops for 2–3 years and clean all stakes and cages after harvest."
            )
        ),
        "tomato mosaic virus" to DiseaseGuidance(
            displayName = "Tomato Mosaic Virus",
            scientificName = "Tomato mosaic virus (ToMV)",
            category = "Viral",
            symptoms = "Mottled light- and dark-green mosaic patterns on leaves, accompanied by leaf curling, narrowing (fern-leaf distortion), and stunted plant growth.",
            managementSummary = "There is no chemical cure for viral infections—remove severely affected plants early and strictly sanitize hands and tools to prevent mechanical spread.",
            recommendations = listOf(
                "Remove and bag infected plants early to protect healthy neighboring crops.",
                "Wash hands thoroughly with soap and water before handling healthy plants.",
                "Disinfect pruning tools, stakes, and trays before reusing them."
            ),
            treatmentOptions = listOf(
                "No fungicide or bactericide can cure ToMV; focus on containment and roguing infected plants.",
                "Control sap-sucking insects and avoid tobacco use near plants before handling foliage.",
                "Support mildly affected plants with balanced nutrition if keeping them isolated."
            ),
            preventionMeasures = listOf(
                "Choose ToMV-resistant tomato varieties (labeled TMV / ToMV resistant).",
                "Purchase certified virus-free seeds and healthy transplants.",
                "Disinfect tools in 10% skim milk solution or trisodium phosphate (TSP) between cuts."
            )
        ),
        "leaf mold" to DiseaseGuidance(
            displayName = "Leaf Mold",
            scientificName = "Passalora fulva",
            category = "Fungal",
            symptoms = "Older leaves can show pale yellow patches above and olive-brown, velvety growth underneath.",
            managementSummary = "Check the undersides of older leaves and improve air circulation around the plants.",
            recommendations = listOf("Check for high humidity and condensation in covered growing areas."),
            treatmentOptions = listOf("Ventilate the growing area and remove affected foliage."),
            preventionMeasures = listOf("Space plants for airflow and water at the base.")
        ),
        "two-spotted spider mites" to DiseaseGuidance(
            displayName = "Two-Spotted Spider Mites",
            scientificName = "Tetranychus urticae",
            category = "Pest",
            symptoms = "Tiny pale speckles can spread across the leaf. Fine webbing may be visible underneath.",
            managementSummary = "Use a hand lens to confirm live mites on the underside of the leaf before treating.",
            recommendations = listOf("Tap the leaf over white paper and look for moving specks."),
            treatmentOptions = listOf("Direct a spray of water at leaf undersides to dislodge mites."),
            preventionMeasures = listOf("Keep plants adequately watered and protect natural mite predators.")
        ),
        "target spot" to DiseaseGuidance(
            displayName = "Target Spot",
            scientificName = "Corynespora cassiicola",
            category = "Fungal",
            symptoms = "Brown spots may enlarge and form rings that resemble early blight.",
            managementSummary = "Inspect other leaves and fruit for spots and confirm the cause before treating.",
            recommendations = listOf("Check nearby seedlings for similar spots."),
            treatmentOptions = listOf("Remove affected lower leaves after harvesting the fruit above them."),
            preventionMeasures = listOf("Clear crop debris after harvest and rotate crops.")
        ),
        "tomato yellow leaf curl virus" to DiseaseGuidance(
            displayName = "Tomato Yellow Leaf Curl Virus",
            scientificName = "TYLCV",
            category = "Viral",
            symptoms = "Small leaves curl upward and turn yellow along the edges or between veins. Growth may be stunted.",
            managementSummary = "Check for whiteflies and keep suspected plants away from healthy transplants.",
            recommendations = listOf("Check nearby plants for curled new growth and whiteflies."),
            treatmentOptions = listOf("If only a few plants are confirmed infected, remove them to limit spread."),
            preventionMeasures = listOf("Use healthy transplants and resistant varieties where available.")
        ),
        "healthy" to DiseaseGuidance(
            displayName = "Healthy",
            scientificName = "Solanum lycopersicum",
            category = "Healthy",
            symptoms = "Vibrant, uniform green leaf coloration with intact margins and no visible necrotic spots, blights, mosaic mottling, or fungal growth.",
            managementSummary = "Your tomato leaf looks healthy! Continue consistent watering, balanced fertilization, and weekly scouting to keep crops disease-free.",
            recommendations = listOf(
                "Continue weekly visual checks on both upper and lower leaf surfaces.",
                "Maintain steady soil moisture to prevent stress and blossom-end rot.",
                "Prune excess lower suckers to keep airflow open through the canopy."
            ),
            treatmentOptions = listOf(
                "No chemical treatment is required at this time.",
                "Maintain regular balanced fertilization suited to the plant's fruiting stage."
            ),
            preventionMeasures = listOf(
                "Water at the base of plants in the morning rather than over the foliage.",
                "Apply clean organic mulch to regulate soil moisture and reduce soil splash.",
                "Keep garden tools sanitized and remove weeds around tomato beds."
            )
        )
    )

    fun forDisease(diseaseName: String): DiseaseGuidance {
        val key = diseaseName.trim().lowercase()
        return entries[key] ?: entries.entries.firstOrNull { key.contains(it.key) }?.value
            ?: DiseaseGuidance(
                displayName = diseaseName.ifBlank { "Uncertain" },
                scientificName = "Solanum lycopersicum",
                category = "Diagnostic",
                symptoms = "Visual patterns detected by on-device TFLite model require closer inspection.",
                managementSummary = "Retake a clear, well-lit close-up of a single leaf or consult a local agricultural specialist.",
                recommendations = listOf(
                    "Capture another photo in bright natural daylight.",
                    "Center a single leaf clearly against a simple background."
                ),
                treatmentOptions = listOf(
                    "Verify symptoms visually before applying any chemical treatment.",
                    "Consult a local agricultural extension officer if symptoms spread."
                ),
                preventionMeasures = listOf(
                    "Maintain good plant spacing and morning base watering.",
                    "Inspect leaves weekly for early signs of spots or curling."
                )
            )
    }
}
