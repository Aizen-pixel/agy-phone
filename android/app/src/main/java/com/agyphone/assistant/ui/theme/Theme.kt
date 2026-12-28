package com.agyphone.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AgyDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF0A0A0C),
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = VividViolet,
    onSecondary = Color(0xFF161028),
    secondaryContainer = VividVioletContainer,
    onSecondaryContainer = VividViolet,
    tertiary = StatusGreen,
    onTertiary = Color(0xFF0C1E14),
    error = EmergencyRed,
    onError = Color(0xFF260E0D),
    errorContainer = EmergencyRedContainer,
    onErrorContainer = EmergencyRed,
    background = AmoledBlack,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = NavBarSurface,
    surfaceContainer = SurfaceDark,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHighest,
    outline = SurfaceBorder,
    outlineVariant = Color(0xFF1C1B22)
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
