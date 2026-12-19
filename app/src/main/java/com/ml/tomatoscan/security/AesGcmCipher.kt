package com.ml.tomatoscan.security

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Authenticated encryption helper using AES-256-GCM (AEAD).
 *
 * Each encryption operation generates a fresh 96-bit (12-byte) IV and appends
 * a 128-bit authentication tag. Any modification to the IV, ciphertext, or tag
 * causes decryption to fail with an AEADBadTagException.
 */
object AesGcmCipher {

    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val AUTH_TAG_BITS = 128

    private val secureRandom = SecureRandom()

    /**
     * Encrypts [plaintext] using [secretKey] and returns Base64(IV || ciphertext || authTag).
     */
    fun encrypt(plaintext: String, secretKey: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // Android Keystore requires random IV generation by the Cipher itself when
        // randomizedEncryptionRequired is enabled (default = true).
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        require(iv != null && iv.size == IV_LENGTH_BYTES) {
            "Unexpected GCM IV length: ${iv?.size ?: 0}"
        }
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)

        return encodeBase64(combined)
    }

    /**
     * Encrypts [plaintext] using an explicit random IV (useful when using non-Keystore keys in JVM tests).
     */
    internal fun encryptWithExplicitIv(plaintext: String, secretKey: SecretKey): String {
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(AUTH_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)

        return encodeBase64(combined)
    }

    /**
     * Decrypts a Base64-encoded payload produced by [encrypt] or [encryptWithExplicitIv].
     * Throws a GeneralSecurityException (e.g., AEADBadTagException) if tampered or wrong key.
     */
    fun decrypt(encodedPayload: String, secretKey: SecretKey): String {
        val combined = decodeBase64(encodedPayload)
        require(combined.size > IV_LENGTH_BYTES) {
            "Encrypted payload is too short"
        }

        val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
        val ciphertext = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(AUTH_TAG_BITS, iv))
        val plaintextBytes = cipher.doFinal(ciphertext)
        return String(plaintextBytes, Charsets.UTF_8)
    }

    private fun encodeBase64(bytes: ByteArray): String {
        return try {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        } catch (_: Throwable) {
            Base64.getEncoder().encodeToString(bytes)
        }
    }

    private fun decodeBase64(encoded: String): ByteArray {
        return try {
            android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP)
        } catch (_: Throwable) {
            Base64.getDecoder().decode(encoded)
        }
    }
}
