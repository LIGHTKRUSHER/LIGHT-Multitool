package com.light.multitool

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val OledScheme = darkColorScheme(
    primary = Color(0xFF22D3EE),
    onPrimary = Color(0xFF001014),
    secondary = Color(0xFF34D399),
    background = Color(0xFF000000),
    surface = Color(0xFF07090C),
    surfaceVariant = Color(0xFF12161C),
    onSurface = Color(0xFFE5E7EB),
    onSurfaceVariant = Color(0xFF9CA3AF)
)

private val MonoDark = darkColorScheme(
    primary = Color(0xFFE5E5E5),
    onPrimary = Color(0xFF111111),
    secondary = Color(0xFFA3A3A3),
    background = Color(0xFF0A0A0A),
    surface = Color(0xFF141414),
    surfaceVariant = Color(0xFF1F1F1F),
    onSurface = Color(0xFFEDEDED),
    onSurfaceVariant = Color(0xFFB0B0B0)
)

private val MonoLight = lightColorScheme(
    primary = Color(0xFF1F1F1F),
    onPrimary = Color(0xFFF5F5F5),
    secondary = Color(0xFF525252),
    background = Color(0xFFFAFAFA),
    surface = Color(0xFFF0F0F0),
    surfaceVariant = Color(0xFFE5E5E5),
    onSurface = Color(0xFF171717),
    onSurfaceVariant = Color(0xFF525252)
)

@Composable
fun LightMultitoolTheme(mode: String, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when (mode) {
        "OLED" -> OledScheme
        "MONO" -> if (dark) MonoDark else MonoLight
        else -> if (Build.VERSION.SDK_INT >= 31) {
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        } else {
            if (dark) darkColorScheme() else lightColorScheme()
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
