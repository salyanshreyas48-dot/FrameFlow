package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.ClipKind
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.ShaderPreset
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineState
import com.example.domain.model.TimelineTransition
import com.example.domain.model.TrackType
import com.example.domain.timeline.TimelineReducer
import com.example.ui.components.StudioActionPill
import com.example.ui.components.StudioHairlineDivider
import com.example.ui.components.StudioSelectChip
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.StudioTextStyles
import com.example.ui.util.formatTimecode
import kotlin.math.roundToInt

/**
 * Compact Obsidian contextual inspector tray sliding smoothly above the 64.dp bottom action rail.
 */
@Composable
fun EditorToolInspectorTray(
    activeTray: EditorToolTray,
    timeline: TimelineState,
    selectedClip: TimelineClip?,
    isSelectedTrackLocked: Boolean,
    selectedClipOrderIndex: Int,
    selectedTrackClipCount: Int,
    adjacentTransition: TimelineTransition?,
    hasVideoTrack: Boolean,
    onDismiss: () -> Unit,
    onUpdateFormat: (AspectRatioPreset, FrameRatePreset) -> Unit,
    onStartVoiceover: () -> Unit,
    onAddTrack: (TrackType) -> Unit,
    onAddSampleClip: () -> Unit,
    onSetClipSpeed: (Long, Float) -> Unit,
    onSetClipGain: (Long, Float) -> Unit,
    onSetClipFades: (Long, Long, Long) -> Unit,
    onReorderClip: (Long, Int) -> Unit,
    onUpdateClipEffects: (Long, Float, Float, Float, ShaderPreset, Float) -> Unit,
    onEditOverlayText: (TimelineClip) -> Unit,
    onUpdateOverlayStyle: (Long, String, OverlayFontFamily, Float, Long, Long, Boolean) -> Unit,
    onResetOverlayTransform: (Long) -> Unit,
    onUpdateOverlayTiming: (Long, Long, Long) -> Unit,
    onEditTransition: (TimelineTransition) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = activeTray != EditorToolTray.NONE &&
        activeTray != EditorToolTray.SPEED &&
        activeTray != EditorToolTray.VOLUME &&
        activeTray != EditorToolTray.ADJUST &&
        activeTray != EditorToolTray.MASK &&
        activeTray != EditorToolTray.GRAPHS &&
        activeTray != EditorToolTray.TEXT_STYLE &&
        activeTray != EditorToolTray.EFFECTS &&
        activeTray != EditorToolTray.TRANSITIONS
    val colors = FrameFlowThemeTokens.colors

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(animationSpec = tween(200), initialOffsetY = { it / 2 }) +
            fadeIn(animationSpec = tween(180)),
        exit = slideOutVertically(animationSpec = tween(160), targetOffsetY = { it / 2 }) +
            fadeOut(animationSpec = tween(140)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.obsidian)
                .testTag("editor_tool_tray"),
        ) {
            StudioHairlineDivider(modifier = Modifier.fillMaxWidth())

            val trayTitle = when (activeTray) {
                EditorToolTray.AUDIO -> stringResource(R.string.rail_audio)
                EditorToolTray.CANVAS -> stringResource(R.string.rail_canvas)
                EditorToolTray.SPEED -> stringResource(R.string.rail_speed)
                EditorToolTray.VOLUME -> stringResource(R.string.rail_volume)
                EditorToolTray.TRANSFORM -> stringResource(R.string.rail_transform)
                EditorToolTray.ADJUST -> stringResource(R.string.rail_adjust)
                EditorToolTray.MASK -> stringResource(R.string.rail_mask)
                EditorToolTray.GRAPHS -> stringResource(R.string.sheet_title_graphs)
                EditorToolTray.EFFECTS -> stringResource(R.string.rail_effects)
                EditorToolTray.FILTERS -> stringResource(R.string.rail_filters)
                EditorToolTray.ANIMATION -> stringResource(R.string.rail_animation)
                EditorToolTray.TEXT_STYLE -> stringResource(R.string.sheet_title_text)
                EditorToolTray.TRANSITIONS -> stringResource(R.string.sheet_title_transitions)
                EditorToolTray.NONE -> ""
            }

            // Slim tray header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = trayTitle.uppercase(),
                        style = StudioTextStyles.SectionHeader,
                        color = colors.textPrimary,
                    )
                    if (selectedClip != null && activeTray != EditorToolTray.AUDIO && activeTray != EditorToolTray.CANVAS) {
                        Text(
                            text = selectedClip.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_tool_tray_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.action_close),
                        tint = colors.cyan,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Tray body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 168.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (activeTray) {
                    EditorToolTray.TEXT_STYLE,
                    EditorToolTray.TRANSITIONS -> Unit
                    EditorToolTray.AUDIO -> {
                        AudioToolsContent(
                            hasVideoTrack = hasVideoTrack,
                            onStartVoiceover = onStartVoiceover,
                            onAddTrack = onAddTrack,
                            onAddSampleClip = onAddSampleClip,
                        )
                    }

                    EditorToolTray.CANVAS -> {
                        CanvasFormatContent(
                            aspectRatio = timeline.project.aspectRatio,
                            targetFps = timeline.project.targetFps,
                            onUpdateFormat = onUpdateFormat,
                        )
                    }

                    EditorToolTray.SPEED -> {
                        if (selectedClip == null) {
                            EmptyClipSelectionHint()
                        } else {
                            SpeedTrayContent(
                                clip = selectedClip,
                                enabled = !isSelectedTrackLocked,
                                onSetClipSpeed = onSetClipSpeed,
                            )
                        }
                    }

                    EditorToolTray.VOLUME -> {
                        if (selectedClip == null) {
                            EmptyClipSelectionHint()
                        } else {
                            VolumeTrayContent(
                                clip = selectedClip,
                                enabled = !isSelectedTrackLocked,
                                onSetClipGain = onSetClipGain,
                                onSetClipFades = onSetClipFades,
                            )
                        }
                    }

                    EditorToolTray.TRANSFORM -> {
                        if (selectedClip == null) {
                            EmptyClipSelectionHint()
                        } else if (selectedClip.isVisualOverlay) {
                            OverlayTransformTrayContent(
                                clip = selectedClip,
                                enabled = !isSelectedTrackLocked,
                                onEditOverlayText = { onEditOverlayText(selectedClip) },
                                onResetTransform = { onResetOverlayTransform(selectedClip.id) },
                                onUpdateOverlayStyle = onUpdateOverlayStyle,
                                onUpdateOverlayTiming = onUpdateOverlayTiming,
                            )
                        } else {
                            MediaArrangeTrayContent(
                                clip = selectedClip,
                                orderIndex = selectedClipOrderIndex,
                                trackClipCount = selectedTrackClipCount,
                                enabled = !isSelectedTrackLocked,
                                onReorderClip = onReorderClip,
                            )
                        }
                    }

                    EditorToolTray.ADJUST -> {
                        if (selectedClip == null) {
                            EmptyClipSelectionHint()
                        } else {
                            AdjustColorTrayContent(
                                clip = selectedClip,
                                enabled = !isSelectedTrackLocked,
                                onUpdateClipEffects = onUpdateClipEffects,
                            )
                        }
                    }

                    EditorToolTray.EFFECTS, EditorToolTray.FILTERS -> {
                        if (selectedClip == null) {
                            EmptyClipSelectionHint()
                        } else {
                            EffectsShaderTrayContent(
                                clip = selectedClip,
                                enabled = !isSelectedTrackLocked,
                                onUpdateClipEffects = onUpdateClipEffects,
                            )
                        }
                    }

                    EditorToolTray.ANIMATION -> {
                        if (selectedClip == null) {
                            EmptyClipSelectionHint()
                        } else if (selectedClip.isVisualOverlay) {
                            OverlayTimingControls(
                                clip = selectedClip,
                                enabled = !isSelectedTrackLocked,
                                onUpdateOverlayTiming = onUpdateOverlayTiming,
                            )
                        } else if (adjacentTransition != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${adjacentTransition.type.label} · ${adjacentTransition.durationMs}ms",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                                StudioActionPill(
                                    onClick = { onEditTransition(adjacentTransition) },
                                    containerColor = colors.charcoalElevated,
                                    contentColor = colors.cyan,
                                    border = BorderStroke(0.75.dp, colors.cyan.copy(alpha = 0.45f)),
                                    horizontalPadding = 12.dp,
                                    minHeight = 36.dp,
                                ) {
                                    Text("Edit Transition", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        } else {
                            Text(
                                text = "Add a second clip on this track to configure transitions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textTertiary,
                            )
                        }
                    }

                    EditorToolTray.NONE,
                    EditorToolTray.MASK,
                    EditorToolTray.GRAPHS -> Unit
                }
            }
        }
    }
}

@Composable
private fun EmptyClipSelectionHint() {
    Text(
        text = stringResource(R.string.editor_no_clip_selected_hint),
        style = MaterialTheme.typography.bodySmall,
        color = FrameFlowThemeTokens.colors.textTertiary,
        modifier = Modifier.padding(vertical = 6.dp),
    )
}

@Composable
private fun AudioToolsContent(
    hasVideoTrack: Boolean,
    onStartVoiceover: () -> Unit,
    onAddTrack: (TrackType) -> Unit,
    onAddSampleClip: () -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StudioActionPill(
            onClick = onStartVoiceover,
            containerColor = colors.audioContainer,
            contentColor = colors.audioAccent,
            border = BorderStroke(0.75.dp, colors.audioAccent.copy(alpha = 0.45f)),
            horizontalPadding = 14.dp,
            minHeight = 36.dp,
            modifier = Modifier.testTag("record_voiceover_button"),
        ) {
            Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.action_voiceover), style = MaterialTheme.typography.labelMedium)
        }

        StudioActionPill(
            onClick = { onAddTrack(TrackType.AUDIO) },
            containerColor = colors.charcoal,
            contentColor = colors.textPrimary,
            border = BorderStroke(0.75.dp, colors.hairline),
            horizontalPadding = 12.dp,
            minHeight = 36.dp,
            modifier = Modifier.testTag("add_audio_track_button"),
        ) {
            Icon(Icons.Outlined.Audiotrack, contentDescription = null, modifier = Modifier.size(15.dp))
            Text(stringResource(R.string.action_add_audio_track), style = MaterialTheme.typography.labelMedium)
        }

        StudioActionPill(
            onClick = { onAddTrack(TrackType.VIDEO) },
            containerColor = colors.charcoal,
            contentColor = colors.textPrimary,
            border = BorderStroke(0.75.dp, colors.hairline),
            horizontalPadding = 12.dp,
            minHeight = 36.dp,
            modifier = Modifier.testTag("add_video_track_button"),
        ) {
            Icon(Icons.Outlined.Movie, contentDescription = null, modifier = Modifier.size(15.dp))
            Text(stringResource(R.string.action_add_video_track), style = MaterialTheme.typography.labelMedium)
        }

        StudioActionPill(
            onClick = { onAddTrack(TrackType.OVERLAY) },
            containerColor = colors.charcoal,
            contentColor = colors.textPrimary,
            border = BorderStroke(0.75.dp, colors.hairline),
            horizontalPadding = 12.dp,
            minHeight = 36.dp,
            modifier = Modifier.testTag("add_overlay_track_button"),
        ) {
            Icon(Icons.Outlined.Layers, contentDescription = null, modifier = Modifier.size(15.dp))
            Text(stringResource(R.string.action_add_overlay_track), style = MaterialTheme.typography.labelMedium)
        }

        if (hasVideoTrack) {
            StudioActionPill(
                onClick = onAddSampleClip,
                containerColor = colors.charcoal,
                contentColor = colors.textSecondary,
                border = BorderStroke(0.75.dp, colors.hairline),
                horizontalPadding = 12.dp,
                minHeight = 36.dp,
                modifier = Modifier.testTag("add_sample_clip_button"),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Text(stringResource(R.string.action_add_sample_clip), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun CanvasFormatContent(
    aspectRatio: AspectRatioPreset,
    targetFps: FrameRatePreset,
    onUpdateFormat: (AspectRatioPreset, FrameRatePreset) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AspectRatioPreset.entries.forEach { preset ->
                StudioSelectChip(
                    label = preset.ratioLabel,
                    selected = preset == aspectRatio,
                    onClick = { onUpdateFormat(preset, targetFps) },
                    modifier = Modifier.testTag("canvas_ratio_${preset.name}"),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FrameRatePreset.entries.forEach { fps ->
                StudioSelectChip(
                    label = fps.label,
                    selected = fps == targetFps,
                    onClick = { onUpdateFormat(aspectRatio, fps) },
                    modifier = Modifier.testTag("canvas_fps_${fps.fps}"),
                )
            }
        }
    }
}

@Composable
private fun SpeedTrayContent(
    clip: TimelineClip,
    enabled: Boolean,
    onSetClipSpeed: (Long, Float) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimelineReducer.SPEED_PRESETS.forEach { preset ->
            StudioSelectChip(
                label = if (preset == 1.0f) "1x" else "${preset}x",
                selected = clip.speed == preset,
                onClick = { if (enabled) onSetClipSpeed(clip.id, preset) },
                modifier = Modifier.testTag("speed_preset_$preset"),
            )
        }
    }
}

@Composable
private fun VolumeTrayContent(
    clip: TimelineClip,
    enabled: Boolean,
    onSetClipGain: (Long, Float) -> Unit,
    onSetClipFades: (Long, Long, Long) -> Unit,
) {
    var sliderGain by remember(clip.id, clip.volume) { mutableFloatStateOf(clip.volume) }
    val colors = FrameFlowThemeTokens.colors

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CompactSliderRow(
            label = "Gain ${(sliderGain * 100f).roundToInt()}%",
            value = sliderGain,
            valueRange = 0f..2f,
            enabled = enabled,
            onValueChange = { sliderGain = it },
            onValueChangeFinished = { onSetClipGain(clip.id, sliderGain) },
            testTag = "clip_gain_slider",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Fade In", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
            TimelineReducer.FADE_PRESETS_MS.forEach { presetMs ->
                StudioSelectChip(
                    label = if (presetMs == 0L) "Off" else "${presetMs / 1000f}s",
                    selected = clip.fadeInMs == presetMs,
                    onClick = { if (enabled) onSetClipFades(clip.id, presetMs, clip.fadeOutMs) },
                    modifier = Modifier.testTag("fade_in_$presetMs"),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text("Fade Out", style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
            TimelineReducer.FADE_PRESETS_MS.forEach { presetMs ->
                StudioSelectChip(
                    label = if (presetMs == 0L) "Off" else "${presetMs / 1000f}s",
                    selected = clip.fadeOutMs == presetMs,
                    onClick = { if (enabled) onSetClipFades(clip.id, clip.fadeInMs, presetMs) },
                    modifier = Modifier.testTag("fade_out_$presetMs"),
                )
            }
        }
    }
}

@Composable
private fun MediaArrangeTrayContent(
    clip: TimelineClip,
    orderIndex: Int,
    trackClipCount: Int,
    enabled: Boolean,
    onReorderClip: (Long, Int) -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StudioActionPill(
            onClick = { onReorderClip(clip.id, orderIndex - 1) },
            enabled = enabled && orderIndex > 0,
            containerColor = colors.charcoal,
            contentColor = colors.textPrimary,
            border = BorderStroke(0.75.dp, colors.hairline),
            horizontalPadding = 12.dp,
            minHeight = 36.dp,
            modifier = Modifier.testTag("move_clip_left_button"),
        ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = null, modifier = Modifier.size(16.dp))
            Text("Move Left", style = MaterialTheme.typography.labelMedium)
        }

        StudioActionPill(
            onClick = { onReorderClip(clip.id, orderIndex + 1) },
            enabled = enabled && orderIndex in 0 until (trackClipCount - 1),
            containerColor = colors.charcoal,
            contentColor = colors.textPrimary,
            border = BorderStroke(0.75.dp, colors.hairline),
            horizontalPadding = 12.dp,
            minHeight = 36.dp,
            modifier = Modifier.testTag("move_clip_right_button"),
        ) {
            Text("Move Right", style = MaterialTheme.typography.labelMedium)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun AdjustColorTrayContent(
    clip: TimelineClip,
    enabled: Boolean,
    onUpdateClipEffects: (Long, Float, Float, Float, ShaderPreset, Float) -> Unit,
) {
    var brightness by remember(clip.id, clip.brightness) { mutableFloatStateOf(clip.brightness) }
    var contrast by remember(clip.id, clip.contrast) { mutableFloatStateOf(clip.contrast) }
    var saturation by remember(clip.id, clip.saturation) { mutableFloatStateOf(clip.saturation) }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        CompactSliderRow(
            label = "Bright ${(brightness * 100f).roundToInt()}%",
            value = brightness,
            valueRange = -0.5f..0.5f,
            enabled = enabled,
            onValueChange = { brightness = it },
            onValueChangeFinished = {
                onUpdateClipEffects(clip.id, brightness, contrast, saturation, clip.shaderPreset, clip.shaderIntensity)
            },
            testTag = "brightness_slider",
        )
        CompactSliderRow(
            label = "Contrast ${(contrast * 100f).roundToInt()}%",
            value = contrast,
            valueRange = -0.5f..0.5f,
            enabled = enabled,
            onValueChange = { contrast = it },
            onValueChangeFinished = {
                onUpdateClipEffects(clip.id, brightness, contrast, saturation, clip.shaderPreset, clip.shaderIntensity)
            },
            testTag = "contrast_slider",
        )
        CompactSliderRow(
            label = "Sat ${saturation.roundToInt()}",
            value = saturation,
            valueRange = -100f..100f,
            enabled = enabled,
            onValueChange = { saturation = it },
            onValueChangeFinished = {
                onUpdateClipEffects(clip.id, brightness, contrast, saturation, clip.shaderPreset, clip.shaderIntensity)
            },
            testTag = "saturation_slider",
        )
    }
}

@Composable
private fun EffectsShaderTrayContent(
    clip: TimelineClip,
    enabled: Boolean,
    onUpdateClipEffects: (Long, Float, Float, Float, ShaderPreset, Float) -> Unit,
) {
    var intensity by remember(clip.id, clip.shaderIntensity) { mutableFloatStateOf(clip.shaderIntensity) }
    val colors = FrameFlowThemeTokens.colors

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShaderPreset.entries.forEach { preset ->
                StudioSelectChip(
                    label = preset.label,
                    selected = clip.shaderPreset == preset,
                    onClick = {
                        if (enabled) {
                            onUpdateClipEffects(clip.id, clip.brightness, clip.contrast, clip.saturation, preset, intensity)
                        }
                    },
                    modifier = Modifier.testTag("shader_preset_${preset.name}"),
                )
            }
            if (clip.hasColorOrShaderEffects) {
                StudioActionPill(
                    onClick = {
                        intensity = 0.75f
                        onUpdateClipEffects(clip.id, 0f, 0f, 0f, ShaderPreset.NONE, 0.75f)
                    },
                    enabled = enabled,
                    containerColor = colors.charcoal,
                    contentColor = colors.textSecondary,
                    border = BorderStroke(0.75.dp, colors.hairline),
                    horizontalPadding = 12.dp,
                    minHeight = 34.dp,
                    modifier = Modifier.testTag("reset_clip_fx_button"),
                ) {
                    Text(stringResource(R.string.action_reset_fx), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (clip.shaderPreset != ShaderPreset.NONE) {
            CompactSliderRow(
                label = "Mix ${(intensity * 100f).roundToInt()}%",
                value = intensity,
                valueRange = 0f..1f,
                enabled = enabled,
                onValueChange = { intensity = it },
                onValueChangeFinished = {
                    onUpdateClipEffects(clip.id, clip.brightness, clip.contrast, clip.saturation, clip.shaderPreset, intensity)
                },
                testTag = "shader_intensity_slider",
            )
        }
    }
}

@Composable
private fun OverlayTransformTrayContent(
    clip: TimelineClip,
    enabled: Boolean,
    onEditOverlayText: () -> Unit,
    onResetTransform: () -> Unit,
    onUpdateOverlayStyle: (Long, String, OverlayFontFamily, Float, Long, Long, Boolean) -> Unit,
    onUpdateOverlayTiming: (Long, Long, Long) -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StudioActionPill(
                onClick = onResetTransform,
                enabled = enabled,
                containerColor = colors.charcoal,
                contentColor = colors.cyan,
                border = BorderStroke(0.75.dp, colors.hairline),
                horizontalPadding = 10.dp,
                minHeight = 34.dp,
                modifier = Modifier.testTag("reset_overlay_transform_button"),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                Text("${(clip.overlayScale * 100f).roundToInt()}% · ${clip.overlayRotationDeg.roundToInt()}°", style = StudioTextStyles.BadgeMetric)
            }

            if (clip.clipKind == ClipKind.TEXT_OVERLAY) {
                StudioActionPill(
                    onClick = onEditOverlayText,
                    enabled = enabled,
                    containerColor = colors.charcoal,
                    contentColor = colors.textPrimary,
                    border = BorderStroke(0.75.dp, colors.hairline),
                    horizontalPadding = 10.dp,
                    minHeight = 34.dp,
                    modifier = Modifier.testTag("edit_overlay_text_button"),
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text("Edit Text", style = MaterialTheme.typography.labelSmall)
                }

                OverlayFontFamily.entries.forEach { font ->
                    StudioSelectChip(
                        label = font.label,
                        selected = clip.overlayFontFamily == font,
                        onClick = {
                            if (enabled) {
                                onUpdateOverlayStyle(
                                    clip.id, clip.overlayText, font, clip.overlayFontSizeSp,
                                    clip.overlayTextColorArgb, clip.overlayBgColorArgb, clip.overlayBgPillEnabled,
                                )
                            }
                        },
                        modifier = Modifier.testTag("overlay_font_${font.name}"),
                    )
                }

                StudioSelectChip(
                    label = "Pill BG",
                    selected = clip.overlayBgPillEnabled,
                    onClick = {
                        if (enabled) {
                            onUpdateOverlayStyle(
                                clip.id, clip.overlayText, clip.overlayFontFamily, clip.overlayFontSizeSp,
                                clip.overlayTextColorArgb, clip.overlayBgColorArgb, !clip.overlayBgPillEnabled,
                            )
                        }
                    },
                    modifier = Modifier.testTag("overlay_pill_toggle_chip"),
                )
            }
        }

        if (clip.clipKind == ClipKind.TEXT_OVERLAY) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TimelineReducer.OVERLAY_TEXT_COLOR_PRESETS.forEachIndexed { idx, argb ->
                    TrayColorSwatch(
                        argb = argb,
                        selected = clip.overlayTextColorArgb == argb,
                        enabled = enabled,
                        contentDescription = "Text color $idx",
                        onClick = {
                            onUpdateOverlayStyle(
                                clip.id, clip.overlayText, clip.overlayFontFamily, clip.overlayFontSizeSp,
                                argb, clip.overlayBgColorArgb, clip.overlayBgPillEnabled,
                            )
                        },
                        modifier = Modifier.testTag("overlay_text_color_$idx"),
                    )
                }
            }
        }

        OverlayTimingControls(
            clip = clip,
            enabled = enabled,
            onUpdateOverlayTiming = onUpdateOverlayTiming,
        )
    }
}

@Composable
private fun OverlayTimingControls(
    clip: TimelineClip,
    enabled: Boolean,
    onUpdateOverlayTiming: (Long, Long, Long) -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("In ${formatTimecode(clip.startTimeMs)}", style = StudioTextStyles.BadgeMetric, color = colors.textSecondary)
        IconButton(
            onClick = { onUpdateOverlayTiming(clip.id, (clip.startTimeMs - 500L).coerceAtLeast(0L), clip.endTimeMs) },
            enabled = enabled && clip.startTimeMs > 0L,
        ) {
            Icon(Icons.Rounded.Remove, contentDescription = "Start earlier", tint = colors.cyan, modifier = Modifier.size(16.dp))
        }
        IconButton(
            onClick = {
                val maxStart = (clip.endTimeMs - TimelineReducer.MIN_CLIP_DURATION_MS).coerceAtLeast(0L)
                onUpdateOverlayTiming(clip.id, (clip.startTimeMs + 500L).coerceAtMost(maxStart), clip.endTimeMs)
            },
            enabled = enabled && clip.durationMs > TimelineReducer.MIN_CLIP_DURATION_MS,
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Start later", tint = colors.cyan, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text("Out ${formatTimecode(clip.endTimeMs)}", style = StudioTextStyles.BadgeMetric, color = colors.textSecondary)
        IconButton(
            onClick = {
                val minEnd = clip.startTimeMs + TimelineReducer.MIN_CLIP_DURATION_MS
                onUpdateOverlayTiming(clip.id, clip.startTimeMs, (clip.endTimeMs - 500L).coerceAtLeast(minEnd))
            },
            enabled = enabled && clip.durationMs > TimelineReducer.MIN_CLIP_DURATION_MS,
        ) {
            Icon(Icons.Rounded.Remove, contentDescription = "End earlier", tint = colors.cyan, modifier = Modifier.size(16.dp))
        }
        IconButton(
            onClick = { onUpdateOverlayTiming(clip.id, clip.startTimeMs, clip.endTimeMs + 500L) },
            enabled = enabled,
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "End later", tint = colors.cyan, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    testTag: String,
) {
    val colors = FrameFlowThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = StudioTextStyles.BadgeMetric,
            color = colors.textSecondary,
            modifier = Modifier.width(74.dp),
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            enabled = enabled,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = colors.cyan,
                activeTrackColor = colors.cyan,
                inactiveTrackColor = colors.charcoalElevated,
            ),
            modifier = Modifier
                .weight(1f)
                .testTag(testTag),
        )
    }
}

@Composable
private fun TrayColorSwatch(
    argb: Long,
    selected: Boolean,
    enabled: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(22.dp)
            .clip(CircleShape)
            .background(Color(argb))
            .border(
                width = if (selected) 2.dp else 0.75.dp,
                color = if (selected) colors.cyan else colors.hairlineStrong,
                shape = CircleShape,
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
    )
}
