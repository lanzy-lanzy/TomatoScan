package com.ml.tomatoscan.ai

import android.graphics.Bitmap
import com.ml.tomatoscan.ml.ClassificationResult
import com.ml.tomatoscan.models.DiagnosticReport
import com.ml.tomatoscan.models.DiseaseClass
import com.ml.tomatoscan.security.CredentialStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class AiProviderRouterTest {

    private class FakeCredentialStore(private var key: String? = null) : CredentialStore {
        override fun saveGeminiApiKey(apiKey: String) {
            key = apiKey.trim().ifBlank { null }
        }
        override fun getGeminiApiKey(): String? = key
        override fun hasGeminiApiKey(): Boolean = !key.isNullOrBlank()
        override fun clearGeminiApiKey() { key = null }
    }

    private class FakeProvider(
        override val providerType: AiProviderType,
        var available: Boolean = true,
        var reportHandler: () -> AiProviderResult<DiagnosticReport>
    ) : DiagnosticAiProvider {
        var callCount = 0

        override suspend fun isAvailable(): Boolean = available

        override suspend fun generateDiagnosticReport(
            croppedLeaf: Bitmap,
            classification: ClassificationResult
        ): AiProviderResult<DiagnosticReport> {
            callCount++
            return reportHandler()
        }

        override suspend fun validateIsTomatoLeaf(bitmap: Bitmap): AiProviderResult<Pair<Boolean, String>> {
            return AiProviderResult.Success(Pair(true, "Valid"), providerType)
        }
    }

    private fun sampleBitmap(): Bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)

    private fun sampleClassification(): ClassificationResult = ClassificationResult(
        diseaseClass = DiseaseClass.EARLY_BLIGHT,
        confidence = 0.94f,
        allProbabilities = mapOf(DiseaseClass.EARLY_BLIGHT to 0.94f)
    )

    private fun sampleReport(providerLabel: String): DiagnosticReport = DiagnosticReport(
        diseaseName = "Early Blight",
        observedSymptoms = "Concentric ring lesions",
        confidenceLevel = "High confidence (94.0%)",
        managementRecommendation = "Remove affected leaves and apply copper fungicide.",
        fullReport = "Based on the image analysis, the tomato leaf is identified as **Early Blight**.",
        aiProvider = providerLabel
    )

    @Test
    fun onlineWithValidKey_usesGeminiPrimary() = runBlocking {
        val creds = FakeCredentialStore("AIzaSyValidTestKey123456789012345678")
        val gemini = FakeProvider(AiProviderType.GEMINI, true) {
            AiProviderResult.Success(sampleReport("Google Gemini"), AiProviderType.GEMINI)
        }

        val router = AiProviderRouter(creds, { true }, gemini)
        val result = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(result is AiProviderResult.Success)
        assertEquals(AiProviderType.GEMINI, (result as AiProviderResult.Success).provider)
        assertEquals(1, gemini.callCount)
        assertEquals(AiProviderType.GEMINI, router.status.value.activeProvider)
    }

    @Test
    fun offline_fallsBackToOnDeviceTfliteWithoutCallingGemini() = runBlocking {
        val creds = FakeCredentialStore("AIzaSyValidTestKey123456789012345678")
        val gemini = FakeProvider(AiProviderType.GEMINI, true) {
            AiProviderResult.Success(sampleReport("Google Gemini"), AiProviderType.GEMINI)
        }

        val router = AiProviderRouter(creds, { false }, gemini)
        val result = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(result is AiProviderResult.Failure)
        assertEquals(AiProviderType.ON_DEVICE_TFLITE, (result as AiProviderResult.Failure).provider)
        assertEquals("Gemini must not be called when offline", 0, gemini.callCount)
        assertEquals(AiProviderType.ON_DEVICE_TFLITE, router.status.value.activeProvider)
    }

    @Test
    fun geminiTransientFailure_fallsBackToOnDeviceTflite() = runBlocking {
        val creds = FakeCredentialStore("AIzaSyValidTestKey123456789012345678")
        val gemini = FakeProvider(AiProviderType.GEMINI, true) {
            AiProviderResult.Failure(
                AiProviderError(AiErrorCategory.TIMEOUT, "Timed out", isFallbackEligible = true),
                AiProviderType.GEMINI
            )
        }

        val router = AiProviderRouter(creds, { true }, gemini)
        val result = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(result is AiProviderResult.Failure)
        assertEquals(AiErrorCategory.TIMEOUT, (result as AiProviderResult.Failure).error.category)
        assertEquals(1, gemini.callCount)
        assertEquals(AiProviderType.ON_DEVICE_TFLITE, router.status.value.activeProvider)
    }

    @Test
    fun geminiAuthenticationFailure_isSurfacedExplicitly_andPreventsRepeatedCallsUntilKeyUpdated() = runBlocking {
        val creds = FakeCredentialStore("AIzaSyExpiredInvalidKey12345678901234")
        val gemini = FakeProvider(AiProviderType.GEMINI, true) {
            AiProviderResult.Failure(
                AiProviderError(AiErrorCategory.AUTHENTICATION, "API key rejected", isFallbackEligible = false),
                AiProviderType.GEMINI
            )
        }

        val router = AiProviderRouter(creds, { true }, gemini)
        val first = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(first is AiProviderResult.Failure)
        assertEquals(AiErrorCategory.AUTHENTICATION, (first as AiProviderResult.Failure).error.category)
        assertEquals(AiProviderType.NONE, router.status.value.activeProvider)
        assertNotNull(router.status.value.geminiAuthError)

        // Second call should NOT hammer Gemini again while auth error is unresolved
        val second = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())
        assertTrue(second is AiProviderResult.Failure)
        assertEquals("Should avoid repeated API calls on cached auth failure", 1, gemini.callCount)

        // Updating credentials resets auth error and restores Gemini
        gemini.reportHandler = { AiProviderResult.Success(sampleReport("Google Gemini"), AiProviderType.GEMINI) }
        creds.saveGeminiApiKey("AIzaSyFreshValidApiKey123456789012345")
        router.onCredentialsUpdated()
        assertNull(router.status.value.geminiAuthError)

        val third = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())
        assertTrue(third is AiProviderResult.Success)
        assertEquals(AiProviderType.GEMINI, (third as AiProviderResult.Success).provider)
    }

    @Test
    fun connectivityRestored_recoversBackToGemini() = runBlocking {
        var online = false
        val creds = FakeCredentialStore("AIzaSyValidTestKey123456789012345678")
        val gemini = FakeProvider(AiProviderType.GEMINI, true) {
            AiProviderResult.Success(sampleReport("Google Gemini"), AiProviderType.GEMINI)
        }

        val router = AiProviderRouter(creds, { online }, gemini)

        // Offline -> uses On-Device TFLite
        val offlineRes = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())
        assertEquals(AiProviderType.ON_DEVICE_TFLITE, (offlineRes as AiProviderResult.Failure).provider)
        assertEquals(AiProviderType.ON_DEVICE_TFLITE, router.status.value.activeProvider)

        // Connectivity restored -> automatically switches back to Gemini
        online = true
        router.refreshStatus()
        assertEquals(AiProviderType.GEMINI, router.status.value.activeProvider)

        val onlineRes = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())
        assertEquals(AiProviderType.GEMINI, (onlineRes as AiProviderResult.Success).provider)
    }

    @Test
    fun noGeminiKeyConfigured_usesOnDeviceTfliteWithoutApiCalls() = runBlocking {
        val creds = FakeCredentialStore(null)
        val gemini = FakeProvider(AiProviderType.GEMINI, false) {
            AiProviderResult.Failure(
                AiProviderError(AiErrorCategory.MODEL_UNAVAILABLE, "No key", true),
                AiProviderType.GEMINI
            )
        }

        val router = AiProviderRouter(creds, { true }, gemini)
        val result = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(result is AiProviderResult.Failure)
        assertEquals(AiProviderType.ON_DEVICE_TFLITE, (result as AiProviderResult.Failure).provider)
        assertEquals(0, gemini.callCount)
        assertEquals(AiProviderType.ON_DEVICE_TFLITE, router.status.value.activeProvider)
    }
}
