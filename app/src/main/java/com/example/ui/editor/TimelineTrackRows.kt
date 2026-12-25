package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ClipKind
import com.example.domain.model.EffectCategory
import com.example.domain.model.EffectSpec
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineTrack
import com.example.domain.model.TimelineTransition
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType
import com.example.domain.timeline.TimelineReducer
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

private val ClipBadgeTextStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 9.sp,
    lineHeight = 11.sp,
    fontFeatureSettings = "tnum",
)

private val ClipTitleTextStyle = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 10.sp,
    lineHeight = 12.sp,
)

private val TrackBadgeLabelStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 9.5.sp,
    lineHeight = 11.sp,
    fontFeatureSettings = "tnum",
)

/**
 * Renders one horizontal track lane (56.dp video filmstrip, 36.dp overlay pills, or 44.dp audio waveform).
 * Coordinates assume origin X = 0 corresponds to 00:00.00 inside the padded scrollable timeline track area.
 */
@Composable
fun TimelineTrackLane(
    track: TimelineTrack,
    trackWidthDp: Dp,
    dpPerSecond: Float,
    pxPerMs: Float,
    selectedClipId: Long?,
    anySoloActive: Boolean,
    onSelectClip: (Long) -> Unit,
    onTrimClip: (clipId: Long, newTrimStartMs: Long, newTrimEndMs: Long) -> Unit,
    onSelectTransition: (TimelineTransition) -> Unit,
    onJumpToPlayhead: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val laneHeight = when (track.type) {
        TrackType.VIDEO -> TimelineConstants.VIDEO_TRACK_HEIGHT
        TrackType.OVERLAY -> TimelineConstants.OVERLAY_TRACK_HEIGHT
        TrackType.AUDIO -> TimelineConstants.AUDIO_TRACK_HEIGHT
    }

    val isSilenced = track.isMuted || (anySoloActive && !track.isSolo)
    val laneAlpha = if (isSilenced) 0.42f else if (track.isLocked) 0.72f else 1f

    Box(
        modifier = modifier
            .width(trackWidthDp)
            .height(laneHeight)
            .alpha(laneAlpha)
            .testTag("timeline_track_${track.id}"),
    ) {
        track.clips.forEach { clip ->
            val isSelected = clip.id == selectedClipId
            when (track.type) {
                TrackType.VIDEO -> {
                    VideoFilmstripClipBlock(
                        clip = clip,
                        dpPerSecond = dpPerSecond,
                        pxPerMs = pxPerMs,
                        isSelected = isSelected,
                        isLocked = track.isLocked,
                        onSelect = { onSelectClip(clip.id) },
                        onTrimCommit = onTrimClip,
                        onJumpToPlayhead = onJumpToPlayhead,
                    )
                }

                TrackType.OVERLAY -> {
                    OverlayPillClipBlock(
                        clip = clip,
                        pxPerMs = pxPerMs,
                        isSelected = isSelected,
                        isLocked = track.isLocked,
                        onSelect = { onSelectClip(clip.id) },
                        onTrimCommit = onTrimClip,
                        onJumpToPlayhead = onJumpToPlayhead,
                    )
                }

                TrackType.AUDIO -> {
                    AudioWaveformClipBlock(
                        clip = clip,
                        pxPerMs = pxPerMs,
                        isSelected = isSelected,
                        isLocked = track.isLocked,
                        onSelect = { onSelectClip(clip.id) },
                        onTrimCommit = onTrimClip,
                        onJumpToPlayhead = onJumpToPlayhead,
                    )
                }
            }
        }

        // Transition diamonds rendered centered on clip seams for video tracks
        if (track.type == TrackType.VIDEO) {
            track.transitions.forEach { transition ->
                val toClip = track.clips.firstOrNull { it.id == transition.toClipId } ?: return@forEach
                TransitionDiamondMarker(
                    transition = transition,
                    seamTimeMs = toClip.startTimeMs,
                    pxPerMs = pxPerMs,
                    laneHeight = laneHeight,
                    onClick = { onSelectTransition(transition) },
                )
            }
        }
    }
}

@Composable
private fun VideoFilmstripClipBlock(
    clip: TimelineClip,
    dpPerSecond: Float,
    pxPerMs: Float,
    isSelected: Boolean,
    isLocked: Boolean,
    onSelect: () -> Unit,
    onTrimCommit: (clipId: Long, newTrimStartMs: Long, newTrimEndMs: Long) -> Unit,
    onJumpToPlayhead: (Long) -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    val density = LocalDensity.current
    val context = LocalContext.current

    var dragTrimStartMs by remember(clip.id, clip.trimStartMs) { mutableLongStateOf(clip.trimStartMs) }
    var dragTrimEndMs by remember(clip.id, clip.trimEndMs) { mutableLongStateOf(clip.trimEndMs) }
    var isTrimming by remember(clip.id) { mutableStateOf(false) }

    val effectiveStartMs = if (isTrimming) {
        val deltaTrim = dragTrimStartMs - clip.trimStartMs
        (clip.startTimeMs + (deltaTrim / clip.speed.coerceAtLeast(0.25f)).roundToLong()).coerceAtLeast(0L)
    } else {
        clip.startTimeMs
    }
    val effectiveDurationMs = if (isTrimming) {
        ((dragTrimEndMs - dragTrimStartMs) / clip.speed.coerceAtLeast(0.25f))
            .roundToLong()
            .coerceAtLeast(TimelineReducer.MIN_CLIP_DURATION_MS)
    } else {
        clip.durationMs
    }

    val startPx = (effectiveStartMs * pxPerMs).roundToInt()
    val widthDp = with(density) { (effectiveDurationMs * pxPerMs).toDp().coerceAtLeast(18.dp) }
    val shape = RoundedCornerShape(TimelineConstants.CLIP_CORNER_RADIUS)

    // Tile count for filmstrip cells based on rendered width (height 56.dp * ~0.9 aspect = ~50.dp tile)
    val tileWidthDp = 46.dp
    val tileCount = (widthDp / tileWidthDp).toInt().coerceIn(1, 32)

    Box(
        modifier = Modifier
            .offset { IntOffset(x = startPx, y = 0) }
            .width(widthDp)
            .fillMaxHeight()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(colors.charcoalElevated, colors.charcoal),
                ),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.cyan.copy(alpha = 0.22f)),
                onClick = onSelect,
            )
            .border(
                width = if (isSelected) 2.dp else 0.75.dp,
                color = if (isSelected) colors.cyan else colors.hairlineStrong,
                shape = shape,
            )
            .testTag("timeline_clip_${clip.id}"),
    ) {
        // Filmstrip frames row
        Row(modifier = Modifier.fillMaxSize()) {
            repeat(tileCount) { index ->
                val sampleFraction = if (tileCount == 1) 0f else index.toFloat() / tileCount.toFloat()
                val sampleTimeMs = dragTrimStartMs + ((dragTrimEndMs - dragTrimStartMs) * sampleFraction).roundToLong()
                val frameBitmap = rememberFilmstripThumbnail(
                    context = context,
                    sourceUri = clip.sourceUri,
                    timeMs = sampleTimeMs,
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .border(width = 0.25.dp, color = colors.trueBlack.copy(alpha = 0.45f)),
                ) {
                    if (frameBitmap != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawImage(
                                image = frameBitmap,
                                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            )
                        }
                    } else {
                        // Subtle dark filmstrip fallback tile (slate-cyan diagonal grain)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawRect(
                                color = if (index % 2 == 0) {
                                    colors.videoContainer.copy(alpha = 0.72f)
                                } else {
                                    colors.charcoalElevated
                                },
                            )
                            drawLine(
                                color = colors.videoAccent.copy(alpha = 0.14f),
                                start = Offset(0f, size.height),
                                end = Offset(size.width, 0f),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                    }
                }
            }
        }

        // Bottom subtle readability gradient scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            colors.trueBlack.copy(alpha = 0.72f),
                        ),
                    ),
                ),
        )

        // Subtle top-left video accent strip
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (isSelected) 12.dp else 5.dp, top = 4.dp, end = if (isSelected) 12.dp else 4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.glassScrim)
                    .padding(horizontal = 4.dp, vertical = 1.5.dp),
            ) {
                Text(
                    text = clip.displayName,
                    style = ClipTitleTextStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (clip.hasActiveSpeedCurve) {
                    Text(
                        text = clip.speedCurvePreset.label,
                        style = ClipBadgeTextStyle,
                        color = colors.cyan,
                        maxLines = 1,
                    )
                } else if (clip.speed != 1.0f) {
                    Text(
                        text = "${"%.1f".format(java.util.Locale.US, clip.speed)}x",
                        style = ClipBadgeTextStyle,
                        color = colors.cyan,
                        maxLines = 1,
                    )
                }
                if (clip.isMuted) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.VolumeOff,
                        contentDescription = "Muted",
                        tint = colors.textTertiary,
                        modifier = Modifier.size(10.dp),
                    )
                }
                if (clip.hasColorOrShaderEffects) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(colors.cyan),
                    )
                }
            }
        }

        // Bottom-right micro duration tag when wide enough
        if (widthDp >= 64.dp) {
            Text(
                text = formatRulerTimestamp(effectiveDurationMs, showFractional = dpPerSecond >= 160f),
                style = ClipBadgeTextStyle,
                color = colors.textSecondary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = if (isSelected) 13.dp else 5.dp, bottom = 3.dp),
            )
        }

        if (isSelected && !isLocked) {
            TrimHandleGrip(
                isLeft = true,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .testTag("trim_left_handle_${clip.id}"),
                onDragDeltaPx = { deltaPx ->
                    isTrimming = true
                    val deltaSourceMs = ((deltaPx / pxPerMs.coerceAtLeast(0.001f)) * clip.speed).roundToLong()
                    val maxStart = dragTrimEndMs - (TimelineReducer.MIN_CLIP_DURATION_MS * clip.speed).roundToLong()
                    dragTrimStartMs = (dragTrimStartMs + deltaSourceMs).coerceIn(0L, maxStart.coerceAtLeast(0L))
                },
                onDragEnd = {
                    isTrimming = false
                    onTrimCommit(clip.id, dragTrimStartMs, dragTrimEndMs)
                },
            )

            TrimHandleGrip(
                isLeft = false,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .testTag("trim_right_handle_${clip.id}"),
                onDragDeltaPx = { deltaPx ->
                    isTrimming = true
                    val deltaSourceMs = ((deltaPx / pxPerMs.coerceAtLeast(0.001f)) * clip.speed).roundToLong()
                    val minEnd = dragTrimStartMs + (TimelineReducer.MIN_CLIP_DURATION_MS * clip.speed).roundToLong()
                    val maxEnd = clip.sourceDurationMs.coerceAtLeast(minEnd)
                    dragTrimEndMs = (dragTrimEndMs + deltaSourceMs).coerceIn(minEnd, maxEnd)
                },
                onDragEnd = {
                    isTrimming = false
                    onTrimCommit(clip.id, dragTrimStartMs, dragTrimEndMs)
                },
            )
        }
        if (clip.keyframes.hasAnyKeyframe) {
            ClipKeyframeDiamondsOverlay(
                clip = clip,
                pxPerMs = pxPerMs,
                isSelected = isSelected,
                onSelectClip = onSelect,
                onJumpToPlayhead = onJumpToPlayhead,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun OverlayPillClipBlock(
    clip: TimelineClip,
    pxPerMs: Float,
    isSelected: Boolean,
    isLocked: Boolean,
    onSelect: () -> Unit,
    onTrimCommit: (clipId: Long, newTrimStartMs: Long, newTrimEndMs: Long) -> Unit,
    onJumpToPlayhead: (Long) -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    val density = LocalDensity.current
    val isText = clip.clipKind == ClipKind.TEXT_OVERLAY
    val accent = if (isText) colors.textAccent else colors.overlayAccent
    val container = if (isText) colors.textContainer else colors.overlayContainer

    var dragTrimStartMs by remember(clip.id, clip.trimStartMs) { mutableLongStateOf(clip.trimStartMs) }
    var dragTrimEndMs by remember(clip.id, clip.trimEndMs) { mutableLongStateOf(clip.trimEndMs) }
    var isTrimming by remember(clip.id) { mutableStateOf(false) }

    val effectiveDurationMs = if (isTrimming) {
        (dragTrimEndMs - dragTrimStartMs).coerceAtLeast(TimelineReducer.MIN_CLIP_DURATION_MS)
    } else {
        clip.durationMs
    }
    val startPx = (clip.startTimeMs * pxPerMs).roundToInt()
    val widthDp = with(density) { (effectiveDurationMs * pxPerMs).toDp().coerceAtLeast(24.dp) }
    val shape = RoundedCornerShape(TimelineConstants.CLIP_CORNER_RADIUS)

    Box(
        modifier = Modifier
            .offset { IntOffset(x = startPx, y = 0) }
            .width(widthDp)
            .fillMaxHeight()
            .clip(shape)
            .background(container.copy(alpha = 0.88f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = accent.copy(alpha = 0.25f)),
                onClick = onSelect,
            )
            .border(
                width = if (isSelected) 1.5.dp else 0.75.dp,
                color = if (isSelected) colors.cyan else accent.copy(alpha = 0.65f),
                shape = shape,
            )
            .testTag("timeline_clip_${clip.id}"),
    ) {
        // Left accent stripe
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(3.dp)
                .fillMaxHeight()
                .background(accent.copy(alpha = if (isSelected) 0f else 0.9f)),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected) 12.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (isText) Icons.Rounded.TextFields else Icons.Rounded.Layers,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = if (isText) clip.overlayText.ifBlank { clip.displayName } else clip.displayName,
                style = ClipTitleTextStyle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (isSelected && !isLocked) {
            TrimHandleGrip(
                isLeft = true,
                handleColor = colors.cyan,
                modifier = Modifier.align(Alignment.CenterStart),
                onDragDeltaPx = { deltaPx ->
                    isTrimming = true
                    val deltaMs = (deltaPx / pxPerMs.coerceAtLeast(0.001f)).roundToLong()
                    dragTrimStartMs = (dragTrimStartMs + deltaMs).coerceIn(
                        0L,
                        (dragTrimEndMs - TimelineReducer.MIN_CLIP_DURATION_MS).coerceAtLeast(0L),
                    )
                },
                onDragEnd = {
                    isTrimming = false
                    onTrimCommit(clip.id, dragTrimStartMs, dragTrimEndMs)
                },
            )
            TrimHandleGrip(
                isLeft = false,
                handleColor = colors.cyan,
                modifier = Modifier.align(Alignment.CenterEnd),
                onDragDeltaPx = { deltaPx ->
                    isTrimming = true
                    val deltaMs = (deltaPx / pxPerMs.coerceAtLeast(0.001f)).roundToLong()
                    val minEnd = dragTrimStartMs + TimelineReducer.MIN_CLIP_DURATION_MS
                    dragTrimEndMs = (dragTrimEndMs + deltaMs).coerceIn(minEnd, clip.sourceDurationMs.coerceAtLeast(minEnd))
                },
                onDragEnd = {
                    isTrimming = false
                    onTrimCommit(clip.id, dragTrimStartMs, dragTrimEndMs)
                },
            )
        }
        if (clip.keyframes.hasAnyKeyframe) {
            ClipKeyframeDiamondsOverlay(
                clip = clip,
                pxPerMs = pxPerMs,
                isSelected = isSelected,
                onSelectClip = onSelect,
                onJumpToPlayhead = onJumpToPlayhead,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun AudioWaveformClipBlock(
    clip: TimelineClip,
    pxPerMs: Float,
    isSelected: Boolean,
    isLocked: Boolean,
    onSelect: () -> Unit,
    onTrimCommit: (clipId: Long, newTrimStartMs: Long, newTrimEndMs: Long) -> Unit,
    onJumpToPlayhead: (Long) -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    val density = LocalDensity.current

    var dragTrimStartMs by remember(clip.id, clip.trimStartMs) { mutableLongStateOf(clip.trimStartMs) }
    var dragTrimEndMs by remember(clip.id, clip.trimEndMs) { mutableLongStateOf(clip.trimEndMs) }
    var isTrimming by remember(clip.id) { mutableStateOf(false) }

    val effectiveDurationMs = if (isTrimming) {
        ((dragTrimEndMs - dragTrimStartMs) / clip.speed.coerceAtLeast(0.25f))
            .roundToLong()
            .coerceAtLeast(TimelineReducer.MIN_CLIP_DURATION_MS)
    } else {
        clip.durationMs
    }

    val startPx = (clip.startTimeMs * pxPerMs).roundToInt()
    val widthDp = with(density) { (effectiveDurationMs * pxPerMs).toDp().coerceAtLeast(22.dp) }
    val shape = RoundedCornerShape(TimelineConstants.CLIP_CORNER_RADIUS)
    val accent = colors.audioAccent
    val container = colors.audioContainer

    val waveformSeed = remember(clip.id, clip.sourceUri) {
        (clip.sourceUri.hashCode() xor clip.displayName.hashCode()).toFloat() * 0.001f
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(x = startPx, y = 0) }
            .width(widthDp)
            .fillMaxHeight()
            .clip(shape)
            .background(container.copy(alpha = 0.85f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = accent.copy(alpha = 0.25f)),
                onClick = onSelect,
            )
            .border(
                width = if (isSelected) 1.5.dp else 0.75.dp,
                color = if (isSelected) colors.cyan else accent.copy(alpha = 0.55f),
                shape = shape,
            )
            .testTag("timeline_clip_${clip.id}"),
    ) {
        // 60fps Canvas audio waveform with fade-in/out envelope shaping
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected) 10.dp else 2.dp, vertical = 4.dp),
        ) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas

            val barSpacing = 3.5.dp.toPx()
            val barWidth = 1.6.dp.toPx()
            val barCount = (w / barSpacing).toInt().coerceAtLeast(1)
            val centerY = h * 0.58f
            val fadeInFrac = if (effectiveDurationMs > 0L) (clip.fadeInMs.toFloat() / effectiveDurationMs).coerceIn(0f, 0.45f) else 0f
            val fadeOutFrac = if (effectiveDurationMs > 0L) (clip.fadeOutMs.toFloat() / effectiveDurationMs).coerceIn(0f, 0.45f) else 0f
            val gainFactor = if (clip.isMuted) 0.08f else clip.volume.coerceIn(0.08f, 1.85f)
            val barColorBase = if (clip.isMuted) colors.textTertiary else accent

            for (i in 0 until barCount) {
                val frac = i.toFloat() / barCount.toFloat()
                val rawWave = abs(sin((i * 0.63f) + waveformSeed) * 0.6f + sin((i * 1.47f) - waveformSeed * 2f) * 0.4f)
                val envelope = when {
                    fadeInFrac > 0f && frac < fadeInFrac -> frac / fadeInFrac
                    fadeOutFrac > 0f && frac > 1f - fadeOutFrac -> (1f - frac) / fadeOutFrac
                    else -> 1f
                }
                val barHalfH = (rawWave * envelope * gainFactor * h * 0.34f).coerceIn(1.2.dp.toPx(), h * 0.42f)
                val x = i * barSpacing
                drawRoundRect(
                    color = barColorBase.copy(alpha = if (clip.isMuted) 0.32f else (0.55f + 0.35f * envelope)),
                    topLeft = Offset(x, centerY - barHalfH),
                    size = Size(barWidth, barHalfH * 2f),
                    cornerRadius = CornerRadius(barWidth / 2f),
                )
            }

            // Fade envelope curves
            if (fadeInFrac > 0.01f) {
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * fadeInFrac, 0f)
                    lineTo(0f, h)
                    close()
                }
                clipPath(path) {
                    drawRect(color = colors.trueBlack.copy(alpha = 0.45f))
                }
            }
            if (fadeOutFrac > 0.01f) {
                val startX = w * (1f - fadeOutFrac)
                val path = Path().apply {
                    moveTo(w, 0f)
                    lineTo(startX, 0f)
                    lineTo(w, h)
                    close()
                }
                clipPath(path) {
                    drawRect(color = colors.trueBlack.copy(alpha = 0.45f))
                }
            }
        }

        // Top compact audio clip label
        Text(
            text = clip.displayName,
            style = ClipTitleTextStyle,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (isSelected) 12.dp else 6.dp, top = 2.dp, end = 6.dp),
        )

        if (isSelected && !isLocked) {
            TrimHandleGrip(
                isLeft = true,
                handleColor = colors.cyan,
                modifier = Modifier.align(Alignment.CenterStart),
                onDragDeltaPx = { deltaPx ->
                    isTrimming = true
                    val deltaSourceMs = ((deltaPx / pxPerMs.coerceAtLeast(0.001f)) * clip.speed).roundToLong()
                    val maxStart = dragTrimEndMs - (TimelineReducer.MIN_CLIP_DURATION_MS * clip.speed).roundToLong()
                    dragTrimStartMs = (dragTrimStartMs + deltaSourceMs).coerceIn(0L, maxStart.coerceAtLeast(0L))
                },
                onDragEnd = {
                    isTrimming = false
                    onTrimCommit(clip.id, dragTrimStartMs, dragTrimEndMs)
                },
            )
            TrimHandleGrip(
                isLeft = false,
                handleColor = colors.cyan,
                modifier = Modifier.align(Alignment.CenterEnd),
                onDragDeltaPx = { deltaPx ->
                    isTrimming = true
                    val deltaSourceMs = ((deltaPx / pxPerMs.coerceAtLeast(0.001f)) * clip.speed).roundToLong()
                    val minEnd = dragTrimStartMs + (TimelineReducer.MIN_CLIP_DURATION_MS * clip.speed).roundToLong()
                    val maxEnd = clip.sourceDurationMs.coerceAtLeast(minEnd)
                    dragTrimEndMs = (dragTrimEndMs + deltaSourceMs).coerceIn(minEnd, maxEnd)
                },
                onDragEnd = {
                    isTrimming = false
                    onTrimCommit(clip.id, dragTrimStartMs, dragTrimEndMs)
                },
            )
        }
        if (clip.keyframes.hasAnyKeyframe) {
            ClipKeyframeDiamondsOverlay(
                clip = clip,
                pxPerMs = pxPerMs,
                isSelected = isSelected,
                onSelectClip = onSelect,
                onJumpToPlayhead = onJumpToPlayhead,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Glowing Electric Cyan diamond markers rendered directly on top of a timeline clip
 * at every distinct keyframe timestamp. Tapping jumps the playhead directly to that keyframe.
 */
@Composable
private fun ClipKeyframeDiamondsOverlay(
    clip: TimelineClip,
    pxPerMs: Float,
    isSelected: Boolean,
    onSelectClip: () -> Unit,
    onJumpToPlayhead: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val density = LocalDensity.current
    val timestamps = remember(clip.keyframes) { clip.keyframes.distinctTimestampsMs() }
    val hitHalfPx = with(density) { 12.dp.roundToPx() }
    val visualSize = if (isSelected) 9.dp else 7.dp
    val glowSize = if (isSelected) 16.dp else 12.dp

    Box(modifier = modifier) {
        timestamps.forEach { offsetMs ->
            val clampedOffset = offsetMs.coerceIn(0L, clip.durationMs.coerceAtLeast(0L))
            val xPx = (clampedOffset * pxPerMs).roundToInt()
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(x = xPx - hitHalfPx, y = 0) }
                    .minimumInteractiveComponentSize()
                    .size(24.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, radius = 14.dp, color = colors.cyan.copy(alpha = 0.35f)),
                        role = Role.Button,
                        onClick = {
                            onSelectClip()
                            onJumpToPlayhead(clip.startTimeMs + clampedOffset)
                        },
                    )
                    .semantics { contentDescription = "Keyframe at ${clampedOffset}ms" }
                    .testTag("keyframe_diamond_${clip.id}_$offsetMs"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(glowSize)
                        .graphicsLayer { rotationZ = 45f }
                        .background(colors.cyan.copy(alpha = if (isSelected) 0.28f else 0.16f)),
                )
                Box(
                    modifier = Modifier
                        .size(visualSize)
                        .graphicsLayer { rotationZ = 45f }
                        .background(colors.cyan)
                        .border(width = 0.9.dp, color = colors.trueBlack),
                )
            }
        }
    }
}

@Composable
private fun TrimHandleGrip(
    isLeft: Boolean,
    modifier: Modifier = Modifier,
    handleColor: Color = FrameFlowThemeTokens.colors.cyan,
    onDragDeltaPx: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    val shape = if (isLeft) {
        RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)
    } else {
        RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp)
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(TimelineConstants.TRIM_HANDLE_VISUAL_WIDTH + 6.dp)
            .pointerInput(isLeft) {
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDeltaPx(dragAmount.x)
                    },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                )
            },
        contentAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(TimelineConstants.TRIM_HANDLE_VISUAL_WIDTH)
                .clip(shape)
                .background(handleColor),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.trueBlack.copy(alpha = 0.78f)),
            )
        }
    }
}

@Composable
private fun TransitionDiamondMarker(
    transition: TimelineTransition,
    seamTimeMs: Long,
    pxPerMs: Float,
    laneHeight: Dp,
    onClick: () -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    val isActive = transition.type != TransitionType.CUT
    val density = LocalDensity.current
    val markerHalfPx = with(density) { 12.dp.roundToPx() }
    val seamX = (seamTimeMs * pxPerMs).roundToInt()
    val laneCenterY = with(density) { (laneHeight / 2).roundToPx() }
    val icon = if (isActive) transitionIconFor(transition.type.category) else Icons.Rounded.Add

    Box(
        modifier = Modifier
            .offset { IntOffset(x = seamX - markerHalfPx, y = laneCenterY - markerHalfPx) }
            .minimumInteractiveComponentSize()
            .size(24.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 16.dp, color = colors.cyan.copy(alpha = 0.25f)),
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "Transition ${transition.type.label}" }
            .testTag("transition_marker_${transition.fromClipId}_${transition.toClipId}"),
        contentAlignment = Alignment.Center,
    ) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(colors.cyan.copy(alpha = 0.26f)),
            )
        }
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isActive) colors.cyan else colors.charcoalElevated)
                .border(
                    width = 1.dp,
                    color = if (isActive) colors.trueBlack else colors.hairlineStrong,
                    shape = RoundedCornerShape(4.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) colors.trueBlack else colors.textSecondary,
                modifier = Modifier.size(11.dp),
            )
        }
    }
}

/**
 * Global FX effects track rendered above video lanes showing colored rounded bars
 * spanning each effect's active [startTimeMs, endTimeMs] range.
 */
@Composable
fun GlobalEffectsTrackLane(
    effects: List<EffectSpec>,
    trackWidthDp: Dp,
    pxPerMs: Float,
    onSelectEffect: (EffectSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    Box(
        modifier = modifier
            .width(trackWidthDp)
            .height(26.dp)
            .testTag("global_effects_track_lane"),
    ) {
        effects.forEach { effect ->
            val accent = when (effect.type.category) {
                EffectCategory.RETRO -> colors.textAccent
                EffectCategory.GLITCH -> colors.overlayAccent
                EffectCategory.LIGHT -> colors.cyan
                EffectCategory.BLUR -> colors.videoAccent
                EffectCategory.TRENDING -> colors.cyan
            }
            val startPx = (effect.startTimeMs * pxPerMs).roundToInt()
            val widthPx = (effect.durationMs.coerceAtLeast(250L) * pxPerMs).roundToInt().coerceAtLeast(36)
            val widthDp = with(LocalDensity.current) { widthPx.toDp() }

            Row(
                modifier = Modifier
                    .offset { IntOffset(x = startPx, y = 0) }
                    .minimumInteractiveComponentSize()
                    .width(widthDp)
                    .height(22.dp)
                    .align(Alignment.CenterStart)
                    .clip(RoundedCornerShape(5.dp))
                    .background(accent.copy(alpha = 0.24f))
                    .border(
                        width = 0.9.dp,
                        color = accent.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(5.dp),
                    )
                    .clickable(
                        role = Role.Button,
                        onClick = { onSelectEffect(effect) },
                    )
                    .padding(horizontal = 5.dp)
                    .testTag("global_effect_bar_${effect.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = effect.type.label,
                    style = ClipBadgeTextStyle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Compact floating track pill pinned softly on the far left of a track row.
 * Tapping toggles inline Mute / Solo / Lock chips without stealing width from the centered playhead.
 */
@Composable
fun FloatingTrackControlBadge(
    track: TimelineTrack,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onToggleLock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val accent = when (track.type) {
        TrackType.VIDEO -> colors.videoAccent
        TrackType.AUDIO -> colors.audioAccent
        TrackType.OVERLAY -> colors.overlayAccent
    }
    val hasActiveState = track.isMuted || track.isSolo || track.isLocked

    Row(
        modifier = modifier
            .padding(start = 6.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(colors.glassScrim)
            .border(
                width = 0.75.dp,
                color = if (hasActiveState) accent.copy(alpha = 0.65f) else colors.glassBorder,
                shape = RoundedCornerShape(7.dp),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = accent.copy(alpha = 0.2f)),
                    role = Role.Button,
                    onClick = onToggleExpand,
                )
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("track_badge_${track.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = track.label,
                    style = TrackBadgeLabelStyle,
                    color = accent,
                    maxLines = 1,
                )
                if (hasActiveState) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(if (track.isLocked) MaterialTheme.colorScheme.error else colors.cyan),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(role = Role.Button, onClick = onToggleMute)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("track_mute_${track.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (track.isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = if (track.isMuted) "Unmute ${track.label}" else "Mute ${track.label}",
                        tint = if (track.isMuted) MaterialTheme.colorScheme.error else colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(role = Role.Button, onClick = onToggleSolo)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("track_solo_${track.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "S",
                        style = TrackBadgeLabelStyle,
                        color = if (track.isSolo) colors.cyan else colors.textSecondary,
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(role = Role.Button, onClick = onToggleLock)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("track_lock_${track.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (track.isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                        contentDescription = if (track.isLocked) "Unlock ${track.label}" else "Lock ${track.label}",
                        tint = if (track.isLocked) MaterialTheme.colorScheme.error else colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}
