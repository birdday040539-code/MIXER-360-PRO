package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MixerDarkColorScheme = darkColorScheme(
    primary = SignalCyan,
    onPrimary = StudioInsetWell,
    primaryContainer = SignalCyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = SignalAmber,
    onSecondary = StudioInsetWell,
    secondaryContainer = SignalAmberDim,
    onSecondaryContainer = TextPrimary,
    tertiary = SignalEmerald,
    onTertiary = StudioInsetWell,
    tertiaryContainer = SignalEmeraldDim,
    onTertiaryContainer = TextPrimary,
    error = SignalCoral,
    onError = TextPrimary,
    errorContainer = SignalCoralDim,
    onErrorContainer = TextPrimary,
    background = StudioCanvas,
    onBackground = TextPrimary,
    surface = StudioRackSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioChannelStrip,
    onSurfaceVariant = TextSecondary,
    outline = StudioBorder,
    outlineVariant = StudioBorderBright
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun Mixer360ProTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MixerDarkColorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
