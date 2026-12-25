package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.mutableIntStateOf
import com.example.R
import com.example.domain.model.ClipKind
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.ShaderPreset
import com.example.domain.model.TimelineClip
import com.example.domain.model.TrackType
import com.example.domain.timeline.TimelineReducer
import com.example.ui.util.formatTimecode
import kotlin.math.roundToInt

@Composable
fun EditorTransportBar(
    playheadMs: Long,
    totalDurationMs: Long,
    isPlaying: Boolean,
    snapEnabled: Boolean,
    zoomScale: Float,
    onTogglePlayPause: () -> Unit,
    onStepFrame: (Int) -> Unit,
    onToggleSnap: () -> Unit,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatTimecode(playheadMs),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "of ${formatTimecode(totalDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = { onStepFrame(-1) },
                        modifier = Modifier.testTag("step_back_frame_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "Previous frame",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    FilledIconButton(
                        onClick = onTogglePlayPause,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("play_pause_button"),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                        )
                    }

                    IconButton(
                        onClick = { onStepFrame(1) },
                        modifier = Modifier.testTag("step_forward_frame_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Next frame",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onToggleSnap,
                        modifier = Modifier.testTag("snap_toggle_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = if (snapEnabled) "Disable playhead snap" else "Enable playhead snap",
                            tint = if (snapEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }

                    IconButton(
                        onClick = { onZoomChange((zoomScale * 0.75f).coerceIn(0.45f, 4.0f)) },
                        modifier = Modifier.testTag("zoom_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ZoomOut,
                            contentDescription = "Zoom out timeline",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    IconButton(
                        onClick = { onZoomChange((zoomScale * 1.3f).coerceIn(0.45f, 4.0f)) },
                        modifier = Modifier.testTag("zoom_in_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ZoomIn,
                            contentDescription = "Zoom in timeline",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
fun EditorActionDock(
    selectedClip: TimelineClip?,
    isSelectedTrackLocked: Boolean,
    selectedClipOrderIndex: Int,
    selectedTrackClipCount: Int,
    playheadMs: Long,
    mediaBinCount: Int,
    hasVideoTrack: Boolean,
    isRecordingVoiceover: Boolean,
    recordingDurationMs: Long,
    recordingAmplitude: Float,
    onSplitClip: (clipId: Long) -> Unit,
    onDeleteClip: (clipId: Long) -> Unit,
    onReorderClip: (clipId: Long, toIndex: Int) -> Unit,
    onSetClipSpeed: (clipId: Long, speed: Float) -> Unit,
    onSetClipGain: (clipId: Long, gain: Float) -> Unit,
    onSetClipFades: (clipId: Long, fadeInMs: Long, fadeOutMs: Long) -> Unit,
    onUpdateClipEffects: (
        clipId: Long,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        shaderPreset: ShaderPreset,
        shaderIntensity: Float,
    ) -> Unit = { _, _, _, _, _, _ -> },
    onEditOverlayText: (TimelineClip) -> Unit,
    onUpdateOverlayStyle: (
        clipId: Long,
        text: String,
        fontFamily: OverlayFontFamily,
        fontSizeSp: Float,
        textColorArgb: Long,
        bgColorArgb: Long,
        bgPillEnabled: Boolean,
    ) -> Unit,
    onResetOverlayTransform: (clipId: Long) -> Unit,
    onUpdateOverlayTiming: (clipId: Long, newStartTimeMs: Long, newEndTimeMs: Long) -> Unit,
    onDeselectClip: () -> Unit,
    onOpenMediaBin: () -> Unit,
    onOpenAddTextOverlay: () -> Unit,
    onPickPipOverlay: () -> Unit,
    onStartVoiceover: () -> Unit,
    onStopVoiceover: () -> Unit,
    onCancelVoiceover: () -> Unit,
    onAddSampleClip: () -> Unit,
    onAddTrack: (TrackType) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when {
                isRecordingVoiceover -> {
                    VoiceoverRecordingBar(
                        durationMs = recordingDurationMs,
                        amplitude = recordingAmplitude,
                        onStopAndInsert = onStopVoiceover,
                        onCancel = onCancelVoiceover,
                    )
                }

                selectedClip != null -> {
                    SelectedClipInspectorDock(
                        clip = selectedClip,
                        isLocked = isSelectedTrackLocked,
                        orderIndex = selectedClipOrderIndex,
                        trackClipCount = selectedTrackClipCount,
                        playheadMs = playheadMs,
                        onSplitClip = onSplitClip,
                        onDeleteClip = onDeleteClip,
                        onReorderClip = onReorderClip,
                        onSetClipSpeed = onSetClipSpeed,
                        onSetClipGain = onSetClipGain,
                        onSetClipFades = onSetClipFades,
                        onUpdateClipEffects = onUpdateClipEffects,
                        onEditOverlayText = onEditOverlayText,
                        onUpdateOverlayStyle = onUpdateOverlayStyle,
                        onResetOverlayTransform = onResetOverlayTransform,
                        onUpdateOverlayTiming = onUpdateOverlayTiming,
                        onDeselectClip = onDeselectClip,
                    )
                }

                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            onClick = onOpenMediaBin,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("open_media_bin_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PermMedia,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("${stringResource(R.string.action_open_media_bin)} ($mediaBinCount)")
                        }

                        FilledTonalButton(
                            onClick = onOpenAddTextOverlay,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.testTag("add_text_overlay_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Title,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_add_text_overlay))
                        }

                        FilledTonalButton(
                            onClick = onPickPipOverlay,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.testTag("add_pip_overlay_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_add_pip_overlay))
                        }

                        FilledTonalButton(
                            onClick = onStartVoiceover,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.testTag("record_voiceover_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_voiceover))
                        }

                        OutlinedButton(
                            onClick = { onAddTrack(TrackType.VIDEO) },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("add_video_track_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_add_video_track))
                        }

                        OutlinedButton(
                            onClick = { onAddTrack(TrackType.OVERLAY) },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("add_overlay_track_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Layers,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_add_overlay_track))
                        }

                        OutlinedButton(
                            onClick = { onAddTrack(TrackType.AUDIO) },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("add_audio_track_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Audiotrack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_add_audio_track))
                        }

                        if (hasVideoTrack) {
                            OutlinedButton(
                                onClick = onAddSampleClip,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.testTag("add_sample_clip_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.action_add_sample_clip))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceoverRecordingBar(
    durationMs: Long,
    amplitude: Float,
    onStopAndInsert: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error),
                )
                Text(
                    text = "Recording Voiceover · ${formatTimecode(durationMs)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("cancel_voiceover_button"),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                FilledTonalButton(
                    onClick = onStopAndInsert,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("stop_voiceover_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_stop_insert))
                }
            }
        }

        LinearProgressIndicator(
            progress = { amplitude.coerceIn(0.05f, 1f) },
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
        )
    }
}

@Composable
private fun SelectedClipInspectorDock(
    clip: TimelineClip,
    isLocked: Boolean,
    orderIndex: Int,
    trackClipCount: Int,
    playheadMs: Long,
    onSplitClip: (clipId: Long) -> Unit,
    onDeleteClip: (clipId: Long) -> Unit,
    onReorderClip: (clipId: Long, toIndex: Int) -> Unit,
    onSetClipSpeed: (clipId: Long, speed: Float) -> Unit,
    onSetClipGain: (clipId: Long, gain: Float) -> Unit,
    onSetClipFades: (clipId: Long, fadeInMs: Long, fadeOutMs: Long) -> Unit,
    onUpdateClipEffects: (
        clipId: Long,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        shaderPreset: ShaderPreset,
        shaderIntensity: Float,
    ) -> Unit,
    onEditOverlayText: (TimelineClip) -> Unit,
    onUpdateOverlayStyle: (
        clipId: Long,
        text: String,
        fontFamily: OverlayFontFamily,
        fontSizeSp: Float,
        textColorArgb: Long,
        bgColorArgb: Long,
        bgPillEnabled: Boolean,
    ) -> Unit,
    onResetOverlayTransform: (clipId: Long) -> Unit,
    onUpdateOverlayTiming: (clipId: Long, newStartTimeMs: Long, newEndTimeMs: Long) -> Unit,
    onDeselectClip: () -> Unit,
) {
    val canSplit = !isLocked && playheadMs in
        (clip.startTimeMs + TimelineReducer.MIN_CLIP_DURATION_MS)..
        (clip.endTimeMs - TimelineReducer.MIN_CLIP_DURATION_MS)

    var sliderGain by remember(clip.id, clip.volume) {
        mutableFloatStateOf(clip.volume)
    }
    var mediaInspectorTab by remember(clip.id) { mutableIntStateOf(0) } // 0 = Trim/Audio, 1 = Color & FX

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isLocked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Track locked",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = "${clip.displayName} · ${formatTimecode(clip.durationMs)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (clip.isVisualOverlay) {
                    Text(
                        text = "${(clip.overlayScale * 100f).roundToInt()}% · ${clip.overlayRotationDeg.roundToInt()}°",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                    IconButton(
                        onClick = { onResetOverlayTransform(clip.id) },
                        enabled = !isLocked,
                        modifier = Modifier.testTag("reset_overlay_transform_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.action_reset_transform),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    FilterChip(
                        selected = mediaInspectorTab == 0,
                        onClick = { mediaInspectorTab = 0 },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        },
                        label = {
                            Text(text = "Audio", style = MaterialTheme.typography.labelSmall)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag("inspector_tab_audio"),
                    )

                    FilterChip(
                        selected = mediaInspectorTab == 1,
                        onClick = { mediaInspectorTab = 1 },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        },
                        label = {
                            Text(text = "Color & FX", style = MaterialTheme.typography.labelSmall)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("inspector_tab_fx"),
                    )
                }

                IconButton(
                    onClick = onDeselectClip,
                    modifier = Modifier.testTag("deselect_clip_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Deselect clip",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (clip.isVisualOverlay) {
            OverlayInspectorControls(
                clip = clip,
                isLocked = isLocked,
                onEditOverlayText = { onEditOverlayText(clip) },
                onUpdateOverlayStyle = onUpdateOverlayStyle,
                onUpdateOverlayTiming = onUpdateOverlayTiming,
            )
        } else if (mediaInspectorTab == 1) {
            ClipEffectsInspectorControls(
                clip = clip,
                isLocked = isLocked,
                onUpdateClipEffects = onUpdateClipEffects,
            )
        } else {
            // Speed presets + Per-Clip Gain Slider + Quick Fade In / Fade Out Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Speed",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 4.dp),
                )
                TimelineReducer.SPEED_PRESETS.forEach { preset ->
                    val isCurrent = clip.speed == preset
                    FilterChip(
                        selected = isCurrent,
                        enabled = !isLocked,
                        onClick = { onSetClipSpeed(clip.id, preset) },
                        label = {
                            Text(
                                text = if (preset == 1.0f) "1x" else "${preset}x",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("speed_preset_$preset"),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Clip gain",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Gain ${(sliderGain * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(64.dp),
                )
                Slider(
                    value = sliderGain,
                    onValueChange = { sliderGain = it },
                    onValueChangeFinished = { onSetClipGain(clip.id, sliderGain) },
                    enabled = !isLocked,
                    valueRange = 0f..2f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("clip_gain_slider"),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Fade In",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TimelineReducer.FADE_PRESETS_MS.forEach { presetMs ->
                    FilterChip(
                        selected = clip.fadeInMs == presetMs,
                        enabled = !isLocked,
                        onClick = { onSetClipFades(clip.id, presetMs, clip.fadeOutMs) },
                        label = {
                            Text(
                                text = if (presetMs == 0L) "Off" else "${presetMs / 1000f}s",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        modifier = Modifier.testTag("fade_in_$presetMs"),
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = "Fade Out",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TimelineReducer.FADE_PRESETS_MS.forEach { presetMs ->
                    FilterChip(
                        selected = clip.fadeOutMs == presetMs,
                        enabled = !isLocked,
                        onClick = { onSetClipFades(clip.id, clip.fadeInMs, presetMs) },
                        label = {
                            Text(
                                text = if (presetMs == 0L) "Off" else "${presetMs / 1000f}s",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        modifier = Modifier.testTag("fade_out_$presetMs"),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = { onSplitClip(clip.id) },
                enabled = canSplit,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.testTag("split_clip_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCut,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Split")
            }

            if (!clip.isVisualOverlay) {
                OutlinedButton(
                    onClick = { onReorderClip(clip.id, orderIndex - 1) },
                    enabled = !isLocked && orderIndex > 0,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("move_clip_left_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text("Move Left")
                }

                OutlinedButton(
                    onClick = { onReorderClip(clip.id, orderIndex + 1) },
                    enabled = !isLocked && orderIndex in 0 until (trackClipCount - 1),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("move_clip_right_button"),
                ) {
                    Text("Move Right")
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            OutlinedButton(
                onClick = { onDeleteClip(clip.id) },
                enabled = !isLocked,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier.testTag("delete_clip_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.action_delete))
            }
        }
    }
}

@Composable
private fun OverlayInspectorControls(
    clip: TimelineClip,
    isLocked: Boolean,
    onEditOverlayText: () -> Unit,
    onUpdateOverlayStyle: (
        clipId: Long,
        text: String,
        fontFamily: OverlayFontFamily,
        fontSizeSp: Float,
        textColorArgb: Long,
        bgColorArgb: Long,
        bgPillEnabled: Boolean,
    ) -> Unit,
    onUpdateOverlayTiming: (clipId: Long, newStartTimeMs: Long, newEndTimeMs: Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (clip.clipKind == ClipKind.TEXT_OVERLAY) {
            var sliderFontSize by remember(clip.id, clip.overlayFontSizeSp) {
                mutableFloatStateOf(clip.overlayFontSizeSp)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onEditOverlayText,
                    enabled = !isLocked,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    modifier = Modifier.testTag("edit_overlay_text_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit Text")
                }

                OverlayFontFamily.entries.forEach { font ->
                    FilterChip(
                        selected = clip.overlayFontFamily == font,
                        enabled = !isLocked,
                        onClick = {
                            onUpdateOverlayStyle(
                                clip.id,
                                clip.overlayText,
                                font,
                                clip.overlayFontSizeSp,
                                clip.overlayTextColorArgb,
                                clip.overlayBgColorArgb,
                                clip.overlayBgPillEnabled,
                            )
                        },
                        label = {
                            Text(
                                text = font.label,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        modifier = Modifier.testTag("overlay_font_${font.name}"),
                    )
                }

                FilterChip(
                    selected = clip.overlayBgPillEnabled,
                    enabled = !isLocked,
                    onClick = {
                        onUpdateOverlayStyle(
                            clip.id,
                            clip.overlayText,
                            clip.overlayFontFamily,
                            clip.overlayFontSizeSp,
                            clip.overlayTextColorArgb,
                            clip.overlayBgColorArgb,
                            !clip.overlayBgPillEnabled,
                        )
                    },
                    label = {
                        Text(
                            text = "Pill BG",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    modifier = Modifier.testTag("overlay_pill_toggle_chip"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Size ${sliderFontSize.roundToInt()}sp",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(64.dp),
                )
                Slider(
                    value = sliderFontSize,
                    onValueChange = { sliderFontSize = it },
                    onValueChangeFinished = {
                        onUpdateOverlayStyle(
                            clip.id,
                            clip.overlayText,
                            clip.overlayFontFamily,
                            sliderFontSize,
                            clip.overlayTextColorArgb,
                            clip.overlayBgColorArgb,
                            clip.overlayBgPillEnabled,
                        )
                    },
                    enabled = !isLocked,
                    valueRange = 16f..56f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("overlay_font_size_slider"),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Text",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TimelineReducer.OVERLAY_TEXT_COLOR_PRESETS.forEachIndexed { idx, argb ->
                    OverlayColorSwatch(
                        argb = argb,
                        selected = clip.overlayTextColorArgb == argb,
                        enabled = !isLocked,
                        contentDescription = "Text color $idx",
                        onClick = {
                            onUpdateOverlayStyle(
                                clip.id,
                                clip.overlayText,
                                clip.overlayFontFamily,
                                clip.overlayFontSizeSp,
                                argb,
                                clip.overlayBgColorArgb,
                                clip.overlayBgPillEnabled,
                            )
                        },
                        modifier = Modifier.testTag("overlay_text_color_$idx"),
                    )
                }

                if (clip.overlayBgPillEnabled) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Pill",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TimelineReducer.OVERLAY_BG_COLOR_PRESETS.forEachIndexed { idx, argb ->
                        OverlayColorSwatch(
                            argb = argb,
                            selected = clip.overlayBgColorArgb == argb,
                            enabled = !isLocked,
                            contentDescription = "Pill color $idx",
                            onClick = {
                                onUpdateOverlayStyle(
                                    clip.id,
                                    clip.overlayText,
                                    clip.overlayFontFamily,
                                    clip.overlayFontSizeSp,
                                    clip.overlayTextColorArgb,
                                    argb,
                                    clip.overlayBgPillEnabled,
                                )
                            },
                            modifier = Modifier.testTag("overlay_bg_color_$idx"),
                        )
                    }
                }
            }
        }

        // Start & End timing controls shared by Text and PiP overlays
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Start ${formatTimecode(clip.startTimeMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(
                onClick = {
                    val newStart = (clip.startTimeMs - 500L).coerceAtLeast(0L)
                    onUpdateOverlayTiming(clip.id, newStart, clip.endTimeMs)
                },
                enabled = !isLocked && clip.startTimeMs > 0L,
                modifier = Modifier.testTag("overlay_start_minus_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Decrease overlay start time",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = {
                    val maxStart = (clip.endTimeMs - TimelineReducer.MIN_CLIP_DURATION_MS).coerceAtLeast(0L)
                    val newStart = (clip.startTimeMs + 500L).coerceAtMost(maxStart)
                    onUpdateOverlayTiming(clip.id, newStart, clip.endTimeMs)
                },
                enabled = !isLocked && clip.durationMs > TimelineReducer.MIN_CLIP_DURATION_MS,
                modifier = Modifier.testTag("overlay_start_plus_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Increase overlay start time",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = "End ${formatTimecode(clip.endTimeMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(
                onClick = {
                    val minEnd = clip.startTimeMs + TimelineReducer.MIN_CLIP_DURATION_MS
                    val newEnd = (clip.endTimeMs - 500L).coerceAtLeast(minEnd)
                    onUpdateOverlayTiming(clip.id, clip.startTimeMs, newEnd)
                },
                enabled = !isLocked && clip.durationMs > TimelineReducer.MIN_CLIP_DURATION_MS,
                modifier = Modifier.testTag("overlay_end_minus_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Decrease overlay end time",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = {
                    onUpdateOverlayTiming(clip.id, clip.startTimeMs, clip.endTimeMs + 500L)
                },
                enabled = !isLocked,
                modifier = Modifier.testTag("overlay_end_plus_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Increase overlay end time",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun OverlayColorSwatch(
    argb: Long,
    selected: Boolean,
    enabled: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(26.dp)
            .clip(CircleShape)
            .background(Color(argb))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .then(
                if (enabled) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .semantics { this.contentDescription = contentDescription },
    )
}

@Composable
private fun ClipEffectsInspectorControls(
    clip: TimelineClip,
    isLocked: Boolean,
    onUpdateClipEffects: (
        clipId: Long,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        shaderPreset: ShaderPreset,
        shaderIntensity: Float,
    ) -> Unit,
) {
    var brightness by remember(clip.id, clip.brightness) { mutableFloatStateOf(clip.brightness) }
    var contrast by remember(clip.id, clip.contrast) { mutableFloatStateOf(clip.contrast) }
    var saturation by remember(clip.id, clip.saturation) { mutableFloatStateOf(clip.saturation) }
    var shaderIntensity by remember(clip.id, clip.shaderIntensity) { mutableFloatStateOf(clip.shaderIntensity) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShaderPreset.entries.forEach { preset ->
                FilterChip(
                    selected = clip.shaderPreset == preset,
                    enabled = !isLocked,
                    onClick = {
                        onUpdateClipEffects(
                            clip.id,
                            brightness,
                            contrast,
                            saturation,
                            preset,
                            shaderIntensity,
                        )
                    },
                    label = {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.testTag("shader_preset_${preset.name}"),
                )
            }

            if (clip.hasColorOrShaderEffects) {
                OutlinedButton(
                    onClick = {
                        brightness = 0.0f
                        contrast = 0.0f
                        saturation = 0.0f
                        shaderIntensity = 0.75f
                        onUpdateClipEffects(
                            clip.id,
                            0.0f,
                            0.0f,
                            0.0f,
                            ShaderPreset.NONE,
                            0.75f,
                        )
                    },
                    enabled = !isLocked,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("reset_clip_fx_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_reset_fx),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        if (clip.shaderPreset != ShaderPreset.NONE) {
            EffectSliderRow(
                label = "Shader ${(shaderIntensity * 100f).roundToInt()}%",
                value = shaderIntensity,
                valueRange = 0f..1f,
                enabled = !isLocked,
                onValueChange = { shaderIntensity = it },
                onValueChangeFinished = {
                    onUpdateClipEffects(
                        clip.id,
                        brightness,
                        contrast,
                        saturation,
                        clip.shaderPreset,
                        shaderIntensity,
                    )
                },
                testTag = "shader_intensity_slider",
            )
        }

        EffectSliderRow(
            label = "Bright ${(brightness * 100f).roundToInt()}%",
            value = brightness,
            valueRange = -0.5f..0.5f,
            enabled = !isLocked,
            onValueChange = { brightness = it },
            onValueChangeFinished = {
                onUpdateClipEffects(
                    clip.id,
                    brightness,
                    contrast,
                    saturation,
                    clip.shaderPreset,
                    shaderIntensity,
                )
            },
            testTag = "brightness_slider",
        )

        EffectSliderRow(
            label = "Contrast ${(contrast * 100f).roundToInt()}%",
            value = contrast,
            valueRange = -0.5f..0.5f,
            enabled = !isLocked,
            onValueChange = { contrast = it },
            onValueChangeFinished = {
                onUpdateClipEffects(
                    clip.id,
                    brightness,
                    contrast,
                    saturation,
                    clip.shaderPreset,
                    shaderIntensity,
                )
            },
            testTag = "contrast_slider",
        )

        EffectSliderRow(
            label = "Sat ${saturation.roundToInt()}",
            value = saturation,
            valueRange = -100f..100f,
            enabled = !isLocked,
            onValueChange = { saturation = it },
            onValueChangeFinished = {
                onUpdateClipEffects(
                    clip.id,
                    brightness,
                    contrast,
                    saturation,
                    clip.shaderPreset,
                    shaderIntensity,
                )
            },
            testTag = "saturation_slider",
        )
    }
}

@Composable
private fun EffectSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(84.dp),
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            enabled = enabled,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
                .weight(1f)
                .testTag(testTag),
        )
    }
}
