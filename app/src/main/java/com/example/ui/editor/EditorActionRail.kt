package com.example.ui.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FilterFrames
import androidx.compose.material.icons.outlined.FilterVintage
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ClipKind
import com.example.domain.model.TimelineClip
import com.example.domain.timeline.TimelineReducer
import com.example.ui.components.StudioActionPill
import com.example.ui.components.StudioHairlineDivider
import com.example.ui.components.studioPressScale
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.util.formatPreciseTimecode

enum class EditorToolTray {
    NONE,
    AUDIO,
    CANVAS,
    SPEED,
    VOLUME,
    TRANSFORM,
    ADJUST,
    MASK,
    GRAPHS,
    EFFECTS,
    FILTERS,
    ANIMATION,
    TEXT_STYLE,
    TRANSITIONS,
}

private enum class RailMode {
    RECORDING,
    DEFAULT,
    SELECTED,
}

private val RailLabelStyle = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 11.sp,
    lineHeight = 13.sp,
    letterSpacing = 0.1.sp,
)

private val RecordingTimerStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontFeatureSettings = "tnum",
)

/**
 * 64.dp Contextual Bottom Action Rail with smooth AnimatedContent slide+fade transitions
 * between Default mode, Selected Clip mode, and active Voiceover Recording mode.
 */
@Composable
fun EditorContextualActionRail(
    selectedClip: TimelineClip?,
    isSelectedTrackLocked: Boolean,
    playheadMs: Long,
    activeTray: EditorToolTray,
    isRecordingVoiceover: Boolean,
    recordingDurationMs: Long,
    recordingAmplitude: Float,
    onOpenMediaBin: () -> Unit,
    onOpenAddText: () -> Unit,
    onPickPipOverlay: () -> Unit,
    onToggleTray: (EditorToolTray) -> Unit,
    onSelectAndOpenTray: (EditorToolTray) -> Unit,
    onDeselectClip: () -> Unit,
    onSplitClip: (Long) -> Unit,
    onDuplicateClip: (TimelineClip) -> Unit,
    onDeleteClip: (Long) -> Unit,
    onStopVoiceover: () -> Unit,
    onCancelVoiceover: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val railMode = when {
        isRecordingVoiceover -> RailMode.RECORDING
        selectedClip != null -> RailMode.SELECTED
        else -> RailMode.DEFAULT
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.obsidian)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        StudioHairlineDivider(modifier = Modifier.fillMaxWidth())

        AnimatedContent(
            targetState = railMode,
            transitionSpec = {
                val enterOffset: (Int) -> Int = { fullWidth ->
                    if (targetState == RailMode.SELECTED) fullWidth / 5 else -fullWidth / 5
                }
                val exitOffset: (Int) -> Int = { fullWidth ->
                    if (targetState == RailMode.SELECTED) -fullWidth / 5 else fullWidth / 5
                }
                (slideInHorizontally(animationSpec = tween(220), initialOffsetX = enterOffset) +
                    fadeIn(animationSpec = tween(200)))
                    .togetherWith(
                        slideOutHorizontally(animationSpec = tween(180), targetOffsetX = exitOffset) +
                            fadeOut(animationSpec = tween(150)),
                    )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            label = "editor_contextual_rail",
        ) { mode ->
            when (mode) {
                RailMode.RECORDING -> {
                    CompactVoiceoverRail(
                        durationMs = recordingDurationMs,
                        amplitude = recordingAmplitude,
                        onStopAndInsert = onStopVoiceover,
                        onCancel = onCancelVoiceover,
                    )
                }

                RailMode.DEFAULT -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RailActionItem(
                            icon = Icons.Outlined.PermMedia,
                            label = stringResource(R.string.rail_media),
                            active = false,
                            onClick = onOpenMediaBin,
                            modifier = Modifier.testTag("open_media_bin_button"),
                        )
                        RailActionItem(
                            icon = Icons.Outlined.GraphicEq,
                            label = stringResource(R.string.rail_audio),
                            active = activeTray == EditorToolTray.AUDIO,
                            accentColor = colors.audioAccent,
                            onClick = { onToggleTray(EditorToolTray.AUDIO) },
                            modifier = Modifier.testTag("rail_audio_button"),
                        )
                        RailActionItem(
                            icon = Icons.Outlined.Title,
                            label = stringResource(R.string.rail_text),
                            active = false,
                            accentColor = colors.textAccent,
                            onClick = onOpenAddText,
                            modifier = Modifier.testTag("add_text_overlay_button"),
                        )
                        RailActionItem(
                            icon = Icons.Outlined.Layers,
                            label = stringResource(R.string.rail_overlay),
                            active = false,
                            accentColor = colors.overlayAccent,
                            onClick = onPickPipOverlay,
                            modifier = Modifier.testTag("add_pip_overlay_button"),
                        )
                        RailActionItem(
                            icon = Icons.Outlined.AutoAwesome,
                            label = stringResource(R.string.rail_effects),
                            active = activeTray == EditorToolTray.EFFECTS,
                            onClick = { onSelectAndOpenTray(EditorToolTray.EFFECTS) },
                            modifier = Modifier.testTag("rail_effects_button"),
                        )
                        RailActionItem(
                            icon = Icons.Outlined.FilterVintage,
                            label = stringResource(R.string.rail_filters),
                            active = activeTray == EditorToolTray.FILTERS,
                            onClick = { onSelectAndOpenTray(EditorToolTray.FILTERS) },
                            modifier = Modifier.testTag("rail_filters_button"),
                        )
                        RailActionItem(
                            icon = Icons.Outlined.AspectRatio,
                            label = stringResource(R.string.rail_canvas),
                            active = activeTray == EditorToolTray.CANVAS,
                            onClick = { onToggleTray(EditorToolTray.CANVAS) },
                            modifier = Modifier.testTag("rail_canvas_button"),
                        )
                        RailActionItem(
                            icon = Icons.Outlined.Speed,
                            label = stringResource(R.string.rail_speed),
                            active = activeTray == EditorToolTray.SPEED,
                            onClick = { onSelectAndOpenTray(EditorToolTray.SPEED) },
                            modifier = Modifier.testTag("rail_speed_button"),
                        )
                    }
                }

                RailMode.SELECTED -> {
                    val clip = selectedClip
                    val canSplit = clip != null && !isSelectedTrackLocked && playheadMs in
                        (clip.startTimeMs + TimelineReducer.MIN_CLIP_DURATION_MS)..
                        (clip.endTimeMs - TimelineReducer.MIN_CLIP_DURATION_MS)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Pinned Back arrow on far left to exit selected clip mode
                        IconButton(
                            onClick = onDeselectClip,
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .testTag("deselect_clip_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to tools",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .height(28.dp)
                                .background(colors.hairline),
                        )

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (clip?.clipKind == ClipKind.TEXT_OVERLAY) {
                                RailActionItem(
                                    icon = Icons.Outlined.Title,
                                    label = stringResource(R.string.rail_text),
                                    active = activeTray == EditorToolTray.TEXT_STYLE,
                                    enabled = !isSelectedTrackLocked,
                                    accentColor = colors.textAccent,
                                    onClick = { onToggleTray(EditorToolTray.TEXT_STYLE) },
                                    modifier = Modifier.testTag("rail_text_style_button"),
                                )
                            }
                            RailActionItem(
                                icon = Icons.Outlined.ContentCut,
                                label = stringResource(R.string.rail_split),
                                active = false,
                                enabled = canSplit,
                                onClick = { if (clip != null) onSplitClip(clip.id) },
                                modifier = Modifier.testTag("split_clip_button"),
                            )
                            RailActionItem(
                                icon = Icons.Outlined.Speed,
                                label = stringResource(R.string.rail_speed),
                                active = activeTray == EditorToolTray.SPEED,
                                enabled = !isSelectedTrackLocked && clip != null,
                                onClick = { onToggleTray(EditorToolTray.SPEED) },
                                modifier = Modifier.testTag("rail_selected_speed_button"),
                            )
                            RailActionItem(
                                icon = Icons.AutoMirrored.Outlined.VolumeUp,
                                label = stringResource(R.string.rail_volume),
                                active = activeTray == EditorToolTray.VOLUME,
                                enabled = !isSelectedTrackLocked && clip != null && !clip.isVisualOverlay,
                                onClick = { onToggleTray(EditorToolTray.VOLUME) },
                                modifier = Modifier.testTag("rail_volume_button"),
                            )
                            RailActionItem(
                                icon = Icons.Outlined.CropFree,
                                label = stringResource(R.string.rail_transform),
                                active = activeTray == EditorToolTray.TRANSFORM,
                                enabled = !isSelectedTrackLocked && clip != null,
                                onClick = { onToggleTray(EditorToolTray.TRANSFORM) },
                                modifier = Modifier.testTag("rail_transform_button"),
                            )
                            RailActionItem(
                                icon = Icons.Outlined.Tune,
                                label = stringResource(R.string.rail_adjust),
                                active = activeTray == EditorToolTray.ADJUST,
                                enabled = !isSelectedTrackLocked && clip != null && !clip.isVisualOverlay,
                                onClick = { onToggleTray(EditorToolTray.ADJUST) },
                                modifier = Modifier.testTag("rail_adjust_button"),
                            )
                            RailActionItem(
                                icon = Icons.Outlined.FilterFrames,
                                label = stringResource(R.string.rail_mask),
                                active = activeTray == EditorToolTray.MASK,
                                enabled = !isSelectedTrackLocked && clip != null,
                                onClick = { onToggleTray(EditorToolTray.MASK) },
                                modifier = Modifier.testTag("rail_mask_button"),
                            )
                            RailActionItem(
                                icon = Icons.Outlined.Animation,
                                label = stringResource(R.string.rail_animation),
                                active = activeTray == EditorToolTray.ANIMATION,
                                enabled = !isSelectedTrackLocked && clip != null,
                                onClick = { onToggleTray(EditorToolTray.ANIMATION) },
                                modifier = Modifier.testTag("rail_animation_button"),
                            )
                            RailActionItem(
                                icon = Icons.Outlined.ContentCopy,
                                label = stringResource(R.string.rail_duplicate),
                                active = false,
                                enabled = !isSelectedTrackLocked && clip != null,
                                onClick = { if (clip != null) onDuplicateClip(clip) },
                                modifier = Modifier.testTag("duplicate_clip_button"),
                            )
                            RailActionItem(
                                icon = Icons.Outlined.DeleteOutline,
                                label = stringResource(R.string.rail_delete),
                                active = false,
                                enabled = !isSelectedTrackLocked && clip != null,
                                tintOverride = MaterialTheme.colorScheme.error,
                                onClick = { if (clip != null) onDeleteClip(clip.id) },
                                modifier = Modifier.testTag("delete_clip_button"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RailActionItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = FrameFlowThemeTokens.colors.cyan,
    tintOverride: Color? = null,
) {
    val colors = FrameFlowThemeTokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor = when {
        tintOverride != null -> tintOverride
        active -> accentColor
        else -> colors.textPrimary.copy(alpha = 0.88f)
    }

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 58.dp)
            .fillMaxHeight()
            .studioPressScale(interactionSource, pressedScale = 0.92f)
            .graphicsLayer { alpha = if (enabled) 1f else 0.34f }
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accentColor.copy(alpha = 0.11f) else Color.Transparent)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = accentColor.copy(alpha = 0.22f)),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = RailLabelStyle,
            color = if (active) accentColor else (tintOverride ?: colors.textSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CompactVoiceoverRail(
    durationMs: Long,
    amplitude: Float,
    onStopAndInsert: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error),
            )
            Text(
                text = formatPreciseTimecode(durationMs),
                style = RecordingTimerStyle,
                color = colors.textPrimary,
            )
        }

        LinearProgressIndicator(
            progress = { amplitude.coerceIn(0.05f, 1f) },
            color = colors.cyan,
            trackColor = colors.charcoalElevated,
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
        )

        StudioActionPill(
            onClick = onCancel,
            containerColor = colors.charcoal,
            contentColor = colors.textSecondary,
            horizontalPadding = 12.dp,
            minHeight = 34.dp,
            modifier = Modifier.testTag("cancel_voiceover_button"),
        ) {
            Text(
                text = stringResource(R.string.action_cancel),
                style = MaterialTheme.typography.labelMedium,
            )
        }

        StudioActionPill(
            onClick = onStopAndInsert,
            containerColor = colors.cyan,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            horizontalPadding = 12.dp,
            minHeight = 34.dp,
            modifier = Modifier.testTag("stop_voiceover_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Stop,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Save",
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
