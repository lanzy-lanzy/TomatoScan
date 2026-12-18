package com.ml.tomatoscan.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = CoralPrimaryDark,
    onPrimary = Color(0xFF280704),
    primaryContainer = CoralContainerDark,
    onPrimaryContainer = OnCoralContainerDark,
    secondary = MintEmeraldDark,
    onSecondary = Color(0xFF042614),
    secondaryContainer = MintEmeraldContainerDark,
    onSecondaryContainer = OnMintEmeraldContainerDark,
    tertiary = GoldenAmberDark,
    onTertiary = Color(0xFF331D00),
    tertiaryContainer = GoldenAmberContainerDark,
    background = ObsidianBg,
    onBackground = CrispOffWhite,
    surface = ObsidianSurface,
    onSurface = CrispOffWhite,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = MutedSageTextDark,
    outline = SubtleOutlineDark,
    outlineVariant = Color(0xFF223028),
    error = Color(0xFFFF6B6B),
    errorContainer = Color(0xFF5C1515),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val LightColorScheme = lightColorScheme(
    primary = CrimsonPrimary,
    onPrimary = White,
    primaryContainer = CrimsonContainerLight,
    onPrimaryContainer = OnCrimsonContainerLight,
    secondary = BotanicalEmerald,
    onSecondary = White,
    secondaryContainer = BotanicalEmeraldContainer,
    onSecondaryContainer = OnBotanicalEmeraldContainer,
    tertiary = HarvestAmber,
    onTertiary = White,
    tertiaryContainer = HarvestAmberContainer,
    onTertiaryContainer = OnHarvestAmberContainer,
    background = AlabasterBg,
    onBackground = DeepForestText,
    surface = PureSurface,
    onSurface = DeepForestText,
    surfaceVariant = SageSurfaceVariant,
    onSurfaceVariant = MutedForestText,
    outline = SubtleOutlineLight,
    outlineVariant = Color(0xFFE5ECE4),
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

@Composable
fun TomatoScanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.setDecorFitsSystemWindows(window, false)
            // Transparent system bars so edge-to-edge hero headers and floating liquid glass bar shine
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.Transparent.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
