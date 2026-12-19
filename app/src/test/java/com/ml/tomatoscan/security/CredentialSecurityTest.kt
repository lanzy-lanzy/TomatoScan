package com.ml.tomatoscan.security

import android.content.Context
import com.ml.tomatoscan.config.GeminiConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class CredentialSecurityTest {

    private fun generateTestAes256Key(): SecretKey {
        val kg = KeyGenerator.getInstance("AES")
        kg.init(256)
        return kg.generateKey()
    }

    @Test
    fun aesGcm_encryptAndDecryptRoundTrip_succeeds() {
        val key = generateTestAes256Key()
        val sampleSecret = "AIzaSyTestFakeKey1234567890ABCDEFGHIJ"

        val encrypted = AesGcmCipher.encryptWithExplicitIv(sampleSecret, key)
        assertNotEquals("Ciphertext must not equal plaintext", sampleSecret, encrypted)
        assertFalse("Ciphertext must not contain plaintext", encrypted.contains(sampleSecret))

        val decrypted = AesGcmCipher.decrypt(encrypted, key)
        assertEquals(sampleSecret, decrypted)
    }

    @Test
    fun aesGcm_samePlaintextEncryptsToDifferentCiphertexts_dueToRandomIv() {
        val key = generateTestAes256Key()
        val sampleSecret = "AIzaSyTestFakeKey1234567890ABCDEFGHIJ"

        val first = AesGcmCipher.encryptWithExplicitIv(sampleSecret, key)
        val second = AesGcmCipher.encryptWithExplicitIv(sampleSecret, key)

        assertNotEquals("Each encryption must use a fresh random IV", first, second)
        assertEquals(sampleSecret, AesGcmCipher.decrypt(first, key))
        assertEquals(sampleSecret, AesGcmCipher.decrypt(second, key))
    }

    @Test
    fun aesGcm_tamperedCiphertext_failsAuthentication() {
        val key = generateTestAes256Key()
        val encrypted = AesGcmCipher.encryptWithExplicitIv("AIzaSyTestFakeKey1234567890ABCDEFGHIJ", key)
        val rawBytes = Base64.getDecoder().decode(encrypted)
        // Flip a bit in the ciphertext/tag region
        rawBytes[rawBytes.lastIndex] = (rawBytes[rawBytes.lastIndex].toInt() xor 0xFF).toByte()
        val tampered = Base64.getEncoder().encodeToString(rawBytes)

        try {
            AesGcmCipher.decrypt(tampered, key)
            fail("Expected GeneralSecurityException on tampered AES-GCM ciphertext")
        } catch (_: GeneralSecurityException) {
            // Expected AEADBadTagException
        }
    }

    @Test
    fun aesGcm_wrongKey_failsDecryption() {
        val key1 = generateTestAes256Key()
        val key2 = generateTestAes256Key()
        val encrypted = AesGcmCipher.encryptWithExplicitIv("AIzaSyTestFakeKey1234567890ABCDEFGHIJ", key1)

        try {
            AesGcmCipher.decrypt(encrypted, key2)
            fail("Expected GeneralSecurityException when decrypting with wrong key")
        } catch (_: GeneralSecurityException) {
            // Expected
        }
    }

    @Test
    fun sanitizer_redactsGoogleApiKeysAndBearerTokens() {
        val fakeKey = "AIzaSyFakeKeyForUnitTesting9876543210"
        val raw = "Request failed for https://generativelanguage.googleapis.com/v1?key=$fakeKey with Authorization: Bearer secretToken123456789"
        val sanitized = CredentialSanitizer.sanitize(raw, knownSecret = fakeKey)

        assertFalse("Sanitized string must not contain API key", sanitized.contains(fakeKey))
        assertFalse("Sanitized string must not contain bearer token", sanitized.contains("secretToken123456789"))
        assertTrue("Sanitized string should include redaction marker", sanitized.contains("[REDACTED"))
    }

    @Test
    fun sanitizer_rejectsEmptyAndPlaceholderKeys() {
        assertFalse(CredentialSanitizer.isPlausibleApiKey(null))
        assertFalse(CredentialSanitizer.isPlausibleApiKey(""))
        assertFalse(CredentialSanitizer.isPlausibleApiKey("   "))
        assertFalse(CredentialSanitizer.isPlausibleApiKey("YOUR_API_KEY_HERE"))
        assertFalse(CredentialSanitizer.isPlausibleApiKey("PLACEHOLDER"))
        assertFalse(CredentialSanitizer.isPlausibleApiKey("short_key"))
        assertFalse(CredentialSanitizer.isPlausibleApiKey("AIzaSyInvalid WithSpaces123456789"))
        assertTrue(CredentialSanitizer.isPlausibleApiKey("AIzaSyValidLookingTestKey1234567890"))
    }

    @Test
    fun secureCredentialManager_encryptsAtRestAndAutoEnablesGemini() {
        val context = RuntimeEnvironment.getApplication()
        val testKey = generateTestAes256Key()
        val testKeyProvider = object : SecureCredentialManager.KeyProvider {
            override fun getOrCreateSecretKey(alias: String): SecretKey = testKey
            override fun getSecretKey(alias: String): SecretKey = testKey
        }

        val manager = SecureCredentialManager(context, testKeyProvider)
        manager.clearGeminiApiKey()

        // Initially disabled when no key is stored
        assertFalse(manager.hasGeminiApiKey())
        assertFalse(GeminiConfig.isEnabled(manager))
        assertNull(manager.getGeminiApiKey())

        // Save valid key -> automatically enabled and encrypted at rest
        val sampleKey = "AIzaSySampleTestApiKeyForStorage12345"
        manager.saveGeminiApiKey(sampleKey)

        assertTrue(manager.hasGeminiApiKey())
        assertTrue(GeminiConfig.isEnabled(manager))
        assertEquals(sampleKey, manager.getGeminiApiKey())

        // Verify raw SharedPreferences does NOT store plaintext key
        val rawPrefs = context.getSharedPreferences(SecureCredentialManager.PREFS_NAME, Context.MODE_PRIVATE)
        val storedValue = rawPrefs.getString("enc_gemini_api_key", "") ?: ""
        assertTrue("Encrypted value should be stored", storedValue.isNotBlank())
        assertFalse("Plaintext key must never be stored in SharedPreferences", storedValue.contains(sampleKey))

        // Masked status never leaks key
        val status = manager.getMaskedKeyStatus()
        assertFalse(status.contains(sampleKey))
        assertFalse(status.contains("AIza"))

        // Saving blank key clears storage and disables Gemini automatically
        manager.saveGeminiApiKey("   ")
        assertFalse(manager.hasGeminiApiKey())
        assertFalse(GeminiConfig.isEnabled(manager))
        assertNull(manager.getGeminiApiKey())
    }
}
