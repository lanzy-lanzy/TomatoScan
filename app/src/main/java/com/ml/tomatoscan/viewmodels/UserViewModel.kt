package com.ml.tomatoscan.viewmodels

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ml.tomatoscan.ai.LlamaConfig
import com.ml.tomatoscan.security.CredentialStore
import com.ml.tomatoscan.security.SecureCredentialManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class UserViewModel(
    application: Application,
    private val credentialStore: CredentialStore = SecureCredentialManager(application),
    private val llamaConfig: LlamaConfig = LlamaConfig(application)
) : ViewModel() {

    private val sharedPreferences = application.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)

    // Keys
    private val KEY_USER_NAME = "user_name"
    private val KEY_USER_PICTURE = "user_profile_picture_uri"
    private val KEY_THEME_MODE = "theme_mode" // system | light | dark
    private val KEY_APP_LANGUAGE = "app_language" // system | en | tl | ceb

    // User name
    private val _userName = MutableStateFlow("Gerlan")
    val userName: StateFlow<String> = _userName

    // Profile picture
    private val _userProfilePictureUri = MutableStateFlow<String?>(null)
    val userProfilePictureUri: StateFlow<String?> = _userProfilePictureUri

    // Theme mode
    private val _themeMode = MutableStateFlow("system")
    val themeMode: StateFlow<String> = _themeMode

    // App language
    private val _appLanguage = MutableStateFlow("system")
    val appLanguage: StateFlow<String> = _appLanguage

    // Gemini configuration (derived automatically from secure API key presence — no manual toggle)
    private val _isGeminiConfigured = MutableStateFlow(false)
    val isGeminiConfigured: StateFlow<Boolean> = _isGeminiConfigured

    private val _geminiKeyStatus = MutableStateFlow(credentialStore.getMaskedKeyStatus())
    val geminiKeyStatus: StateFlow<String> = _geminiKeyStatus

    // Local Llama configuration
    private val _llamaEndpointUrl = MutableStateFlow(llamaConfig.getEndpointUrl())
    val llamaEndpointUrl: StateFlow<String> = _llamaEndpointUrl

    private val _llamaModelName = MutableStateFlow(llamaConfig.getPreferredModel())
    val llamaModelName: StateFlow<String> = _llamaModelName

    init {
        loadUserName()
        loadUserProfilePictureUri()
        loadThemeMode()
        loadAppLanguage()
        refreshCredentialState()
    }

    private fun loadUserName() {
        _userName.value = sharedPreferences.getString(KEY_USER_NAME, "Gerlan") ?: "Gerlan"
    }

    private fun loadUserProfilePictureUri() {
        _userProfilePictureUri.value = sharedPreferences.getString(KEY_USER_PICTURE, null)
    }

    private fun loadThemeMode() {
        _themeMode.value = sharedPreferences.getString(KEY_THEME_MODE, "system") ?: "system"
    }

    private fun loadAppLanguage() {
        _appLanguage.value = sharedPreferences.getString(KEY_APP_LANGUAGE, "system") ?: "system"
    }

    fun refreshCredentialState() {
        val configured = credentialStore.hasGeminiApiKey()
        _isGeminiConfigured.value = configured
        _geminiKeyStatus.value = credentialStore.getMaskedKeyStatus()
    }

    /**
     * Encrypts and stores the Gemini API key in Android Keystore-backed storage.
     * Passing a blank key clears the stored credential and automatically disables Gemini.
     */
    fun saveGeminiApiKey(rawKey: String): Result<Unit> {
        return try {
            credentialStore.saveGeminiApiKey(rawKey)
            refreshCredentialState()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Removes the stored Gemini API key and automatically disables Gemini integration.
     */
    fun clearGeminiApiKey() {
        credentialStore.clearGeminiApiKey()
        refreshCredentialState()
    }

    fun updateLlamaConfig(endpointUrl: String, modelName: String) {
        llamaConfig.setEndpointUrl(endpointUrl)
        llamaConfig.setPreferredModel(modelName)
        _llamaEndpointUrl.value = llamaConfig.getEndpointUrl()
        _llamaModelName.value = llamaConfig.getPreferredModel()
    }

    fun updateUserProfilePictureUri(uri: Uri?) {
        viewModelScope.launch {
            val uriString = uri?.toString()
            _userProfilePictureUri.value = uriString
            with(sharedPreferences.edit()) {
                putString(KEY_USER_PICTURE, uriString)
                apply()
            }
        }
    }

    fun updateUserName(newName: String) {
        viewModelScope.launch {
            _userName.value = newName
            with(sharedPreferences.edit()) {
                putString(KEY_USER_NAME, newName)
                apply()
            }
        }
    }

    fun updateThemeMode(mode: String) {
        val normalized = when (mode.lowercase()) {
            "light", "dark" -> mode.lowercase()
            else -> "system"
        }
        viewModelScope.launch {
            _themeMode.value = normalized
            with(sharedPreferences.edit()) {
                putString(KEY_THEME_MODE, normalized)
                apply()
            }
        }
    }

    fun updateAppLanguage(lang: String) {
        val normalized = when (lang.lowercase()) {
            "en", "tl", "ceb" -> lang.lowercase()
            else -> "system"
        }
        viewModelScope.launch {
            _appLanguage.value = normalized
            with(sharedPreferences.edit()) {
                putString(KEY_APP_LANGUAGE, normalized)
                apply()
            }
        }
    }

    fun clearAllPreferences() {
        viewModelScope.launch {
            with(sharedPreferences.edit()) {
                clear()
                apply()
            }
            credentialStore.clearGeminiApiKey()
            llamaConfig.resetDefaults()
            // Reset to defaults
            _userName.value = "Gerlan"
            _userProfilePictureUri.value = null
            _themeMode.value = "system"
            _appLanguage.value = "system"
            _llamaEndpointUrl.value = llamaConfig.getEndpointUrl()
            _llamaModelName.value = llamaConfig.getPreferredModel()
            refreshCredentialState()
        }
    }
}

class UserViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(UserViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return UserViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
