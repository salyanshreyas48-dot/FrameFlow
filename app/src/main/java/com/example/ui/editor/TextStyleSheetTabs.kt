package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.TextAlignMode
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextFillMode
import com.example.domain.model.TextPillPreset
import com.example.domain.model.TimelineClip
import com.example.ui.theme.FrameFlowThemeTokens
import kotlin.math.roundToInt

/**
 * Tab 0: Font — 5 bundled font chips rendered in their actual typeface + size slider.
 */
@Composable
internal fun TextFontTab(
    clip: TimelineClip,
    enabled: Boolean,
    onUpdate: (TimelineClip) -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OverlayFontFamily.entries.forEach { family ->
                val selected = clip.overlayFontFamily == family
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) colors.cyan.copy(alpha = 0.14f) else colors.charcoal)
                        .border(
                            width = if (selected) 1.dp else 0.75.dp,
                            color = if (selected) colors.cyan else colors.hairlineStrong,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .clickable(
                            enabled = enabled,
                            role = Role.Button,
                            onClick = { onUpdate(clip.copy(overlayFontFamily = family)) },
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("text_font_chip_${family.name}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = family.label,
                        fontFamily = resolveComposeFontFamily(family),
                        fontWeight = if (family == OverlayFontFamily.HANDWRITTEN) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = if (family == OverlayFontFamily.HANDWRITTEN) 15.sp else 13.sp,
                        color = if (selected) colors.cyan else colors.textPrimary,
                        maxLines = 1,
                    )
                }
            }
        }

        val sizeFraction = ((clip.overlayFontSizeSp - 14f) / 50f).coerceIn(0f, 1f)
        TextSliderRow(
            label = "Size",
            valueText = "${clip.overlayFontSizeSp.roundToInt()}sp",
            fraction = sizeFraction,
            onFractionChange = { frac ->
                onUpdate(clip.copy(overlayFontSizeSp = 14f + frac * 50f))
            },
            enabled = enabled,
            testTag = "text_font_size_slider",
        )
    }
}

/**
 * Tab 1: Style — Sub-chips for Fill, Stroke, Shadow, Glow with curated swatches, hex input, and sliders.
 */
@Composable
internal fun TextStyleLayerTab(
    clip: TimelineClip,
    enabled: Boolean,
    onUpdate: (TimelineClip) -> Unit,
) {
    val style = clip.textStyle
    var layerIdx by remember { mutableIntStateOf(0) }
    var editingGradientEnd by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ContextualSegmentedTabs(
            labels = listOf("Fill", "Stroke", "Shadow", "Glow"),
            selectedIndex = layerIdx,
            onSelect = { layerIdx = it },
            modifier = Modifier.fillMaxWidth(),
            testTagPrefix = "text_layer_subtab",
        )

        when (layerIdx) {
            0 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TextFillMode.entries.forEach { mode ->
                        ContextualPillChip(
                            label = mode.label,
                            selected = style.fillMode == mode,
                            enabled = enabled,
                            onClick = { onUpdate(clip.copy(textStyle = style.copy(fillMode = mode))) },
                            modifier = Modifier.testTag("text_fill_mode_${mode.name}"),
                        )
                    }
                    if (style.fillMode == TextFillMode.GRADIENT) {
                        ContextualPillChip(
                            label = if (editingGradientEnd) "End Color" else "Start Color",
                            selected = editingGradientEnd,
                            enabled = enabled,
                            onClick = { editingGradientEnd = !editingGradientEnd },
                            modifier = Modifier.testTag("text_gradient_stop_toggle"),
                        )
                    }
                }

                val activeColor = when {
                    style.fillMode == TextFillMode.SOLID -> clip.overlayTextColorArgb
                    editingGradientEnd -> style.gradientEndArgb
                    else -> style.gradientStartArgb
                }
                val applyColor: (Long) -> Unit = { argb ->
                    when {
                        style.fillMode == TextFillMode.SOLID -> onUpdate(clip.copy(overlayTextColorArgb = argb))
                        editingGradientEnd -> onUpdate(clip.copy(textStyle = style.copy(gradientEndArgb = argb)))
                        else -> onUpdate(clip.copy(textStyle = style.copy(gradientStartArgb = argb)))
                    }
                }
                TextSwatchRow(
                    selectedArgb = activeColor,
                    onSelectArgb = applyColor,
                    enabled = enabled,
                    testTagPrefix = "text_fill",
                )
                HexColorInputRow(
                    currentArgb = activeColor,
                    onApplyArgb = applyColor,
                    enabled = enabled,
                    testTag = "text_fill_hex_input",
                )
                if (style.fillMode == TextFillMode.GRADIENT) {
                    TextSliderRow(
                        label = "Gradient Angle",
                        valueText = "${style.gradientAngleDeg.roundToInt()}°",
                        fraction = ((style.gradientAngleDeg % 360f + 360f) % 360f) / 360f,
                        onFractionChange = { f ->
                            onUpdate(clip.copy(textStyle = style.copy(gradientAngleDeg = f * 360f)))
                        },
                        enabled = enabled,
                        testTag = "text_gradient_angle_slider",
                    )
                }
            }

            1 -> {
                ContextualPillChip(
                    label = if (style.strokeEnabled) "Outline On" else "Outline Off",
                    selected = style.strokeEnabled,
                    enabled = enabled,
                    onClick = { onUpdate(clip.copy(textStyle = style.copy(strokeEnabled = !style.strokeEnabled))) },
                    modifier = Modifier.testTag("text_stroke_toggle"),
                )
                TextSwatchRow(
                    selectedArgb = style.strokeColorArgb,
                    onSelectArgb = { argb ->
                        onUpdate(clip.copy(textStyle = style.copy(strokeEnabled = true, strokeColorArgb = argb)))
                    },
                    enabled = enabled,
                    testTagPrefix = "text_stroke",
                )
                HexColorInputRow(
                    currentArgb = style.strokeColorArgb,
                    onApplyArgb = { argb ->
                        onUpdate(clip.copy(textStyle = style.copy(strokeEnabled = true, strokeColorArgb = argb)))
                    },
                    enabled = enabled,
                    testTag = "text_stroke_hex_input",
                )
                TextSliderRow(
                    label = "Width",
                    valueText = String.format("%.1fdp", style.strokeWidthDp),
                    fraction = ((style.strokeWidthDp - 0.5f) / 9.5f).coerceIn(0f, 1f),
                    onFractionChange = { f ->
                        onUpdate(clip.copy(textStyle = style.copy(strokeEnabled = true, strokeWidthDp = 0.5f + f * 9.5f)))
                    },
                    enabled = enabled,
                    testTag = "text_stroke_width_slider",
                )
            }

            2 -> {
                ContextualPillChip(
                    label = if (style.shadowEnabled) "Shadow On" else "Shadow Off",
                    selected = style.shadowEnabled,
                    enabled = enabled,
                    onClick = { onUpdate(clip.copy(textStyle = style.copy(shadowEnabled = !style.shadowEnabled))) },
                    modifier = Modifier.testTag("text_shadow_toggle"),
                )
                TextSwatchRow(
                    selectedArgb = style.shadowColorArgb,
                    onSelectArgb = { argb ->
                        onUpdate(clip.copy(textStyle = style.copy(shadowEnabled = true, shadowColorArgb = argb)))
                    },
                    enabled = enabled,
                    testTagPrefix = "text_shadow",
                )
                TextSliderRow(
                    label = "Opacity",
                    valueText = "${(style.shadowOpacity * 100f).roundToInt()}%",
                    fraction = style.shadowOpacity.coerceIn(0f, 1f),
                    onFractionChange = { f ->
                        onUpdate(clip.copy(textStyle = style.copy(shadowEnabled = true, shadowOpacity = f)))
                    },
                    enabled = enabled,
                    testTag = "text_shadow_opacity_slider",
                )
                TextSliderRow(
                    label = "Blur",
                    valueText = "${style.shadowBlurDp.roundToInt()}dp",
                    fraction = (style.shadowBlurDp / 28f).coerceIn(0f, 1f),
                    onFractionChange = { f ->
                        onUpdate(clip.copy(textStyle = style.copy(shadowEnabled = true, shadowBlurDp = f * 28f)))
                    },
                    enabled = enabled,
                    testTag = "text_shadow_blur_slider",
                )
                TextSliderRow(
                    label = "Offset Y",
                    valueText = "${style.shadowOffsetYDp.roundToInt()}dp",
                    fraction = ((style.shadowOffsetYDp + 20f) / 40f).coerceIn(0f, 1f),
                    onFractionChange = { f ->
                        onUpdate(clip.copy(textStyle = style.copy(shadowEnabled = true, shadowOffsetYDp = f * 40f - 20f)))
                    },
                    enabled = enabled,
                    bipolar = true,
                    testTag = "text_shadow_offset_y_slider",
                )
                TextSliderRow(
                    label = "Offset X",
                    valueText = "${style.shadowOffsetXDp.roundToInt()}dp",
                    fraction = ((style.shadowOffsetXDp + 20f) / 40f).coerceIn(0f, 1f),
                    onFractionChange = { f ->
                        onUpdate(clip.copy(textStyle = style.copy(shadowEnabled = true, shadowOffsetXDp = f * 40f - 20f)))
                    },
                    enabled = enabled,
                    bipolar = true,
                    testTag = "text_shadow_offset_x_slider",
                )
            }

            3 -> {
                ContextualPillChip(
                    label = if (style.glowEnabled) "Glow On" else "Glow Off",
                    selected = style.glowEnabled,
                    enabled = enabled,
                    onClick = { onUpdate(clip.copy(textStyle = style.copy(glowEnabled = !style.glowEnabled))) },
                    modifier = Modifier.testTag("text_glow_toggle"),
                )
                TextSwatchRow(
                    selectedArgb = style.glowColorArgb,
                    onSelectArgb = { argb ->
                        onUpdate(clip.copy(textStyle = style.copy(glowEnabled = true, glowColorArgb = argb)))
                    },
                    enabled = enabled,
                    testTagPrefix = "text_glow",
                )
                HexColorInputRow(
                    currentArgb = style.glowColorArgb,
                    onApplyArgb = { argb ->
                        onUpdate(clip.copy(textStyle = style.copy(glowEnabled = true, glowColorArgb = argb)))
                    },
                    enabled = enabled,
                    testTag = "text_glow_hex_input",
                )
                TextSliderRow(
                    label = "Intensity",
                    valueText = "${(style.glowIntensity * 100f).roundToInt()}%",
                    fraction = style.glowIntensity.coerceIn(0f, 1f),
                    onFractionChange = { f ->
                        onUpdate(clip.copy(textStyle = style.copy(glowEnabled = true, glowIntensity = f)))
                    },
                    enabled = enabled,
                    testTag = "text_glow_intensity_slider",
                )
                TextSliderRow(
                    label = "Radius",
                    valueText = "${style.glowBlurDp.roundToInt()}dp",
                    fraction = (style.glowBlurDp / 32f).coerceIn(0f, 1f),
                    onFractionChange = { f ->
                        onUpdate(clip.copy(textStyle = style.copy(glowEnabled = true, glowBlurDp = f * 32f)))
                    },
                    enabled = enabled,
                    testTag = "text_glow_blur_slider",
                )
            }
        }
    }
}

/**
 * Tab 2: Bubble / Pill — One-tap presets + color, opacity, corner radius, and H/V padding.
 */
@Composable
internal fun TextBubbleTab(
    clip: TimelineClip,
    enabled: Boolean,
    onUpdate: (TimelineClip) -> Unit,
) {
    val style = clip.textStyle
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TextPillPreset.entries.forEach { preset ->
                ContextualPillChip(
                    label = preset.label,
                    selected = when (preset) {
                        TextPillPreset.NONE -> !clip.overlayBgPillEnabled
                        else -> clip.overlayBgPillEnabled && when (preset) {
                            TextPillPreset.CLEAN_GLASS -> style.pillBorderEnabled && !style.glowEnabled
                            TextPillPreset.NEON_OUTLINE -> style.pillBorderEnabled && style.glowEnabled
                            TextPillPreset.HIGHLIGHT_MARKER -> (clip.overlayBgColorArgb and 0x00FFFFFFL) == 0x00FACC15L
                            TextPillPreset.SOLID_DARK -> !style.pillBorderEnabled && (clip.overlayBgColorArgb and 0x00FFFFFFL) == 0x000E1014L
                            TextPillPreset.NONE -> false
                        }
                    },
                    enabled = enabled,
                    onClick = {
                        val (pillOn, colorAndStyle) = style.applyPillPreset(preset)
                        val (bgColor, nextStyle) = colorAndStyle
                        onUpdate(
                            clip.copy(
                                overlayBgPillEnabled = pillOn,
                                overlayBgColorArgb = bgColor,
                                textStyle = nextStyle,
                            ),
                        )
                    },
                    modifier = Modifier.testTag("text_pill_preset_${preset.name}"),
                )
            }
        }

        TextSwatchRow(
            selectedArgb = clip.overlayBgColorArgb,
            onSelectArgb = { argb ->
                onUpdate(clip.copy(overlayBgPillEnabled = true, overlayBgColorArgb = argb))
            },
            enabled = enabled,
            testTagPrefix = "text_pill_bg",
        )

        TextSliderRow(
            label = "Opacity",
            valueText = "${(style.pillOpacity * 100f).roundToInt()}%",
            fraction = style.pillOpacity.coerceIn(0f, 1f),
            onFractionChange = { f ->
                onUpdate(clip.copy(overlayBgPillEnabled = true, textStyle = style.copy(pillOpacity = f)))
            },
            enabled = enabled,
            testTag = "text_pill_opacity_slider",
        )
        TextSliderRow(
            label = "Corner Radius",
            valueText = "${style.pillCornerRadiusDp.roundToInt()}dp",
            fraction = (style.pillCornerRadiusDp / 40f).coerceIn(0f, 1f),
            onFractionChange = { f ->
                onUpdate(clip.copy(overlayBgPillEnabled = true, textStyle = style.copy(pillCornerRadiusDp = f * 40f)))
            },
            enabled = enabled,
            testTag = "text_pill_radius_slider",
        )
        TextSliderRow(
            label = "Padding H",
            valueText = "${style.pillPaddingHDp.roundToInt()}dp",
            fraction = (style.pillPaddingHDp / 40f).coerceIn(0f, 1f),
            onFractionChange = { f ->
                onUpdate(clip.copy(overlayBgPillEnabled = true, textStyle = style.copy(pillPaddingHDp = f * 40f)))
            },
            enabled = enabled,
            testTag = "text_pill_pad_h_slider",
        )
        TextSliderRow(
            label = "Padding V",
            valueText = "${style.pillPaddingVDp.roundToInt()}dp",
            fraction = (style.pillPaddingVDp / 28f).coerceIn(0f, 1f),
            onFractionChange = { f ->
                onUpdate(clip.copy(overlayBgPillEnabled = true, textStyle = style.copy(pillPaddingVDp = f * 28f)))
            },
            enabled = enabled,
            testTag = "text_pill_pad_v_slider",
        )
    }
}

/**
 * Tab 3: Animation — Sub-tabs In | Out | Loop with motion preset cards and duration slider.
 */
@Composable
internal fun TextAnimationTab(
    clip: TimelineClip,
    enabled: Boolean,
    onUpdate: (TimelineClip) -> Unit,
) {
    val style = clip.textStyle
    var animTab by remember { mutableIntStateOf(0) }
    val options = if (animTab == 2) TextAnimationType.LOOP_OPTIONS else TextAnimationType.IN_OUT_OPTIONS
    val activeType = when (animTab) {
        0 -> style.animationIn
        1 -> style.animationOut
        else -> style.animationLoop
    }
    val activeDurationMs = when (animTab) {
        0 -> style.animationInDurationMs
        1 -> style.animationOutDurationMs
        else -> style.animationLoopDurationMs
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ContextualSegmentedTabs(
            labels = listOf("In", "Out", "Loop"),
            selectedIndex = animTab,
            onSelect = { animTab = it },
            modifier = Modifier.fillMaxWidth(),
            testTagPrefix = "text_anim_subtab",
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { animType ->
                ContextualPillChip(
                    label = animType.label,
                    selected = activeType == animType,
                    enabled = enabled,
                    onClick = {
                        val nextStyle = when (animTab) {
                            0 -> style.copy(animationIn = animType)
                            1 -> style.copy(animationOut = animType)
                            else -> style.copy(animationLoop = animType)
                        }
                        onUpdate(clip.copy(textStyle = nextStyle))
                    },
                    modifier = Modifier
                        .widthIn(min = 68.dp)
                        .testTag("text_anim_option_${animTab}_${animType.name}"),
                )
            }
        }

        if (activeType != TextAnimationType.NONE) {
            val minMs = if (animTab == 2) 300f else 150f
            val maxMs = if (animTab == 2) 3000f else 2500f
            TextSliderRow(
                label = if (animTab == 2) "Cycle Period" else "Duration",
                valueText = String.format("%.2fs", activeDurationMs / 1000f),
                fraction = ((activeDurationMs - minMs) / (maxMs - minMs)).coerceIn(0f, 1f),
                onFractionChange = { f ->
                    val nextMs = (minMs + f * (maxMs - minMs)).toLong()
                    val nextStyle = when (animTab) {
                        0 -> style.copy(animationInDurationMs = nextMs)
                        1 -> style.copy(animationOutDurationMs = nextMs)
                        else -> style.copy(animationLoopDurationMs = nextMs)
                    }
                    onUpdate(clip.copy(textStyle = nextStyle))
                },
                enabled = enabled,
                testTag = "text_anim_duration_slider",
            )
        }
    }
}

/**
 * Tab 4: Layout — Alignment, Letter Spacing (tracking), Line Height, and Bold / Italic / All-Caps.
 */
@Composable
internal fun TextLayoutTab(
    clip: TimelineClip,
    enabled: Boolean,
    onUpdate: (TimelineClip) -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    val style = clip.textStyle

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextAlignMode.entries.forEach { align ->
                    val isSelected = style.textAlign == align
                    val icon = when (align) {
                        TextAlignMode.LEFT -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                        TextAlignMode.CENTER -> Icons.Rounded.FormatAlignCenter
                        TextAlignMode.RIGHT -> Icons.AutoMirrored.Rounded.FormatAlignRight
                    }
                    val cd = "Align ${align.label}"
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) colors.cyan.copy(alpha = 0.14f) else colors.charcoal)
                            .border(
                                width = if (isSelected) 1.dp else 0.75.dp,
                                color = if (isSelected) colors.cyan else colors.hairlineStrong,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable(
                                enabled = enabled,
                                role = Role.Button,
                                onClick = { onUpdate(clip.copy(textStyle = style.copy(textAlign = align))) },
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .semantics { contentDescription = cd }
                            .testTag("text_align_${align.name}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) colors.cyan else colors.textSecondary,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ContextualPillChip(
                    label = "B",
                    selected = style.isBold,
                    enabled = enabled,
                    onClick = {
                        val nextWeight = if (style.isBold) 400 else 700
                        onUpdate(clip.copy(textStyle = style.copy(fontWeight = nextWeight)))
                    },
                    modifier = Modifier.testTag("text_toggle_bold"),
                )
                ContextualPillChip(
                    label = "I",
                    selected = style.isItalic,
                    enabled = enabled,
                    onClick = {
                        onUpdate(clip.copy(textStyle = style.copy(isItalic = !style.isItalic)))
                    },
                    modifier = Modifier.testTag("text_toggle_italic"),
                )
                ContextualPillChip(
                    label = "TT",
                    selected = style.isAllCaps,
                    enabled = enabled,
                    onClick = {
                        onUpdate(clip.copy(textStyle = style.copy(isAllCaps = !style.isAllCaps)))
                    },
                    modifier = Modifier.testTag("text_toggle_all_caps"),
                )
            }
        }

        TextSliderRow(
            label = "Letter Spacing",
            valueText = String.format("%+.2fem", style.letterSpacingEm),
            fraction = ((style.letterSpacingEm + 0.08f) / 0.43f).coerceIn(0f, 1f),
            onFractionChange = { f ->
                onUpdate(clip.copy(textStyle = style.copy(letterSpacingEm = -0.08f + f * 0.43f)))
            },
            enabled = enabled,
            bipolar = false,
            testTag = "text_letter_spacing_slider",
        )

        TextSliderRow(
            label = "Line Height",
            valueText = String.format("%.2fx", style.lineHeightMultiplier),
            fraction = ((style.lineHeightMultiplier - 0.85f) / 1.15f).coerceIn(0f, 1f),
            onFractionChange = { f ->
                onUpdate(clip.copy(textStyle = style.copy(lineHeightMultiplier = 0.85f + f * 1.15f)))
            },
            enabled = enabled,
            testTag = "text_line_height_slider",
        )
    }
}
