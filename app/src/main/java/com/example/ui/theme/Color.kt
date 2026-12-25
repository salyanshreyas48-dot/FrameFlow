package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// FrameFlow Studio Dark — OLED foundation
val StudioTrueBlack = Color(0xFF000000)        // True OLED Black for editor & main canvas
val StudioObsidian = Color(0xFF0E1014)         // Bottom sheets, bars, modals
val StudioCharcoal = Color(0xFF171A21)         // Pills, cards, inputs
val StudioCharcoalElevated = Color(0xFF1E222B) // Pressed/hover state & popovers
val StudioCharcoalHighest = Color(0xFF252A36)  // Selected neutral container

// Crisp hairline dividers & borders
val StudioHairline = Color(0xFF242934)
val StudioHairlineStrong = Color(0xFF343B4A)

// Text hierarchy (high contrast on OLED black without harsh pure white glare)
val StudioTextPrimary = Color(0xFFF3F5F8)
val StudioTextSecondary = Color(0xFF949DAA)
val StudioTextTertiary = Color(0xFF646E7D)

// Primary accent — Electric Cyan (used sparingly for active playhead, selection, primary CTA)
val ElectricCyan = Color(0xFF00E5FF)
val ElectricCyanDim = Color(0xFF00B8D4)
val ElectricCyanMuted = Color(0xFF0A2A32)
val OnElectricCyan = Color(0xFF001418)
val ElectricCyanContainer = Color(0xFF072B33)
val OnElectricCyanContainer = Color(0xFFB3F7FF)

// Secondary muted track-type accents
val TrackVideoAccent = Color(0xFF38BDF8)       // Slate/Cyan
val TrackVideoContainer = Color(0xFF0D2330)
val TrackAudioAccent = Color(0xFF10B981)       // Emerald
val TrackAudioContainer = Color(0xFF0B2920)
val TrackTextAccent = Color(0xFFF59E0B)        // Amber
val TrackTextContainer = Color(0xFF2D200B)
val TrackOverlayAccent = Color(0xFF8B5CF6)     // Violet
val TrackOverlayContainer = Color(0xFF1F1838)

// Glassmorphic badge scrims
val GlassScrimDark = Color(0xB80E1014)
val GlassBorderLight = Color(0x33FFFFFF)

// Neutral secondary roles (keeps MaterialTheme cohesive)
val MutedSteel = Color(0xFF8D99AE)
val OnMutedSteel = Color(0xFF0E1014)
val MutedSteelContainer = Color(0xFF1B2029)
val OnMutedSteelContainer = Color(0xFFDDE3EC)

// Restrained destructive semantic status
val StudioCoralError = Color(0xFFEF4444)
val OnStudioCoralError = Color(0xFF2B0606)
val StudioCoralContainer = Color(0xFF331114)
val OnStudioCoralContainer = Color(0xFFFCA5A5)
