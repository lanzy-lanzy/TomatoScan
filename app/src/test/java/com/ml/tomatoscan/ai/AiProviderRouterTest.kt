package com.ml.tomatoscan.ai

import android.graphics.Bitmap
import com.ml.tomatoscan.ml.ClassificationResult
import com.ml.tomatoscan.models.DiagnosticReport
import com.ml.tomatoscan.models.DiseaseClass
import com.ml.tomatoscan.security.CredentialStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val llama = FakeProvider(AiProviderType.LOCAL_LLAMA, true) {
            AiProviderResult.Success(sampleReport("Local Llama"), AiProviderType.LOCAL_LLAMA)
        }

        val router = AiProviderRouter(creds, { true }, gemini, llama)
        val result = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(result is AiProviderResult.Success)
        assertEquals(AiProviderType.GEMINI, (result as AiProviderResult.Success).provider)
        assertEquals(1, gemini.callCount)
        assertEquals(0, llama.callCount)
        assertEquals(AiProviderType.GEMINI, router.status.value.activeProvider)
    }

    @Test
    fun offlineWithLocalLlamaAvailable_usesLlamaWithoutCallingGemini() = runBlocking {
        val creds = FakeCredentialStore("AIzaSyValidTestKey123456789012345678")
        val gemini = FakeProvider(AiProviderType.GEMINI, true) {
            AiProviderResult.Success(sampleReport("Google Gemini"), AiProviderType.GEMINI)
        }
        val llama = FakeProvider(AiProviderType.LOCAL_LLAMA, true) {
            AiProviderResult.Success(sampleReport("Local Llama"), AiProviderType.LOCAL_LLAMA)
        }

        val router = AiProviderRouter(creds, { false }, gemini, llama)
        val result = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(result is AiProviderResult.Success)
        assertEquals(AiProviderType.LOCAL_LLAMA, (result as AiProviderResult.Success).provider)
        assertEquals("Gemini must not be called when offline", 0, gemini.callCount)
        assertEquals(1, llama.callCount)
        assertEquals(AiProviderType.LOCAL_LLAMA, router.status.value.activeProvider)
    }

    @Test
    fun geminiConnectivityFailure_fallsBackToLocalLlama() = runBlocking {
        val creds = FakeCredentialStore("AIzaSyValidTestKey123456789012345678")
        val gemini = FakeProvider(AiProviderType.GEMINI, true) {
            AiProviderResult.Failure(
                AiProviderError(AiErrorCategory.TIMEOUT, "Timed out", isFallbackEligible = true),
                AiProviderType.GEMINI
            )
        }
        val llama = FakeProvider(AiProviderType.LOCAL_LLAMA, true) {
            AiProviderResult.Success(sampleReport("Local Llama"), AiProviderType.LOCAL_LLAMA)
        }

        val router = AiProviderRouter(creds, { true }, gemini, llama)
        val result = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(result is AiProviderResult.Success)
        assertEquals(AiProviderType.LOCAL_LLAMA, (result as AiProviderResult.Success).provider)
        assertEquals(1, gemini.callCount)
        assertEquals(1, llama.callCount)
    }

    @Test
    fun geminiAuthenticationFailure_doesNotSilentlyFallBack_andPreventsRepeatedCallsUntilKeyUpdated() = runBlocking {
        val creds = FakeCredentialStore("AIzaSyExpiredInvalidKey12345678901234")
        val gemini = FakeProvider(AiProviderType.GEMINI, true) {
            AiProviderResult.Failure(
                AiProviderError(AiErrorCategory.AUTHENTICATION, "API key rejected", isFallbackEligible = false),
                AiProviderType.GEMINI
            )
        }
        val llama = FakeProvider(AiProviderType.LOCAL_LLAMA, true) {
            AiProviderResult.Success(sampleReport("Local Llama"), AiProviderType.LOCAL_LLAMA)
        }

        val router = AiProviderRouter(creds, { true }, gemini, llama)
        val first = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(first is AiProviderResult.Failure)
        assertEquals(AiErrorCategory.AUTHENTICATION, (first as AiProviderResult.Failure).error.category)
        assertEquals("Auth failure must not silently fall back to Llama", 0, llama.callCount)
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
        val llama = FakeProvider(AiProviderType.LOCAL_LLAMA, true) {
            AiProviderResult.Success(sampleReport("Local Llama"), AiProviderType.LOCAL_LLAMA)
        }

        val router = AiProviderRouter(creds, { online }, gemini, llama)

        // Offline -> uses Llama
        val offlineRes = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())
        assertEquals(AiProviderType.LOCAL_LLAMA, (offlineRes as AiProviderResult.Success).provider)

        // Connectivity restored -> automatically switches back to Gemini
        online = true
        router.refreshStatus()
        assertEquals(AiProviderType.GEMINI, router.status.value.activeProvider)

        val onlineRes = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())
        assertEquals(AiProviderType.GEMINI, (onlineRes as AiProviderResult.Success).provider)
    }

    @Test
    fun noGeminiAndNoLocalLlama_returnsMeaningfulError_andNeverLoops() = runBlocking {
        val creds = FakeCredentialStore(null)
        val gemini = FakeProvider(AiProviderType.GEMINI, false) {
            AiProviderResult.Failure(
                AiProviderError(AiErrorCategory.MODEL_UNAVAILABLE, "No key", true),
                AiProviderType.GEMINI
            )
        }
        val llama = FakeProvider(AiProviderType.LOCAL_LLAMA, false) {
            AiProviderResult.Failure(
                AiProviderError(AiErrorCategory.MODEL_UNAVAILABLE, "No runtime", true),
                AiProviderType.LOCAL_LLAMA
            )
        }

        val router = AiProviderRouter(creds, { false }, gemini, llama)
        val result = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(result is AiProviderResult.Failure)
        val err = (result as AiProviderResult.Failure).error
        assertTrue(err.userMessage.contains("No AI provider available"))
        assertEquals(0, gemini.callCount)
        assertEquals(0, llama.callCount)
    }

    @Test
    fun bothProvidersFail_eachAttemptedAtMostOnce_preventingInfiniteLoops() = runBlocking {
        val creds = FakeCredentialStore("AIzaSyValidTestKey123456789012345678")
        val gemini = FakeProvider(AiProviderType.GEMINI, true) {
            AiProviderResult.Failure(
                AiProviderError(AiErrorCategory.SERVER_ERROR, "503", isFallbackEligible = true),
                AiProviderType.GEMINI
            )
        }
        val llama = FakeProvider(AiProviderType.LOCAL_LLAMA, true) {
            AiProviderResult.Failure(
                AiProviderError(AiErrorCategory.INVALID_RESPONSE, "Bad response", isFallbackEligible = true),
                AiProviderType.LOCAL_LLAMA
            )
        }

        val router = AiProviderRouter(creds, { true }, gemini, llama)
        val result = router.generateDiagnosticReport(sampleBitmap(), sampleClassification())

        assertTrue(result is AiProviderResult.Failure)
        assertEquals(1, gemini.callCount)
        assertEquals(1, llama.callCount)
    }

    @Test
    fun hardwareProfile_evaluatesRamThresholds() {
        val capable = DeviceHardwareProfile(totalRamMb = 6144, availableRamMb = 2400, cpuCores = 8, isLowRamDevice = false)
        val lowRam = DeviceHardwareProfile(totalRamMb = 2048, availableRamMb = 600, cpuCores = 4, isLowRamDevice = true)

        assertTrue(capable.isSuitableForLocalLlama)
        assertFalse(lowRam.isSuitableForLocalLlama)
    }
}
