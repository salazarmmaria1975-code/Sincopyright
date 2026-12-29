package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MonochromeColorScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = PureBlack,
    primaryContainer = WhiteContainer,
    onPrimaryContainer = PureWhite,
    secondary = SoftWhite,
    onSecondary = PureBlack,
    secondaryContainer = CharcoalElevated,
    onSecondaryContainer = PureWhite,
    tertiary = PureWhite,
    onTertiary = PureBlack,
    tertiaryContainer = WhiteGlowDim,
    onTertiaryContainer = PureWhite,
    error = ErrorMono,
    onError = PureBlack,
    errorContainer = ErrorMonoContainer,
    onErrorContainer = PureWhite,
    background = PureBlack,
    onBackground = PureWhite,
    surface = ObsidianSurface,
    onSurface = PureWhite,
    surfaceVariant = GraphiteCard,
    onSurfaceVariant = SilverInk,
    surfaceContainerLowest = PureBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = GraphiteCard,
    surfaceContainerHigh = CharcoalElevated,
    surfaceContainerHighest = HighestMonochrome,
    outline = CrispHairline,
    outlineVariant = SubtleHairline
)

val AuraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AuraHiFiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MonochromeColorScheme,
        typography = AuraTypography,
        shapes = AuraShapes,
        content = content
    )
}
