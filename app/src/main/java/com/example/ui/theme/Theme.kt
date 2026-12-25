package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class StudioColors(
    val trueBlack: Color = StudioTrueBlack,
    val obsidian: Color = StudioObsidian,
    val charcoal: Color = StudioCharcoal,
    val charcoalElevated: Color = StudioCharcoalElevated,
    val hairline: Color = StudioHairline,
    val hairlineStrong: Color = StudioHairlineStrong,
    val textPrimary: Color = StudioTextPrimary,
    val textSecondary: Color = StudioTextSecondary,
    val textTertiary: Color = StudioTextTertiary,
    val cyan: Color = ElectricCyan,
    val cyanDim: Color = ElectricCyanDim,
    val cyanMuted: Color = ElectricCyanMuted,
    val videoAccent: Color = TrackVideoAccent,
    val videoContainer: Color = TrackVideoContainer,
    val audioAccent: Color = TrackAudioAccent,
    val audioContainer: Color = TrackAudioContainer,
    val textAccent: Color = TrackTextAccent,
    val textContainer: Color = TrackTextContainer,
    val overlayAccent: Color = TrackOverlayAccent,
    val overlayContainer: Color = TrackOverlayContainer,
    val glassScrim: Color = GlassScrimDark,
    val glassBorder: Color = GlassBorderLight,
)

private val LocalStudioColors = staticCompositionLocalOf { StudioColors() }

private val FrameFlowOledColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = OnElectricCyanContainer,
    inversePrimary = ElectricCyanDim,
    secondary = MutedSteel,
    onSecondary = OnMutedSteel,
    secondaryContainer = MutedSteelContainer,
    onSecondaryContainer = OnMutedSteelContainer,
    tertiary = TrackOverlayAccent,
    onTertiary = StudioTrueBlack,
    tertiaryContainer = TrackOverlayContainer,
    onTertiaryContainer = StudioTextPrimary,
    background = StudioTrueBlack,
    onBackground = StudioTextPrimary,
    surface = StudioObsidian,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioCharcoal,
    onSurfaceVariant = StudioTextSecondary,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = StudioTrueBlack,
    surfaceContainerLow = StudioObsidian,
    surfaceContainer = StudioCharcoal,
    surfaceContainerHigh = StudioCharcoalElevated,
    surfaceContainerHighest = StudioCharcoalHighest,
    outline = StudioHairlineStrong,
    outlineVariant = StudioHairline,
    error = StudioCoralError,
    onError = OnStudioCoralError,
    errorContainer = StudioCoralContainer,
    onErrorContainer = OnStudioCoralContainer,
)

object FrameFlowThemeTokens {
    val colors: StudioColors
        @Composable
        @ReadOnlyComposable
        get() = LocalStudioColors.current
}

@Composable
fun FrameFlowTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalStudioColors provides StudioColors()) {
        MaterialTheme(
            colorScheme = FrameFlowOledColorScheme,
            typography = FrameFlowTypography,
            shapes = FrameFlowShapes,
            content = content,
        )
    }
}
