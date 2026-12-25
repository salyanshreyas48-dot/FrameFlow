package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.TimelineState
import com.example.media.CompositionVideoMode
import com.example.media.ExportJobState
import com.example.ui.components.StudioHairlineDivider
import com.example.ui.components.StudioSelectChip
import com.example.ui.components.studioPressScale
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.util.formatPreciseTimecode
import com.example.ui.util.resolutionTag

private val TransportTimecodeStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 11.5.sp,
    lineHeight = 14.sp,
    letterSpacing = (-0.2).sp,
    fontFeatureSettings = "tnum",
)

private val FormatPillStyle = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 11.sp,
    lineHeight = 14.sp,
    letterSpacing = 0.1.sp,
    fontFeatureSettings = "tnum",
)

private val ExportCtaStyle = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 12.sp,
    lineHeight = 14.sp,
    letterSpacing = 0.2.sp,
    fontFeatureSettings = "tnum",
)

/**
 * Slim 48.dp flagship NLE top bar with back chevron, undo/redo, format dropdown pill, and Cyan Export CTA.
 */
@Composable
fun StudioEditorTopBar(
    timeline: TimelineState,
    exportState: ExportJobState,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenRenameProject: () -> Unit,
    onUpdateFormat: (AspectRatioPreset, FrameRatePreset) -> Unit,
    onOpenExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    var formatMenuExpanded by remember { mutableStateOf(false) }

    val resTag = timeline.project.aspectRatio.resolutionTag()
    val fpsTag = "${timeline.project.targetFps.fps}fps"
    val formatPillLabel = "$resTag • $fpsTag"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.trueBlack),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(start = 2.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Back chevron
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("editor_back_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = stringResource(R.string.action_back),
                    tint = colors.textPrimary,
                    modifier = Modifier.size(26.dp),
                )
            }

            // Undo with enabled/disabled opacity
            IconButton(
                onClick = onUndo,
                enabled = timeline.canUndo,
                modifier = Modifier
                    .graphicsLayer { alpha = if (timeline.canUndo) 1f else 0.30f }
                    .testTag("undo_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = stringResource(R.string.action_undo),
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }

            // Redo with enabled/disabled opacity
            IconButton(
                onClick = onRedo,
                enabled = timeline.canRedo,
                modifier = Modifier
                    .graphicsLayer { alpha = if (timeline.canRedo) 1f else 0.30f }
                    .testTag("redo_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = stringResource(R.string.action_redo),
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }

            // Center compact format / title dropdown pill
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                val pillInteraction = remember { MutableInteractionSource() }
                val pillShape = RoundedCornerShape(999.dp)
                val cdMenu = stringResource(R.string.cd_project_format_menu)

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .studioPressScale(pillInteraction, pressedScale = 0.96f)
                        .clip(pillShape)
                        .background(colors.charcoal, pillShape)
                        .border(0.75.dp, colors.hairline, pillShape)
                        .clickable(
                            interactionSource = pillInteraction,
                            indication = ripple(color = colors.cyan.copy(alpha = 0.18f)),
                            role = Role.Button,
                            onClick = { formatMenuExpanded = true },
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .semantics { contentDescription = cdMenu }
                        .testTag("project_format_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = formatPillLabel,
                        style = FormatPillStyle,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }

                DropdownMenu(
                    expanded = formatMenuExpanded,
                    onDismissRequest = { formatMenuExpanded = false },
                    containerColor = colors.obsidian,
                    border = BorderStroke(0.75.dp, colors.hairlineStrong),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.width(248.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = timeline.project.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${timeline.project.aspectRatio.ratioLabel} · Rev ${timeline.activeSnapshotIndex + 1}/${timeline.snapshotCount.coerceAtLeast(1)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                )
                            }
                            IconButton(
                                onClick = {
                                    formatMenuExpanded = false
                                    onOpenRenameProject()
                                },
                                modifier = Modifier.testTag("format_menu_rename_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.action_rename),
                                    tint = colors.cyan,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        StudioHairlineDivider(modifier = Modifier.fillMaxWidth())

                        Text(
                            text = stringResource(R.string.field_aspect_ratio_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            AspectRatioPreset.entries.forEach { preset ->
                                StudioSelectChip(
                                    label = preset.ratioLabel,
                                    selected = preset == timeline.project.aspectRatio,
                                    onClick = { onUpdateFormat(preset, timeline.project.targetFps) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.field_fps_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FrameRatePreset.entries.forEach { fps ->
                                StudioSelectChip(
                                    label = "${fps.fps}",
                                    selected = fps == timeline.project.targetFps,
                                    onClick = { onUpdateFormat(timeline.project.aspectRatio, fps) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    StudioHairlineDivider(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))

                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Output & Export Settings",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        colors = MenuDefaults.itemColors(textColor = colors.cyan),
                        onClick = {
                            formatMenuExpanded = false
                            onOpenExport()
                        },
                    )
                }
            }

            // High-contrast Cyan Export pill CTA
            val exportInteraction = remember { MutableInteractionSource() }
            val exportLabel = if (exportState is ExportJobState.Running) {
                "${exportState.progressPercent}%"
            } else {
                stringResource(R.string.action_export)
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .studioPressScale(exportInteraction, pressedScale = 0.94f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.cyan)
                    .clickable(
                        interactionSource = exportInteraction,
                        indication = ripple(color = colors.trueBlack.copy(alpha = 0.25f)),
                        role = Role.Button,
                        onClick = onOpenExport,
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .testTag("export_button"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = exportLabel,
                    style = ExportCtaStyle,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                )
            }
        }
        StudioHairlineDivider(modifier = Modifier.fillMaxWidth())
    }
}

/**
 * Slim 44.dp transport strip: tabular monospace timecode left, Play/Pause circle center, Fullscreen & Magnet right.
 */
@Composable
fun StudioTransportStrip(
    playheadMs: Long,
    totalDurationMs: Long,
    isPlaying: Boolean,
    snapEnabled: Boolean,
    onTogglePlayPause: () -> Unit,
    onOpenFullscreen: () -> Unit,
    onToggleSnap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val currentText = formatPreciseTimecode(playheadMs)
    val totalText = formatPreciseTimecode(totalDurationMs)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.trueBlack),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(start = 14.dp, end = 4.dp),
        ) {
            // Left: Tabular monospace timecode `00:00.00 / 00:15.20`
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .testTag("transport_timecode"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = currentText,
                    style = TransportTimecodeStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = " / ",
                    style = TransportTimecodeStyle,
                    color = colors.textTertiary,
                    maxLines = 1,
                )
                Text(
                    text = totalText,
                    style = TransportTimecodeStyle,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }

            // Center: Crisp circular Play/Pause toggle button
            val playInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .minimumInteractiveComponentSize()
                    .studioPressScale(playInteraction, pressedScale = 0.90f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = playInteraction,
                        indication = ripple(bounded = false, radius = 22.dp, color = colors.cyan.copy(alpha = 0.25f)),
                        role = Role.Button,
                        onClick = onTogglePlayPause,
                    )
                    .semantics { contentDescription = if (isPlaying) "Pause" else "Play" }
                    .testTag("play_pause_button"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.textPrimary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = colors.trueBlack,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Right: Fullscreen Preview + Snapping Magnet toggle
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onToggleSnap,
                    modifier = Modifier.testTag("snap_toggle_button"),
                ) {
                    SnapMagnetGlyph(
                        color = if (snapEnabled) colors.cyan else colors.textTertiary,
                        active = snapEnabled,
                        modifier = Modifier.size(18.dp),
                    )
                }

                IconButton(
                    onClick = onOpenFullscreen,
                    modifier = Modifier.testTag("fullscreen_preview_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = stringResource(R.string.cd_fullscreen_preview),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        StudioHairlineDivider(modifier = Modifier.fillMaxWidth())
    }
}

/**
 * Minimal vector snapping magnet glyph matching FrameFlow's sharp pro-tool aesthetic.
 */
@Composable
private fun SnapMagnetGlyph(
    color: Color,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val cd = stringResource(R.string.cd_snap_magnet)
    Canvas(
        modifier = modifier.semantics { contentDescription = cd },
    ) {
        val stroke = 1.7.dp.toPx()
        val w = size.width
        val h = size.height
        val insetX = w * 0.18f
        val topY = h * 0.16f
        val arcTop = h * 0.24f
        val arcH = h * 0.56f
        val legBottom = h * 0.48f

        // Left & right legs
        drawLine(color, Offset(insetX, topY), Offset(insetX, legBottom), stroke, StrokeCap.Butt)
        drawLine(color, Offset(w - insetX, topY), Offset(w - insetX, legBottom), stroke, StrokeCap.Butt)

        // Horseshoe bottom arc
        drawArc(
            color = color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(insetX, arcTop),
            size = Size(w - insetX * 2f, arcH),
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )

        // Crisp pole caps
        val capStroke = stroke * 1.15f
        drawLine(
            color = if (active) color else color.copy(alpha = 0.65f),
            start = Offset(insetX - 0.5.dp.toPx(), topY + stroke * 0.7f),
            end = Offset(insetX + 0.5.dp.toPx(), topY + stroke * 0.7f),
            strokeWidth = capStroke * 1.4f,
            cap = StrokeCap.Square,
        )
        drawLine(
            color = if (active) color else color.copy(alpha = 0.65f),
            start = Offset(w - insetX - 0.5.dp.toPx(), topY + stroke * 0.7f),
            end = Offset(w - insetX + 0.5.dp.toPx(), topY + stroke * 0.7f),
            strokeWidth = capStroke * 1.4f,
            cap = StrokeCap.Square,
        )
    }
}

/**
 * True OLED black fullscreen preview overlay with live video surface, transport play/pause, and timecode.
 */
@OptIn(UnstableApi::class)
@Composable
fun FullscreenPreviewOverlay(
    visible: Boolean,
    timeline: TimelineState,
    player: Player?,
    hasPlayableComposition: Boolean,
    videoMode: CompositionVideoMode,
    playheadMs: Long,
    totalDurationMs: Long,
    isPlaying: Boolean,
    selectedClipId: Long?,
    onSelectClip: (Long) -> Unit,
    onUpdateOverlayTransform: (clipId: Long, posX: Float, posY: Float, scale: Float, rotationDeg: Float) -> Unit,
    onTogglePlayPause: () -> Unit,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        BackHandler(onBack = onDismiss)
        val colors = FrameFlowThemeTokens.colors
        val showVideoSurface = player != null &&
            hasPlayableComposition &&
            videoMode != CompositionVideoMode.AUDIO_ONLY

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.trueBlack)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .testTag("fullscreen_preview_overlay"),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 56.dp),
                contentAlignment = Alignment.Center,
            ) {
                val targetRatio = timeline.project.aspectRatio.aspectFloat.coerceAtLeast(0.2f)
                val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else targetRatio
                val frameModifier = if (targetRatio > containerRatio) {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(targetRatio)
                } else {
                    Modifier
                        .height(maxHeight)
                        .aspectRatio(targetRatio)
                }

                Box(
                    modifier = frameModifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.obsidian)
                        .border(1.dp, colors.hairlineStrong, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (showVideoSurface) {
                        androidx.compose.ui.viewinterop.AndroidView(
                            factory = { ctx ->
                                android.view.SurfaceView(ctx).apply {
                                    holder.addCallback(object : android.view.SurfaceHolder.Callback {
                                        override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                                            player?.setVideoSurface(holder.surface)
                                        }
                                        override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {
                                            player?.setVideoSurface(holder.surface)
                                        }
                                        override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
                                            player?.setVideoSurface(null)
                                        }
                                    })
                                }
                            },
                            update = { view ->
                                player?.setVideoSurface(view.holder.surface)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            text = "${timeline.project.aspectRatio.ratioLabel} • ${formatPreciseTimecode(playheadMs)}",
                            style = TransportTimecodeStyle,
                            color = colors.textSecondary,
                        )
                    }

                    OverlayPreviewLayer(
                        timeline = timeline,
                        playheadMs = playheadMs,
                        selectedClipId = selectedClipId,
                        renderNativeOverlaysOnVideo = showVideoSurface,
                        onSelectClip = onSelectClip,
                        onCommitTransform = onUpdateOverlayTransform,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Top close row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = timeline.project.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("exit_fullscreen_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_exit_fullscreen),
                        tint = colors.textPrimary,
                    )
                }
            }

            // Bottom transport controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${formatPreciseTimecode(playheadMs)} / ${formatPreciseTimecode(totalDurationMs)}",
                    style = TransportTimecodeStyle,
                    color = colors.textPrimary,
                )

                val playInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .studioPressScale(playInteraction, pressedScale = 0.90f)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = ripple(bounded = false, radius = 22.dp, color = colors.cyan.copy(alpha = 0.25f)),
                            role = Role.Button,
                            onClick = onTogglePlayPause,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.cyan),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(64.dp))
            }
        }
    }
}
