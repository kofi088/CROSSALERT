package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CrossAlertColorScheme = darkColorScheme(
    primary = CyanPulse,
    onPrimary = OnCyan,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanBright,
    secondary = SkyHighlight,
    onSecondary = OnCyan,
    secondaryContainer = NavyCard,
    onSecondaryContainer = TextPrimary,
    tertiary = SafetyAmber,
    onTertiary = OnCyan,
    tertiaryContainer = SafetyAmberContainer,
    onTertiaryContainer = SafetyAmber,
    error = SafetyRed,
    onError = OnWarning,
    errorContainer = SafetyRedContainer,
    onErrorContainer = SafetyRedBright,
    background = NavyAbyss,
    onBackground = TextPrimary,
    surface = NavyBase,
    onSurface = TextPrimary,
    surfaceVariant = NavySurface,
    onSurfaceVariant = TextSecondary,
    outline = NavyBorder,
    outlineVariant = NavyCard,
    surfaceContainerLowest = NavyAbyss,
    surfaceContainerLow = NavyBase,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavyCard,
    surfaceContainerHighest = NavyBorder,
)

private val CrossAlertShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CrossAlertTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CrossAlertColorScheme,
        typography = AppTypography,
        shapes = CrossAlertShapes,
        content = content,
    )
}
