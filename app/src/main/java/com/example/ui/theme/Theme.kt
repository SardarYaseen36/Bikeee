package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BikeDarkColorScheme = darkColorScheme(
    primary = TealPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = TealContainer,
    onPrimaryContainer = TealPrimary,
    secondary = AmberIndicator,
    onSecondary = ObsidianBg,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberIndicator,
    tertiary = HeadlightBeam,
    onTertiary = ObsidianBg,
    tertiaryContainer = HeadlightContainer,
    onTertiaryContainer = HeadlightBeam,
    error = DangerCoral,
    onError = ObsidianBg,
    errorContainer = DangerContainer,
    onErrorContainer = DangerCoral,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = HairlineBorder,
    outlineVariant = HairlineDivider
)

val BikeControlShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BikeControlTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BikeDarkColorScheme,
        typography = BikeControlTypography,
        shapes = BikeControlShapes,
        content = content
    )
}
