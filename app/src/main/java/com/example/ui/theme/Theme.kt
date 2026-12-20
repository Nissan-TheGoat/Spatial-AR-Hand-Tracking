package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AirScreensDarkScheme = darkColorScheme(
    primary = SpatialWhite,
    onPrimary = SpaceObsidian,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = SpatialWhite,
    secondary = SoftIndigo,
    onSecondary = SpaceObsidian,
    secondaryContainer = SoftIndigoContainer,
    onSecondaryContainer = SoftIndigo,
    tertiary = SpatialMint,
    onTertiary = SpaceObsidian,
    error = SpatialRose,
    onError = SpaceObsidian,
    background = SpaceObsidian,
    onBackground = GlassWhite,
    surface = SpaceSlate,
    onSurface = GlassWhite,
    surfaceVariant = SpaceSurface,
    onSurfaceVariant = GlassMuted,
    surfaceContainerLowest = SpaceObsidian,
    surfaceContainerLow = SpaceSlate,
    surfaceContainer = SpaceSurface,
    surfaceContainerHigh = SpaceSurfaceHigh,
    outline = GlassBorder,
    outlineVariant = GlassBorderSoft,
)

private val AirScreensShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(38.dp),
)

@Composable
fun AirScreensTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = AirScreensDarkScheme,
        typography = Typography,
        shapes = AirScreensShapes,
        content = content,
    )
}
