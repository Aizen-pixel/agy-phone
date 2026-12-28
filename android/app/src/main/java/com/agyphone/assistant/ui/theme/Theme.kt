package com.agyphone.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.agyphone.assistant.data.AppContainer

private val CarbonColorScheme = darkColorScheme(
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
    surfaceContainer = ComposerSurface,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHighest,
    outline = Color(0xFF282730),
    outlineVariant = Color(0xFF1C1B22)
)

private val AmoledColorScheme = CarbonColorScheme.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF09090B),
    surfaceVariant = Color(0xFF121216),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF060608),
    surfaceContainer = Color(0xFF0B0B0E),
    surfaceContainerHigh = Color(0xFF141418),
    surfaceContainerHighest = Color(0xFF1C1C22),
)

private val MidnightColorScheme = CarbonColorScheme.copy(
    primary = Color(0xFF60A5FA),
    background = Color(0xFF070B14),
    surface = Color(0xFF0E1525),
    surfaceVariant = Color(0xFF162036),
    surfaceContainerLowest = Color(0xFF070B14),
    surfaceContainerLow = Color(0xFF0B111E),
    surfaceContainer = Color(0xFF0E1525),
    surfaceContainerHigh = Color(0xFF162036),
    surfaceContainerHighest = Color(0xFF1F2D49),
)

private val TokyoColorScheme = CarbonColorScheme.copy(
    primary = Color(0xFF7AA2F7),
    secondary = Color(0xFFBB9AF7),
    tertiary = Color(0xFF9ECE6A),
    background = Color(0xFF1A1B26),
    surface = Color(0xFF1F2335),
    surfaceVariant = Color(0xFF292E42),
    surfaceContainerLowest = Color(0xFF16161E),
    surfaceContainerLow = Color(0xFF1A1B26),
    surfaceContainer = Color(0xFF1F2335),
    surfaceContainerHigh = Color(0xFF292E42),
    surfaceContainerHighest = Color(0xFF343B58),
)

@Composable
fun AgyPhoneTheme(
    content: @Composable () -> Unit
) {
    val preset by AppContainer.settings.themePreset.collectAsState()
    val scheme = when (preset) {
        "amoled" -> AmoledColorScheme
        "midnight" -> MidnightColorScheme
        "tokyo" -> TokyoColorScheme
        else -> CarbonColorScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = AgyTypography,
        content = content
    )
}
