package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorElevatedSurface = androidx.compose.ui.graphics.Color(0xFF1D2C4B)

private val CrewCallDarkColorScheme = darkColorScheme(
    primary = NovaPrimary,
    onPrimary = ObsidianVoid,
    primaryContainer = ObsidianCardElevated,
    onPrimaryContainer = TextPrimary,
    secondary = MusePrimary,
    onSecondary = ObsidianVoid,
    secondaryContainer = ObsidianCard,
    onSecondaryContainer = TextPrimary,
    tertiary = AtlasPrimary,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardElevated,
    surfaceContainerHighest = ColorElevatedSurface,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorder.copy(alpha = 0.5f),
    error = DangerCrimson,
    onError = TextPrimary,
)

val CrewCallShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CrewCallTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CrewCallDarkColorScheme,
        typography = CrewCallTypography,
        shapes = CrewCallShapes,
        content = content
    )
}
