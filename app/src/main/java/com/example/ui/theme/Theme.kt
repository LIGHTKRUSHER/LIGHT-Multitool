package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode {
    OLED_STEALTH,
    OBSIDIAN_INSTRUMENT,
    ANODIZED_LIGHT
}

@Immutable
data class InstrumentColors(
    val photonAmber: Color,
    val photonAmberGlow: Color,
    val opticCyan: Color,
    val emeraldLock: Color,
    val crimsonAlert: Color,
    val gridLine: Color,
    val dialTrack: Color
)

val LocalInstrumentColors = staticCompositionLocalOf {
    InstrumentColors(
        photonAmber = PhotonAmber,
        photonAmberGlow = PhotonAmberBright,
        opticCyan = OpticCyan,
        emeraldLock = EmeraldLock,
        crimsonAlert = CrimsonAlert,
        gridLine = StealthOutlineVariant,
        dialTrack = StealthSurfaceContainerHigh
    )
}

private val OledStealthColorScheme = darkColorScheme(
    primary = EmeraldCommand,
    onPrimary = OnEmeraldCommand,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = OpticCyan,
    onSecondary = OnOpticCyan,
    secondaryContainer = OpticCyanContainer,
    onSecondaryContainer = OnOpticCyanContainer,
    tertiary = PhotonAmber,
    onTertiary = OnPhotonAmber,
    error = CrimsonAlert,
    onError = Color(0xFF310004),
    background = StealthBackground,
    onBackground = TextPrimaryDark,
    surface = StealthSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = StealthSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerHigh = StealthSurfaceContainerHigh,
    outline = StealthOutline,
    outlineVariant = StealthOutlineVariant
)

private val DarkColorScheme = darkColorScheme(
    primary = PhotonAmber,
    onPrimary = OnPhotonAmber,
    primaryContainer = PhotonAmberContainer,
    onPrimaryContainer = OnPhotonAmberContainer,
    secondary = OpticCyan,
    onSecondary = OnOpticCyan,
    secondaryContainer = OpticCyanContainer,
    onSecondaryContainer = OnOpticCyanContainer,
    tertiary = EmeraldLock,
    onTertiary = Color(0xFF00210E),
    error = CrimsonAlert,
    onError = Color(0xFF310004),
    background = ObsidianBackground,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant
)

private val LightColorScheme = lightColorScheme(
    primary = AmberDarkAccent,
    onPrimary = Color.White,
    primaryContainer = AmberLightContainer,
    onPrimaryContainer = OnAmberLightContainer,
    secondary = CyanDarkAccent,
    onSecondary = Color.White,
    secondaryContainer = CyanLightContainer,
    onSecondaryContainer = OnCyanLightContainer,
    tertiary = Color(0xFF008744),
    onTertiary = Color.White,
    error = Color(0xFFD32F2F),
    onError = Color.White,
    background = AluminumBackground,
    onBackground = TextPrimaryLight,
    surface = AluminumSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = AluminumSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerHigh = AluminumSurfaceContainerHigh,
    outline = AluminumOutline,
    outlineVariant = AluminumSurfaceVariant
)

@Composable
fun LightMultitoolTheme(
    themeMode: AppThemeMode = AppThemeMode.OLED_STEALTH,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.OLED_STEALTH -> OledStealthColorScheme
        AppThemeMode.OBSIDIAN_INSTRUMENT -> DarkColorScheme
        AppThemeMode.ANODIZED_LIGHT -> LightColorScheme
    }
    val instrumentColors = when (themeMode) {
        AppThemeMode.OLED_STEALTH -> InstrumentColors(
            photonAmber = PhotonAmber,
            photonAmberGlow = PhotonAmberBright,
            opticCyan = OpticCyan,
            emeraldLock = EmeraldCommand,
            crimsonAlert = CrimsonAlert,
            gridLine = StealthOutlineVariant,
            dialTrack = StealthSurfaceContainerHigh
        )
        AppThemeMode.OBSIDIAN_INSTRUMENT -> InstrumentColors(
            photonAmber = PhotonAmber,
            photonAmberGlow = PhotonAmberBright,
            opticCyan = OpticCyan,
            emeraldLock = EmeraldLock,
            crimsonAlert = CrimsonAlert,
            gridLine = ObsidianOutlineVariant,
            dialTrack = ObsidianSurfaceContainerHigh
        )
        AppThemeMode.ANODIZED_LIGHT -> InstrumentColors(
            photonAmber = AmberDarkAccent,
            photonAmberGlow = PhotonAmber,
            opticCyan = CyanDarkAccent,
            emeraldLock = Color(0xFF008744),
            crimsonAlert = Color(0xFFD32F2F),
            gridLine = AluminumSurfaceVariant,
            dialTrack = AluminumSurfaceContainerHigh
        )
    }

    CompositionLocalProvider(LocalInstrumentColors provides instrumentColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LightMultitoolTypography,
            shapes = LightMultitoolShapes,
            content = content
        )
    }
}
