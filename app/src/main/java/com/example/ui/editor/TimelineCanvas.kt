package com.example.ui.editor

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.EffectSpec
import com.example.domain.model.TimelineState
import com.example.domain.model.TimelineTransition
import com.example.domain.model.TrackType
import com.example.ui.components.StudioHairlineDivider
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val RulerTimestampStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 9.5.sp,
    lineHeight = 11.sp,
    letterSpacing = 0.sp,
    fontFeatureSettings = "tnum",
)

/**
 * High-performance custom Jetpack Compose multi-track NLE timeline with:
 * - Permanently centered fixed 2.dp Electric Cyan playhead with diamond cap
 * - Half-viewport left/right padding so 00:00.00 sits directly under the playhead
 * - Two-finger pinch-to-zoom (15.dp/s..320.dp/s) anchored at the playhead timestamp
 * - Throttled bidirectional sync between Media3 playback and horizontal scroll/fling
 * - 60fps Canvas time ruler with adaptive tick density and viewport culling
 */
@Composable
fun ZoomableTimelinePanel(
    timeline: TimelineState,
    playheadMs: Long,
    selectedClipId: Long?,
    zoomScale: Float,
    snapEnabled: Boolean,
    isPlaying: Boolean = false,
    onZoomChange: (Float) -> Unit,
    onScrubPlayhead: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    onSelectClip: (Long?) -> Unit,
    onTrimClip: (clipId: Long, newTrimStartMs: Long, newTrimEndMs: Long) -> Unit,
    onSelectTransition: (TimelineTransition) -> Unit = {},
    onSelectGlobalEffect: (EffectSpec) -> Unit = {},
    onToggleTrackMute: (trackId: Long) -> Unit,
    onToggleTrackSolo: (trackId: Long) -> Unit,
    onToggleTrackLock: (trackId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val horizontalScrollState = rememberScrollState()
    val verticalScrollState = rememberScrollState()
    val isDragged by horizontalScrollState.interactionSource.collectIsDraggedAsState()

    val dpPerSecond = TimelineConstants.dpPerSecondForZoom(zoomScale)
    val pxPerMs = with(density) { (dpPerSecond.dp / 1_000f).toPx() }.coerceAtLeast(0.001f)
    val snapThresholdMs = with(density) {
        (TimelineConstants.SNAP_THRESHOLD_DP.dp.toPx() / pxPerMs).roundToLong()
    }

    val totalDurationMs = timeline.totalDurationMs.coerceAtLeast(0L)
    val scrollableDurationMs = maxOf(totalDurationMs, 1_000L)
    val contentWidthDp: Dp = (dpPerSecond * (scrollableDurationMs / 1_000f)).dp

    val snapTargetsMs = remember(timeline.tracks, totalDurationMs) {
        buildSet {
            add(0L)
            add(totalDurationMs)
            timeline.tracks.forEach { track ->
                track.clips.forEach { clip ->
                    add(clip.startTimeMs)
                    add(clip.endTimeMs)
                }
            }
        }
    }

    val anySoloActive = remember(timeline.tracks) { timeline.tracks.any { it.isSolo } }

    var activeSnapLineMs by remember { mutableStateOf<Long?>(null) }
    var expandedTrackBadgeId by remember { mutableStateOf<Long?>(null) }
    var isPinching by remember { mutableStateOf(false) }
    var pinchAnchorMs by remember { mutableLongStateOf(0L) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var lastThrottledScrubTime by remember { mutableLongStateOf(0L) }

    val latestZoomScale by rememberUpdatedState(zoomScale)
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestTotalDurationMs by rememberUpdatedState(totalDurationMs)
    val latestSnapEnabled by rememberUpdatedState(snapEnabled)
    val latestSnapTargets by rememberUpdatedState(snapTargetsMs)
    val latestSnapThresholdMs by rememberUpdatedState(snapThresholdMs)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)
    val latestOnScrubPlayhead by rememberUpdatedState(onScrubPlayhead)
    val latestOnScrubFinished by rememberUpdatedState(onScrubFinished)

    fun resolveSnappedMs(rawMs: Long): Long {
        val clamped = rawMs.coerceIn(0L, latestTotalDurationMs.coerceAtLeast(0L))
        if (!latestSnapEnabled) {
            activeSnapLineMs = null
            return clamped
        }
        val nearest = latestSnapTargets.minByOrNull { abs(it - clamped) }
        return if (nearest != null && abs(nearest - clamped) <= latestSnapThresholdMs) {
            activeSnapLineMs = nearest
            nearest
        } else {
            activeSnapLineMs = null
            clamped
        }
    }

    // Re-anchor horizontal scroll position during pinch-zoom so the frame under the playhead never drifts
    LaunchedEffect(pxPerMs, isPinching) {
        if (isPinching) {
            isProgrammaticScroll = true
            val targetPx = (pinchAnchorMs * pxPerMs).roundToInt()
                .coerceIn(0, horizontalScrollState.maxValue.coerceAtLeast(0))
            horizontalScrollState.scrollTo(targetPx)
            isProgrammaticScroll = false
        }
    }

    // Playback -> Timeline auto-scroll (smoothly glides timeline underneath the fixed center playhead)
    LaunchedEffect(playheadMs, pxPerMs, isPlaying) {
        if (isPinching || isDragged) return@LaunchedEffect
        if (isPlaying || !horizontalScrollState.isScrollInProgress) {
            val targetPx = (playheadMs * pxPerMs).roundToInt()
                .coerceIn(0, horizontalScrollState.maxValue.coerceAtLeast(0))
            if (abs(horizontalScrollState.value - targetPx) > 1) {
                isProgrammaticScroll = true
                try {
                    horizontalScrollState.scrollTo(targetPx)
                } finally {
                    isProgrammaticScroll = false
                }
            }
        }
    }

    // Timeline Scroll/Fling -> Media3 Player (throttled ~40ms while moving, exact seek on settle)
    LaunchedEffect(horizontalScrollState) {
        var wasScrolling = false
        snapshotFlow { horizontalScrollState.value to horizontalScrollState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (scrollPx, inProgress) ->
                if (isProgrammaticScroll || isPinching) {
                    wasScrolling = inProgress
                    return@collect
                }
                if (latestIsPlaying && !inProgress && !isDragged) {
                    wasScrolling = false
                    return@collect
                }

                val rawMs = (scrollPx / latestPxPerMs).roundToLong()
                if (inProgress) {
                    wasScrolling = true
                    val snappedMs = resolveSnappedMs(rawMs)
                    val now = SystemClock.uptimeMillis()
                    if (now - lastThrottledScrubTime >= TimelineConstants.SCRUB_THROTTLE_MS) {
                        lastThrottledScrubTime = now
                        latestOnScrubPlayhead(snappedMs)
                    }
                } else if (wasScrolling) {
                    wasScrolling = false
                    val settledMs = resolveSnappedMs(rawMs)
                    activeSnapLineMs = null
                    lastThrottledScrubTime = SystemClock.uptimeMillis()
                    latestOnScrubFinished(settledMs)
                }
            }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.trueBlack)
            .pointerInput(Unit) {
                awaitEachGesture {
                    var pinchStarted = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            if (!pinchStarted) {
                                pinchStarted = true
                                isPinching = true
                                pinchAnchorMs = (horizontalScrollState.value / latestPxPerMs)
                                    .roundToLong()
                                    .coerceIn(0L, latestTotalDurationMs.coerceAtLeast(0L))
                            }
                            val zoomFactor = event.calculateZoom()
                            if (abs(zoomFactor - 1f) > 0.008f) {
                                val nextZoom = (latestZoomScale * zoomFactor)
                                    .coerceIn(TimelineConstants.MIN_ZOOM_SCALE, TimelineConstants.MAX_ZOOM_SCALE)
                                latestOnZoomChange(nextZoom)
                                event.changes.forEach { it.consume() }
                            }
                        } else if (pinchStarted && pressedCount == 0) {
                            pinchStarted = false
                            isPinching = false
                            break
                        }
                        if (pressedCount == 0) {
                            if (pinchStarted) isPinching = false
                            break
                        }
                    }
                }
            }
            .testTag("zoomable_timeline_panel"),
    ) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val halfViewportDp = maxWidth / 2

        val orderedTracks = remember(timeline.tracks) {
            timeline.tracks.sortedWith(
                compareBy<com.example.domain.model.TimelineTrack> {
                    when (it.type) {
                        TrackType.OVERLAY -> 0
                        TrackType.VIDEO -> 1
                        TrackType.AUDIO -> 2
                    }
                }.thenBy { it.orderIndex },
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Top 24.dp Canvas Time Ruler scrolling in lockstep with tracks
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TimelineConstants.RULER_HEIGHT)
                    .background(colors.trueBlack)
                    .horizontalScroll(horizontalScrollState, enabled = !isPinching)
                    .pointerInput(pxPerMs, totalDurationMs, snapEnabled) {
                        val halfPadPx = viewportWidthPx / 2f
                        detectTapGestures { offset ->
                            val localTrackX = (offset.x - halfPadPx).coerceAtLeast(0f)
                            val tappedMs = resolveSnappedMs((localTrackX / pxPerMs).roundToLong())
                            val targetPx = (tappedMs * pxPerMs).roundToInt()
                                .coerceIn(0, horizontalScrollState.maxValue.coerceAtLeast(0))
                            scope.launch {
                                isProgrammaticScroll = true
                                try {
                                    horizontalScrollState.animateScrollTo(targetPx)
                                } finally {
                                    isProgrammaticScroll = false
                                }
                                activeSnapLineMs = null
                                onScrubFinished(tappedMs)
                            }
                        }
                    }
                    .testTag("timeline_ruler"),
            ) {
                Box(
                    modifier = Modifier
                        .padding(start = halfViewportDp, end = halfViewportDp)
                        .width(contentWidthDp)
                        .fillMaxHeight(),
                ) {
                    AdaptiveTimeRulerCanvas(
                        canvasDurationMs = scrollableDurationMs,
                        dpPerSecond = dpPerSecond,
                        pxPerMs = pxPerMs,
                        scrollPx = horizontalScrollState.value,
                        viewportWidthPx = viewportWidthPx,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            StudioHairlineDivider(modifier = Modifier.fillMaxWidth())

            // 2. Vertically scrollable multi-track viewport with left-edge floating track controls
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(verticalScrollState),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(horizontalScrollState, enabled = !isPinching)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                expandedTrackBadgeId = null
                                onSelectClip(null)
                            },
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .padding(start = halfViewportDp, end = halfViewportDp, top = 8.dp, bottom = 52.dp)
                            .width(contentWidthDp),
                        verticalArrangement = Arrangement.spacedBy(TimelineConstants.TRACK_LANE_SPACING),
                    ) {
                        if (timeline.globalEffects.isNotEmpty()) {
                            GlobalEffectsTrackLane(
                                effects = timeline.globalEffects,
                                trackWidthDp = contentWidthDp,
                                pxPerMs = pxPerMs,
                                onSelectEffect = { effect ->
                                    onSelectGlobalEffect(effect)
                                },
                            )
                        }
                        if (orderedTracks.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(TimelineConstants.VIDEO_TRACK_HEIGHT),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = "No tracks",
                                    color = colors.textTertiary,
                                    fontSize = 11.sp,
                                )
                            }
                        } else {
                            orderedTracks.forEach { track ->
                                TimelineTrackLane(
                                    track = track,
                                    trackWidthDp = contentWidthDp,
                                    dpPerSecond = dpPerSecond,
                                    pxPerMs = pxPerMs,
                                    selectedClipId = selectedClipId,
                                    anySoloActive = anySoloActive,
                                    onSelectClip = onSelectClip,
                                    onTrimClip = onTrimClip,
                                    onSelectTransition = onSelectTransition,
                                    onJumpToPlayhead = { targetMs ->
                                        val clamped = targetMs.coerceIn(0L, totalDurationMs.coerceAtLeast(0L))
                                        val targetPx = (clamped * pxPerMs).roundToInt()
                                            .coerceIn(0, horizontalScrollState.maxValue.coerceAtLeast(0))
                                        scope.launch {
                                            isProgrammaticScroll = true
                                            try {
                                                horizontalScrollState.animateScrollTo(targetPx)
                                            } finally {
                                                isProgrammaticScroll = false
                                            }
                                            onScrubFinished(clamped)
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // Active snap guide highlight inside scrollable content space
                    activeSnapLineMs?.let { snapMs ->
                        val snapX = (snapMs * pxPerMs).roundToInt()
                        val halfPadPx = (viewportWidthPx / 2f).roundToInt()
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(x = halfPadPx + snapX, y = 0) }
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(colors.cyan.copy(alpha = 0.55f)),
                        )
                    }
                }

                // Floating compact track pills pinned to far-left edge (never shifts centered playhead!)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 8.dp, bottom = 52.dp),
                    verticalArrangement = Arrangement.spacedBy(TimelineConstants.TRACK_LANE_SPACING),
                ) {
                    if (timeline.globalEffects.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .height(26.dp)
                                .padding(start = 6.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = "FX",
                                color = colors.cyan,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .background(colors.glassScrim, RoundedCornerShape(6.dp))
                                    .border(0.75.dp, colors.cyan.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    orderedTracks.forEach { track ->
                        val laneHeight = when (track.type) {
                            TrackType.VIDEO -> TimelineConstants.VIDEO_TRACK_HEIGHT
                            TrackType.OVERLAY -> TimelineConstants.OVERLAY_TRACK_HEIGHT
                            TrackType.AUDIO -> TimelineConstants.AUDIO_TRACK_HEIGHT
                        }
                        Box(
                            modifier = Modifier.height(laneHeight),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            FloatingTrackControlBadge(
                                track = track,
                                expanded = expandedTrackBadgeId == track.id,
                                onToggleExpand = {
                                    expandedTrackBadgeId = if (expandedTrackBadgeId == track.id) null else track.id
                                },
                                onToggleMute = { onToggleTrackMute(track.id) },
                                onToggleSolo = { onToggleTrackSolo(track.id) },
                                onToggleLock = { onToggleTrackLock(track.id) },
                            )
                        }
                    }
                }
            }
        }

        // 3. Fixed Center Playhead: crisp 2.dp Electric Cyan vertical line + diamond cap at top
        FixedCenterPlayheadOverlay(
            color = colors.cyan,
            outlineColor = colors.trueBlack,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxHeight()
                .testTag("fixed_center_playhead"),
        )
    }
}

/**
 * 60fps Jetpack Compose Canvas time ruler with adaptive tick intervals and strict visible-window culling.
 */
@Composable
private fun AdaptiveTimeRulerCanvas(
    canvasDurationMs: Long,
    dpPerSecond: Float,
    pxPerMs: Float,
    scrollPx: Int,
    viewportWidthPx: Float,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val textMeasurer = rememberTextMeasurer()
    val tickSpec = remember(dpPerSecond) { computeRulerTickSpec(dpPerSecond) }

    Canvas(modifier = modifier) {
        val h = size.height
        val halfViewportPx = viewportWidthPx / 2f
        val visibleStartPx = (scrollPx - halfViewportPx - 120f).coerceAtLeast(0f)
        val visibleEndPx = (scrollPx + halfViewportPx + 120f).coerceAtMost(size.width)

        val firstMinorIndex = ((visibleStartPx / pxPerMs) / tickSpec.minorStepMs).toLong().coerceAtLeast(0L)
        val lastMinorIndex = ((visibleEndPx / pxPerMs) / tickSpec.minorStepMs).toLong() + 1L
        val maxTimeMs = canvasDurationMs

        val majorColor = colors.textSecondary.copy(alpha = 0.72f)
        val minorColor = colors.hairlineStrong
        val labelColor = colors.textTertiary
        val majorStroke = 1.dp.toPx()
        val minorStroke = 0.8.dp.toPx()

        for (idx in firstMinorIndex..lastMinorIndex) {
            val timeMs = idx * tickSpec.minorStepMs
            if (timeMs > maxTimeMs) break
            val x = timeMs * pxPerMs
            val isMajor = (timeMs % tickSpec.majorStepMs) == 0L

            if (isMajor) {
                drawLine(
                    color = majorColor,
                    start = Offset(x, h - 7.dp.toPx()),
                    end = Offset(x, h),
                    strokeWidth = majorStroke,
                )
                val labelText = formatRulerTimestamp(timeMs, tickSpec.showFractionalSeconds)
                val measured = textMeasurer.measure(
                    text = labelText,
                    style = RulerTimestampStyle.copy(color = labelColor),
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (x + 3.dp.toPx()).coerceAtLeast(0f),
                        y = 2.dp.toPx(),
                    ),
                )
            } else {
                // Crisp subtle sub-tick dot/line depending on zoom spacing
                val minorSpacingPx = tickSpec.minorStepMs * pxPerMs
                if (minorSpacingPx < 14.dp.toPx()) {
                    drawCircle(
                        color = minorColor,
                        radius = 1.dp.toPx(),
                        center = Offset(x, h - 3.dp.toPx()),
                    )
                } else {
                    drawLine(
                        color = minorColor,
                        start = Offset(x, h - 3.5.dp.toPx()),
                        end = Offset(x, h),
                        strokeWidth = minorStroke,
                    )
                }
            }
        }
    }
}

/**
 * Permanently centered 2.dp vertical Electric Cyan playhead with a crisp diamond/inverted-triangle cap.
 */
@Composable
private fun FixedCenterPlayheadOverlay(
    color: Color,
    outlineColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.width(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            modifier = Modifier
                .width(11.dp)
                .height(9.dp),
        ) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                // Inverted-triangle / diamond NLE cap
                moveTo(w / 2f, 0f)
                lineTo(w, h * 0.36f)
                lineTo(w / 2f, h)
                lineTo(0f, h * 0.36f)
                close()
            }
            drawPath(path = path, color = color)
            drawPath(path = path, color = outlineColor.copy(alpha = 0.7f), style = Stroke(width = 0.75.dp.toPx()))
        }

        // Crisp 2.dp vertical line running full timeline viewport height
        Spacer(
            modifier = Modifier
                .width(2.dp)
                .weight(1f)
                .background(color),
        )
    }
}
