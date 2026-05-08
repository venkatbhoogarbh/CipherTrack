package com.venkatbhoogarbh.CipherTrack

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF00838F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF4FC3D9),
    onPrimaryContainer = Color(0xFF001F25),
    secondary = Color(0xFF0CA3AA),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB5EBF2),
    onSecondaryContainer = Color(0xFF001F25),
    background = Color(0xFFFDF8F9),
    onBackground = Color(0xFF1A1C1D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1C1D),
    surfaceVariant = Color(0xFFF5F5F5),
    onSurfaceVariant = Color(0xFF42474E)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4FC3D9),
    onPrimary = Color(0xFF00363D),
    primaryContainer = Color(0xFF004F58),
    onPrimaryContainer = Color(0xFFB5EBF2),
    secondary = Color(0xFFB5EBF2),
    onSecondary = Color(0xFF00363D),
    secondaryContainer = Color(0xFF004F58),
    onSecondaryContainer = Color(0xFFB5EBF2),
    background = Color(0xFF121212),
    onBackground = Color(0xFFE2E2E2),
    surface = Color(0xFF1E1E1E),
    onSurface = Color(0xFFE6E6E6),
    surfaceVariant = Color(0xFF2C2C2C),
    onSurfaceVariant = Color(0xFFC0C0C0)
)

@Composable
fun CipherTrackTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
