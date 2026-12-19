package com.ml.tomatoscan.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Production Android implementation of [CredentialStore].
 *
 * Security design:
 * - Generates and stores an AES-256-GCM master key exclusively inside the OS-managed
 *   Android Keystore ("AndroidKeyStore"). The key material never leaves the Keystore
 *   and is never written alongside the encrypted credential file.
 * - Encrypts the Gemini API key using authenticated AES-256-GCM (96-bit random IV + 128-bit tag).
 * - Stores only the Base64-encoded IV + ciphertext + tag in private SharedPreferences
 *   (`tomatoscan_secure_credentials`, MODE_PRIVATE), which is excluded from Android
 *   cloud backups and device transfers via `backup_rules.xml` and `data_extraction_rules.xml`.
 * - Decrypts on demand only when an authenticated Gemini API request is made; never caches
 *   plaintext keys in static/companion fields or BuildConfig.
 */
class SecureCredentialManager(
    context: Context,
    private val keyProvider: KeyProvider = AndroidKeyStoreKeyProvider()
) : CredentialStore {

    interface KeyProvider {
        fun getOrCreateSecretKey(alias: String): SecretKey
        fun getSecretKey(alias: String): SecretKey?
    }

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    override fun saveGeminiApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clearGeminiApiKey()
            return
        }
        require(CredentialSanitizer.isPlausibleApiKey(trimmed)) {
            "Invalid Gemini API key format. Keys must be at least 20 non-whitespace characters."
        }

        val secretKey = keyProvider.getOrCreateSecretKey(KEY_ALIAS)
        val encrypted = AesGcmCipher.encrypt(trimmed, secretKey)
        prefs.edit()
            .putString(KEY_ENCRYPTED_GEMINI_API_KEY, encrypted)
            .apply()
    }

    override fun getGeminiApiKey(): String? {
        val encrypted = prefs.getString(KEY_ENCRYPTED_GEMINI_API_KEY, null)
        if (encrypted.isNullOrBlank()) return null

        return try {
            val secretKey = keyProvider.getSecretKey(KEY_ALIAS) ?: return null
            val decrypted = AesGcmCipher.decrypt(encrypted, secretKey).trim()
            if (CredentialSanitizer.isPlausibleApiKey(decrypted)) decrypted else null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt stored Gemini API key (${e::class.simpleName})")
            null
        }
    }

    override fun hasGeminiApiKey(): Boolean {
        val encrypted = prefs.getString(KEY_ENCRYPTED_GEMINI_API_KEY, null)
        if (encrypted.isNullOrBlank()) return false
        return getGeminiApiKey() != null
    }

    override fun clearGeminiApiKey() {
        prefs.edit()
            .remove(KEY_ENCRYPTED_GEMINI_API_KEY)
            .apply()
    }

    /**
     * Executes [block] with the decrypted API key if configured, ensuring the caller
     * accesses the credential only for the duration of the operation.
     */
    inline fun <T> withGeminiApiKey(block: (String) -> T): T? {
        val key = getGeminiApiKey() ?: return null
        return block(key)
    }

    companion object {
        private const val TAG = "SecureCredentialManager"
        const val PREFS_NAME = "tomatoscan_secure_credentials"
        private const val KEY_ALIAS = "tomatoscan_gemini_api_key_v1"
        private const val KEY_ENCRYPTED_GEMINI_API_KEY = "enc_gemini_api_key"
    }
}

/**
 * Default [SecureCredentialManager.KeyProvider] backed by the OS-managed Android Keystore.
 */
class AndroidKeyStoreKeyProvider : SecureCredentialManager.KeyProvider {

    override fun getOrCreateSecretKey(alias: String): SecretKey {
        getSecretKey(alias)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    override fun getSecretKey(alias: String): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}
