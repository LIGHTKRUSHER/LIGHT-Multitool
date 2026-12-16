package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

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
        gridLine = ObsidianOutlineVariant,
        dialTrack = ObsidianSurfaceContainerHigh
    )
}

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
    darkTheme: Boolean = true,
    followSystemTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDark = if (followSystemTheme) isSystemInDarkTheme() else darkTheme
    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val instrumentColors = if (useDark) {
        InstrumentColors(
            photonAmber = PhotonAmber,
            photonAmberGlow = PhotonAmberBright,
            opticCyan = OpticCyan,
            emeraldLock = EmeraldLock,
            crimsonAlert = CrimsonAlert,
            gridLine = ObsidianOutlineVariant,
            dialTrack = ObsidianSurfaceContainerHigh
        )
    } else {
        InstrumentColors(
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
