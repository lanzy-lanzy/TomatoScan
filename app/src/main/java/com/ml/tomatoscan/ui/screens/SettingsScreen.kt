package com.ml.tomatoscan.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import android.app.Application
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.ml.tomatoscan.ai.AiProviderStatus
import com.ml.tomatoscan.ai.AiProviderType
import com.ml.tomatoscan.viewmodels.TomatoScanViewModel
import com.ml.tomatoscan.viewmodels.UserViewModel
import com.ml.tomatoscan.viewmodels.UserViewModelFactory
import com.ml.tomatoscan.data.HistoryRepository
import kotlinx.coroutines.launch
import android.util.Log
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    userViewModel: UserViewModel,
    scanViewModel: TomatoScanViewModel? = null
) {
    var showAboutDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showGeminiKeyDialog by remember { mutableStateOf(false) }
    var showLlamaConfigDialog by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf("") }
    val userName by userViewModel.userName.collectAsState()
    val themeMode by userViewModel.themeMode.collectAsState()
    val appLanguage by userViewModel.appLanguage.collectAsState()
    val isGeminiConfigured by userViewModel.isGeminiConfigured.collectAsState()
    val geminiKeyStatus by userViewModel.geminiKeyStatus.collectAsState()
    val llamaEndpointUrl by userViewModel.llamaEndpointUrl.collectAsState()
    val llamaModelName by userViewModel.llamaModelName.collectAsState()
    val aiProviderStatus by (scanViewModel?.aiProviderStatus?.collectAsState()
        ?: remember { mutableStateOf(AiProviderStatus()) })
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        userViewModel.refreshCredentialState()
        scanViewModel?.refreshAiProviderStatus()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Modern Edge-to-Edge Header
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Text(
                    text = stringResource(id = com.ml.tomatoscan.R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = "Preferences, AI validation & data tools",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
                // Account Section
                SettingsSection(
                    title = stringResource(id = com.ml.tomatoscan.R.string.settings_section_account),
                    items = listOf(
                        SettingsItem(
                            icon = Icons.Default.Person,
                            title = stringResource(id = com.ml.tomatoscan.R.string.settings_change_name),
                            subtitle = stringResource(id = com.ml.tomatoscan.R.string.settings_current_name, userName),
                            onClick = { showNameDialog = true }
                        )
                    )
                )

                // App Section
                SettingsSection(
                    title = stringResource(id = com.ml.tomatoscan.R.string.settings_section_application),
                    items = listOf(
                        SettingsItem(
                            icon = Icons.Default.Palette,
                            title = stringResource(id = com.ml.tomatoscan.R.string.settings_theme),
                            subtitle = when (themeMode) {
                                                            "light" -> stringResource(id = com.ml.tomatoscan.R.string.theme_light)
                                                            "dark" -> stringResource(id = com.ml.tomatoscan.R.string.theme_dark)
                                                            else -> stringResource(id = com.ml.tomatoscan.R.string.system_default)
                                                        },
                            onClick = { showThemeDialog = true }
                        ),
                        SettingsItem(
                            icon = Icons.Default.Language,
                            title = stringResource(id = com.ml.tomatoscan.R.string.settings_language),
                            subtitle = when (appLanguage) {
                                                            "en" -> stringResource(id = com.ml.tomatoscan.R.string.language_en)
                                                            "tl" -> stringResource(id = com.ml.tomatoscan.R.string.language_fil)
                                                            "ceb" -> stringResource(id = com.ml.tomatoscan.R.string.language_ceb)
                                                            else -> stringResource(id = com.ml.tomatoscan.R.string.system_default)
                                                        },
                            onClick = { showLanguageDialog = true }
                        )
                    )
                )

                // AI Providers & Security Section (auto-enabled based on API key; no redundant toggle)
                SettingsSection(
                    title = "AI Providers & Security",
                    items = listOf(
                        SettingsItem(
                            icon = when {
                                aiProviderStatus.geminiAuthError != null -> Icons.Default.Warning
                                aiProviderStatus.activeProvider == AiProviderType.GEMINI -> Icons.Default.CloudDone
                                aiProviderStatus.activeProvider == AiProviderType.LOCAL_LLAMA -> Icons.Default.Memory
                                else -> Icons.Default.CloudOff
                            },
                            title = "Active Provider: ${aiProviderStatus.activeProvider.displayName}",
                            subtitle = "${aiProviderStatus.statusMessage} (Tap to refresh)",
                            textColor = if (aiProviderStatus.geminiAuthError != null) MaterialTheme.colorScheme.error else null,
                            hasNavigation = false,
                            onClick = { scanViewModel?.refreshAiProviderStatus() }
                        ),
                        SettingsItem(
                            icon = Icons.Default.VpnKey,
                            title = "Gemini API Key",
                            subtitle = if (isGeminiConfigured) {
                                "$geminiKeyStatus • Auto-enabled when online"
                            } else {
                                geminiKeyStatus
                            },
                            onClick = { showGeminiKeyDialog = true }
                        ),
                        SettingsItem(
                            icon = Icons.Default.Memory,
                            title = "Local Llama (Offline Fallback)",
                            subtitle = buildString {
                                append(aiProviderStatus.llamaStatusDetail)
                                if (aiProviderStatus.hardwareSummary.isNotBlank()) {
                                    append("\n")
                                    append(aiProviderStatus.hardwareSummary)
                                }
                            },
                            onClick = { showLlamaConfigDialog = true }
                        )
                    )
                )

                // Data Section
                SettingsSection(
                    title = stringResource(id = com.ml.tomatoscan.R.string.settings_section_data_privacy),
                    items = listOf(
                        SettingsItem(
                            icon = Icons.Default.FileDownload,
                            title = "Export Database",
                            subtitle = "Export scan history to Downloads folder",
                            onClick = {
                                coroutineScope.launch {
                                    exportDatabase(context) { message ->
                                        exportMessage = message
                                        showExportDialog = true
                                    }
                                }
                            }
                        ),
                        SettingsItem(
                            icon = Icons.Default.Security,
                            title = stringResource(id = com.ml.tomatoscan.R.string.settings_privacy_policy),
                            subtitle = stringResource(id = com.ml.tomatoscan.R.string.settings_privacy_policy_sub),
                            onClick = { showPrivacyDialog = true }
                        ),
                        SettingsItem(
                            icon = Icons.Default.DeleteSweep,
                            title = stringResource(id = com.ml.tomatoscan.R.string.settings_clear_data),
                            subtitle = stringResource(id = com.ml.tomatoscan.R.string.settings_clear_data_sub),
                            onClick = {
                                coroutineScope.launch {
                                    // Clear Room history and preferences
                                    HistoryRepository(context).clearHistory()
                                    userViewModel.clearAllPreferences()
                                    // Recreate activity to apply defaults immediately
                                    (context as? Activity)?.recreate()
                                }
                            },
                            textColor = MaterialTheme.colorScheme.error,
                            hasNavigation = false
                        )
                    )
                )

                // About Section
                SettingsSection(
                    title = stringResource(id = com.ml.tomatoscan.R.string.settings_section_about),
                    items = listOf(
                        SettingsItem(
                            icon = Icons.Default.Info,
                            title = stringResource(id = com.ml.tomatoscan.R.string.settings_about_title),
                            subtitle = stringResource(id = com.ml.tomatoscan.R.string.common_version, "1.0.0"),
                            onClick = { showAboutDialog = true }
                        )
                    )
                )

                // Clearance for floating Liquid Glass bottom bar
                Spacer(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(112.dp)
                )
            }
        }

    if (showAboutDialog) {
        AboutDialog(onDismiss = { showAboutDialog = false })
    }

    if (showThemeDialog) {
        ThemeDialog(
            currentSelection = themeMode,
            onSelect = { selection ->
                userViewModel.updateThemeMode(selection)
                // Recreate to apply immediately
                (context as? Activity)?.recreate()
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showNameDialog) {
        NameChangeDialog(
            currentName = userName,
            onDismiss = { showNameDialog = false },
            onConfirm = { newName ->
                userViewModel.updateUserName(newName)
                showNameDialog = false
            }
        )
    }

    if (showLanguageDialog) {
        LanguageDialog(
            currentSelection = appLanguage,
            onSelect = { selection ->
                userViewModel.updateAppLanguage(selection)
                // Recreate to apply immediately
                (context as? Activity)?.recreate()
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }

    if (showExportDialog) {
        ExportResultDialog(
            message = exportMessage,
            onDismiss = { showExportDialog = false }
        )
    }

    if (showGeminiKeyDialog) {
        GeminiApiKeyDialog(
            isConfigured = isGeminiConfigured,
            authError = aiProviderStatus.geminiAuthError,
            onSave = { rawKey ->
                val result = userViewModel.saveGeminiApiKey(rawKey)
                if (result.isSuccess) {
                    scanViewModel?.onAiCredentialsUpdated()
                    showGeminiKeyDialog = false
                }
                result.exceptionOrNull()?.message
            },
            onClear = {
                userViewModel.clearGeminiApiKey()
                scanViewModel?.onAiCredentialsUpdated()
                showGeminiKeyDialog = false
            },
            onDismiss = { showGeminiKeyDialog = false }
        )
    }

    if (showLlamaConfigDialog) {
        LocalLlamaConfigDialog(
            currentEndpoint = llamaEndpointUrl,
            currentModel = llamaModelName,
            hardwareSummary = aiProviderStatus.hardwareSummary,
            onSave = { endpoint, model ->
                userViewModel.updateLlamaConfig(endpoint, model)
                scanViewModel?.refreshAiProviderStatus()
                showLlamaConfigDialog = false
            },
            onDismiss = { showLlamaConfigDialog = false }
        )
    }
}

@Composable
fun SettingsSection(title: String, items: List<Any>) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 2.dp
        ) {
            Column {
                items.forEachIndexed { index, item ->
                    when (item) {
                        is SettingsItem -> SettingsItemRow(item = item)
                        is SettingsItemWithToggle -> SettingsItemRowWithToggle(item = item)
                    }
                    if (index < items.size - 1) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsItemRow(item: SettingsItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { item.onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(item.textColor?.copy(alpha = 0.1f) ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.title,
                tint = item.textColor ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = item.textColor ?: MaterialTheme.colorScheme.onSurface
            )
            if (item.subtitle.isNotEmpty()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (item.hasNavigation) {
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Info, contentDescription = stringResource(id = com.ml.tomatoscan.R.string.settings_section_about)) },
        title = { Text(stringResource(id = com.ml.tomatoscan.R.string.settings_about_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(id = com.ml.tomatoscan.R.string.common_version, "1.0.0"), style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(id = com.ml.tomatoscan.R.string.settings_about_app_desc),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    stringResource(id = com.ml.tomatoscan.R.string.settings_about_powered_by),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ThemeDialog(currentSelection: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Palette, contentDescription = "Theme") },
        title = { Text(stringResource(id = com.ml.tomatoscan.R.string.dialog_theme_title), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                ThemeOption(stringResource(id = com.ml.tomatoscan.R.string.theme_system), currentSelection == "system") { onSelect("system"); onDismiss() }
                ThemeOption(stringResource(id = com.ml.tomatoscan.R.string.theme_light), currentSelection == "light") { onSelect("light"); onDismiss() }
                ThemeOption(stringResource(id = com.ml.tomatoscan.R.string.theme_dark), currentSelection == "dark") { onSelect("dark"); onDismiss() }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ThemeOption(title: String, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = isSelected, onClick = onClick)
        Spacer(modifier = Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun LanguageDialog(currentSelection: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Language, contentDescription = "Language") },
        title = { Text(stringResource(id = com.ml.tomatoscan.R.string.dialog_language_title), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                ThemeOption(stringResource(id = com.ml.tomatoscan.R.string.language_system), currentSelection == "system") { onSelect("system"); onDismiss() }
                ThemeOption(stringResource(id = com.ml.tomatoscan.R.string.language_en), currentSelection == "en") { onSelect("en"); onDismiss() }
                ThemeOption(stringResource(id = com.ml.tomatoscan.R.string.language_fil), currentSelection == "tl") { onSelect("tl"); onDismiss() }
                ThemeOption(stringResource(id = com.ml.tomatoscan.R.string.language_ceb), currentSelection == "ceb") { onSelect("ceb"); onDismiss() }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun NameChangeDialog(currentName: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var newName by remember { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Person, contentDescription = "Change Name") },
        title = { Text("Change Your Name", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(newName) },
                enabled = newName.isNotBlank() && newName != currentName
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Security, contentDescription = "Privacy Policy") },
        title = { Text("Privacy Policy", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "TomatoScan Privacy Policy",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                
                Text(
                    "Last Updated: November 2025",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                Text(
                    "1. Data Collection",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "TomatoScan collects and stores scan history locally on your device. Images are analyzed using machine learning technology for disease detection. We do not store your images on external servers.",
                    style = MaterialTheme.typography.bodyMedium
                )
                
                Text(
                    "2. Image Processing",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Images you capture are processed locally on your device for tomato disease analysis. Your images remain private and are not shared with third parties.",
                    style = MaterialTheme.typography.bodyMedium
                )
                
                Text(
                    "3. Local Storage",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "All scan results and user preferences are stored locally on your device. You can clear this data at any time from the Settings menu.",
                    style = MaterialTheme.typography.bodyMedium
                )
                
                Text(
                    "4. Data Usage",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "The app uses your scan data solely to provide disease detection and analysis services. No personal information is collected or transmitted.",
                    style = MaterialTheme.typography.bodyMedium
                )
                
                Text(
                    "5. Data Security",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "We implement appropriate security measures to protect your data. However, no method of transmission over the internet is 100% secure.",
                    style = MaterialTheme.typography.bodyMedium
                )
                
                Text(
                    "6. Your Rights",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "You have the right to access, modify, or delete your data at any time through the app settings. You can clear all data using the 'Clear All Data' option.",
                    style = MaterialTheme.typography.bodyMedium
                )
                
                Text(
                    "7. Contact",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "For privacy concerns or questions, please contact us through the app's support channels.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { 
                Text("Close") 
            }
        }
    )
}

data class SettingsItem(
    val icon: ImageVector,
    val title: String,
    val subtitle: String = "",
    val onClick: () -> Unit,
    val textColor: Color? = null,
    val hasNavigation: Boolean = true
)

data class SettingsItemWithToggle(
    val icon: ImageVector,
    val title: String,
    val subtitle: String = "",
    val isChecked: Boolean,
    val onToggle: (Boolean) -> Unit
)

@Composable
fun SettingsItemRowWithToggle(item: SettingsItemWithToggle) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (item.subtitle.isNotEmpty()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Switch(
            checked = item.isChecked,
            onCheckedChange = item.onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.primary,
                checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            )
        )
    }
}

@Composable
fun ExportResultDialog(message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { 
            Icon(
                Icons.Default.FileDownload, 
                contentDescription = "Export Database",
                tint = if (message.contains("successfully", ignoreCase = true)) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        },
        title = { Text("Database Export", fontWeight = FontWeight.Bold) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun GeminiApiKeyDialog(
    isConfigured: Boolean,
    authError: String?,
    onSave: (String) -> String?,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var apiKeyInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.VpnKey, contentDescription = "Gemini API Key") },
        title = { Text("Gemini API Key", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isConfigured) {
                        "A Gemini API key is encrypted in Android Keystore. Gemini is automatically enabled when online. Enter a new key to replace it, or remove it to disable Gemini."
                    } else {
                        "Enter your Google Gemini API key to automatically enable cloud AI validation and diagnostic reports. Your key is encrypted with AES-256-GCM in Android Keystore and never logged."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!authError.isNullOrBlank()) {
                    Text(
                        text = authError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = {
                        apiKeyInput = it
                        validationError = null
                    },
                    label = { Text(if (isConfigured) "New Gemini API Key" else "Gemini API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    isError = validationError != null,
                    supportingText = validationError?.let { err -> { Text(err) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isConfigured) {
                    TextButton(
                        onClick = onClear,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Remove Key")
                    }
                }
                Button(
                    onClick = {
                        validationError = onSave(apiKeyInput)
                    },
                    enabled = apiKeyInput.isNotBlank()
                ) {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun LocalLlamaConfigDialog(
    currentEndpoint: String,
    currentModel: String,
    hardwareSummary: String,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var endpoint by remember { mutableStateOf(currentEndpoint) }
    var modelName by remember { mutableStateOf(currentModel) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Memory, contentDescription = "Local Llama Configuration") },
        title = { Text("Local Llama (Offline Fallback)", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "When offline or when Gemini is temporarily unreachable, TomatoScan automatically switches to a local Llama runtime (Ollama or llama.cpp server on 127.0.0.1). Large models are never downloaded automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hardwareSummary.isNotBlank()) {
                    Text(
                        text = "Device Hardware: $hardwareSummary",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = { Text("Local Runtime URL (127.0.0.1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("Preferred Local Model") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(endpoint, modelName) },
                enabled = endpoint.isNotBlank() && modelName.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private suspend fun exportDatabase(context: android.content.Context, onComplete: (String) -> Unit) {
    withContext(Dispatchers.IO) {
        try {
            // Get database file from internal storage using correct database name
            val dbFile = File(context.getDatabasePath("tomato_scan_database").absolutePath)
            
            Log.d("DatabaseExport", "Looking for database at: ${dbFile.absolutePath}")
            Log.d("DatabaseExport", "Database exists: ${dbFile.exists()}")
            
            if (!dbFile.exists()) {
                // Try to list available databases
                val databasesDir = File(context.applicationInfo.dataDir, "databases")
                val availableDbs = databasesDir.listFiles()?.map { it.name }?.joinToString(", ") ?: "none"
                Log.d("DatabaseExport", "Available databases: $availableDbs")
                onComplete("Database file not found at ${dbFile.absolutePath}\n\nAvailable: $availableDbs")
                return@withContext
            }

            // Create timestamp for unique filename
            val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
            val exportFileName = "TomatoScan_DB_$timestamp.db"
            
            // Get Downloads directory
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs()
            }

            val exportFile = File(downloadsDir, exportFileName)
            
            // Copy database file to Downloads
            dbFile.inputStream().use { input ->
                exportFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            if (exportFile.exists()) {
                val message = "Database exported successfully!\n\n" +
                        "File: $exportFileName\n" +
                        "Location: ${downloadsDir.absolutePath}\n" +
                        "Size: ${String.format("%.2f KB", exportFile.length() / 1024.0)}"
                Log.d("DatabaseExport", message)
                onComplete(message)
            } else {
                onComplete("Failed to export database: Export file not created")
            }
            
        } catch (e: Exception) {
            Log.e("DatabaseExport", "Export failed", e)
            onComplete("Export failed: ${e.localizedMessage ?: e.message ?: "Unknown error"}")
        }
    }
}