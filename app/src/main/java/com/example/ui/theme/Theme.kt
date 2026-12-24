package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LabDarkColorScheme = darkColorScheme(
    primary = CyanPrimary,
    onPrimary = ObsidianBackground,
    primaryContainer = CyanMuted,
    onPrimaryContainer = CyanPrimary,
    secondary = EmeraldSignal,
    onSecondary = ObsidianBackground,
    secondaryContainer = EmeraldMuted,
    onSecondaryContainer = EmeraldSignal,
    tertiary = VioletExperimental,
    onTertiary = TextPrimary,
    tertiaryContainer = VioletMuted,
    onTertiaryContainer = VioletExperimental,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = SurfaceLayer1,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceLayer2,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = SurfaceLayer1,
    surfaceContainer = SurfaceLayer2,
    surfaceContainerHigh = SurfaceLayer3,
    surfaceContainerHighest = SurfaceLayer3,
    outline = BorderHairline,
    outlineVariant = BorderHairline,
    error = CoralAlert,
    onError = ObsidianBackground,
    errorContainer = CoralMuted,
    onErrorContainer = CoralAlert
)

val LabShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun EdgeFpsLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LabDarkColorScheme,
        typography = EdgeFpsTypography,
        shapes = LabShapes,
        content = content
    )
}
