package com.agyphone.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AgyDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = AmoledBlack,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = VividViolet,
    onSecondary = Color.White,
    secondaryContainer = VividVioletContainer,
    onSecondaryContainer = VividViolet,
    tertiary = StatusGreen,
    onTertiary = AmoledBlack,
    error = EmergencyRed,
    onError = Color.White,
    errorContainer = EmergencyRedContainer,
    onErrorContainer = EmergencyRed,
    background = AmoledBlack,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceHighest,
    surfaceContainerHighest = SurfaceHighest,
    outline = SurfaceBorder,
    outlineVariant = Color(0xFF1A2233)
)

@Composable
fun AgyPhoneTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AgyDarkColorScheme,
        typography = AgyTypography,
        content = content
    )
}
