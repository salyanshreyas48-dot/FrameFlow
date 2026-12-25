package com.example.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.SpeedCurveCodec
import com.example.domain.model.SpeedCurvePoint
import com.example.domain.model.SpeedCurvePreset
import com.example.domain.model.TimelineClip
import com.example.domain.timeline.TimelineReducer
import com.example.ui.theme.FrameFlowThemeTokens
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToLong

// Piecewise anchors so 0.1x..2.0x occupies ~55% of the ruler for smooth slow-mo precision, up to 10.0x.
private val SPEED_ANCHORS = listOf(
    0.00f to 0.1f,
    0.20f to 0.5f,
    0.38f to 1.0f,
    0.58f to 2.0f,
    0.80f to 5.0f,
    1.00f to 10.0f,
)

private val SPEED_DETENTS = listOf(
    RulerDetent(0.20f, "0.5x"),
    RulerDetent(0.38f, "1.0x"),
    RulerDetent(0.58f, "2.0x"),
    RulerDetent(0.80f, "5.0x"),
)

private fun speedToFraction(speed: Float): Float {
    val s = speed.coerceIn(0.1f, 10.0f)
    for (i in 0 until SPEED_ANCHORS.lastIndex) {
        val (f0, v0) = SPEED_ANCHORS[i]
        val (f1, v1) = SPEED_ANCHORS[i + 1]
        if (s <= v1) {
            val t = (s - v0) / (v1 - v0)
            return f0 + t * (f1 - f0)
        }
    }
    return 1f
}

private fun fractionToSpeed(fraction: Float): Float {
    val f = fraction.coerceIn(0f, 1f)
    for (i in 0 until SPEED_ANCHORS.lastIndex) {
        val (f0, v0) = SPEED_ANCHORS[i]
        val (f1, v1) = SPEED_ANCHORS[i + 1]
        if (f <= f1) {
            val t = (f - f0) / (f1 - f0)
            return (v0 + t * (v1 - v0)).coerceIn(0.1f, 10.0f)
        }
    }
    return 10.0f
}

private val CURVE_PRESET_PILLS = listOf(
    SpeedCurvePreset.NONE,
    SpeedCurvePreset.MONTAGE,
    SpeedCurvePreset.BULLET,
    SpeedCurvePreset.JUMP_CUT,
    SpeedCurvePreset.SMOOTH_OUT,
)

@Composable
fun SpeedSheet(
    clip: TimelineClip,
    enabled: Boolean,
    onDraftChange: (TimelineClip) -> Unit,
    onConfirm: (TimelineClip) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    var draftClip by remember(clip.id) { mutableStateOf(clip) }
    var selectedTab by remember(clip.id) {
        mutableIntStateOf(if (clip.hasActiveSpeedCurve) 1 else 0)
    }

    // Push live draft changes immediately to the composition & timeline preview
    LaunchedEffect(draftClip) {
        onDraftChange(draftClip)
    }

    fun applyNormalSpeed(newSpeed: Float) {
        val safeSpeed = (kotlin.math.round(newSpeed * 10f) / 10f).coerceIn(0.1f, 10.0f)
        val sourceSpan = (draftClip.trimEndMs - draftClip.trimStartMs).coerceAtLeast(100L)
        val nextDuration = (sourceSpan / safeSpeed).roundToLong().coerceAtLeast(TimelineReducer.MIN_CLIP_DURATION_MS)
        draftClip = draftClip.copy(
            speed = safeSpeed,
            speedCurvePreset = SpeedCurvePreset.NONE,
            speedCurvePoints = "",
            durationMs = nextDuration,
        )
    }

    fun applyCurvePoints(preset: SpeedCurvePreset, points: List<SpeedCurvePoint>) {
        val normalized = points.sortedBy { it.x }
        val encoded = if (preset == SpeedCurvePreset.NONE) "" else SpeedCurveCodec.encode(normalized)
        val avgSpeed = if (preset == SpeedCurvePreset.NONE) {
            draftClip.speed.coerceIn(0.1f, 10.0f)
        } else {
            normalized.map { it.speed }.average().toFloat().coerceIn(0.2f, 5.0f)
        }
        val sourceSpan = (draftClip.trimEndMs - draftClip.trimStartMs).coerceAtLeast(100L)
        val nextDuration = (sourceSpan / avgSpeed).roundToLong().coerceAtLeast(TimelineReducer.MIN_CLIP_DURATION_MS)
        draftClip = draftClip.copy(
            speedCurvePreset = preset,
            speedCurvePoints = encoded,
            durationMs = nextDuration,
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.obsidian)
            .testTag("speed_contextual_sheet"),
    ) {
        ContextualSheetHeader(
            title = stringResource(R.string.sheet_title_speed),
            enabled = enabled,
            onReset = {
                val sourceSpan = (draftClip.trimEndMs - draftClip.trimStartMs).coerceAtLeast(100L)
                draftClip = draftClip.copy(
                    speed = 1.0f,
                    keepPitch = true,
                    speedCurvePreset = SpeedCurvePreset.NONE,
                    speedCurvePoints = "",
                    durationMs = sourceSpan.coerceAtLeast(TimelineReducer.MIN_CLIP_DURATION_MS),
                )
            },
            onConfirm = { onConfirm(draftClip) },
            testTagPrefix = "speed_sheet",
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Segmented Normal / Curve tab strip + right-aligned Keep Pitch toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContextualSegmentedTabs(
                    labels = listOf(
                        stringResource(R.string.speed_tab_normal),
                        stringResource(R.string.speed_tab_curve),
                    ),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    testTagPrefix = "speed_tab",
                )

                ContextualPillChip(
                    label = stringResource(R.string.speed_keep_pitch),
                    selected = draftClip.keepPitch,
                    enabled = enabled,
                    onClick = {
                        draftClip = draftClip.copy(keepPitch = !draftClip.keepPitch)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = if (draftClip.keepPitch) colors.cyan else colors.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    modifier = Modifier.testTag("speed_keep_pitch_chip"),
                )
            }

            if (selectedTab == 0) {
                // Normal continuous speed ruler (0.1x .. 10.0x) with magnetic detents
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "${String.format(Locale.US, "%.1f", draftClip.speed)}x",
                        style = ContextualTabularValueStyle.copy(fontSize = 22.sp),
                        color = colors.cyan,
                        modifier = Modifier.testTag("speed_readout_text"),
                    )
                    Text(
                        text = "${String.format(Locale.US, "%.2f", draftClip.durationMs / 1000f)}s duration",
                        style = ContextualMicroTickStyle.copy(fontSize = 10.sp),
                        color = colors.textTertiary,
                    )
                    PrecisionRulerSlider(
                        fraction = speedToFraction(draftClip.speed),
                        onFractionChange = { f -> applyNormalSpeed(fractionToSpeed(f)) },
                        enabled = enabled,
                        tickCount = 50,
                        detents = SPEED_DETENTS,
                        magnetThreshold = 0.028f,
                        testTag = "speed_normal_ruler",
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            } else {
                // Curve preset pills + interactive 5-point Cubic Bezier editor
                val activePoints = remember(draftClip.speedCurvePoints, draftClip.speedCurvePreset) {
                    if (draftClip.speedCurvePoints.isNotBlank()) {
                        SpeedCurveCodec.decode(draftClip.speedCurvePoints)
                    } else {
                        SpeedCurvePreset.defaultPointsFor(draftClip.speedCurvePreset)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CURVE_PRESET_PILLS.forEach { preset ->
                        ContextualPillChip(
                            label = preset.label,
                            selected = draftClip.speedCurvePreset == preset,
                            enabled = enabled,
                            onClick = {
                                applyCurvePoints(preset, SpeedCurvePreset.defaultPointsFor(preset))
                            },
                            modifier = Modifier.testTag("speed_curve_preset_${preset.name}"),
                        )
                    }
                }

                SpeedCurveGraphEditor(
                    points = activePoints,
                    enabled = enabled,
                    onPointsChanged = { updated ->
                        applyCurvePoints(SpeedCurvePreset.CUSTOM, updated)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }
}

/**
 * Interactive Compose Canvas Cubic Bezier speed curve editor with 5 draggable control points
 * clamped between 0.2x and 5.0x.
 */
@Composable
private fun SpeedCurveGraphEditor(
    points: List<SpeedCurvePoint>,
    enabled: Boolean,
    onPointsChanged: (List<SpeedCurvePoint>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val textMeasurer = rememberTextMeasurer()
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    var activeIndex by remember { mutableIntStateOf(-1) }
    var localPoints by remember(points) { mutableStateOf(points) }

    val minSpeed = 0.2f
    val maxSpeed = 5.0f

    fun speedToNormY(speed: Float): Float =
        1f - ((speed - minSpeed) / (maxSpeed - minSpeed)).coerceIn(0f, 1f)

    fun normYToSpeed(normY: Float): Float =
        (minSpeed + (1f - normY.coerceIn(0f, 1f)) * (maxSpeed - minSpeed)).coerceIn(minSpeed, maxSpeed)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.trueBlack.copy(alpha = 0.72f))
            .border(0.75.dp, colors.hairline, RoundedCornerShape(10.dp))
            .onSizeChanged { canvasSize = it }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val padX = 18.dp.toPx()
                        val padY = 14.dp.toPx()
                        val usableW = (canvasSize.width - padX * 2f).coerceAtLeast(1f)
                        val usableH = (canvasSize.height - padY * 2f).coerceAtLeast(1f)

                        var bestIdx = -1
                        var bestDist = 36.dp.toPx()
                        localPoints.forEachIndexed { idx, pt ->
                            val px = padX + pt.x * usableW
                            val py = padY + speedToNormY(pt.speed) * usableH
                            val dist = hypot(startOffset.x - px, startOffset.y - py)
                            if (dist < bestDist) {
                                bestDist = dist
                                bestIdx = idx
                            }
                        }
                        activeIndex = bestIdx
                    },
                    onDrag = { change, _ ->
                        val idx = activeIndex
                        if (idx !in localPoints.indices) return@detectDragGestures
                        change.consume()

                        val padX = 18.dp.toPx()
                        val padY = 14.dp.toPx()
                        val usableW = (canvasSize.width - padX * 2f).coerceAtLeast(1f)
                        val usableH = (canvasSize.height - padY * 2f).coerceAtLeast(1f)

                        val rawX = ((change.position.x - padX) / usableW).coerceIn(0f, 1f)
                        val rawY = ((change.position.y - padY) / usableH).coerceIn(0f, 1f)

                        val clampedX = when (idx) {
                            0 -> 0f
                            localPoints.lastIndex -> 1f
                            else -> rawX.coerceIn(
                                localPoints[idx - 1].x + 0.06f,
                                localPoints[idx + 1].x - 0.06f,
                            )
                        }
                        val nextSpeed = normYToSpeed(rawY)

                        val updated = localPoints.toMutableList().apply {
                            this[idx] = SpeedCurvePoint(clampedX, nextSpeed)
                        }
                        localPoints = updated
                        onPointsChanged(updated)
                    },
                    onDragEnd = { activeIndex = -1 },
                    onDragCancel = { activeIndex = -1 },
                )
            }
            .testTag("speed_curve_canvas"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padX = 18.dp.toPx()
            val padY = 14.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val usableH = (size.height - padY * 2f).coerceAtLeast(1f)

            // Reference dashed line at 1.0x
            val oneXY = padY + speedToNormY(1.0f) * usableH
            drawLine(
                color = colors.hairlineStrong,
                start = Offset(padX, oneXY),
                end = Offset(padX + usableW, oneXY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
            )

            // Subtle top/bottom labels (5.0x / 1.0x / 0.2x)
            listOf(5.0f to "5x", 1.0f to "1x", 0.2f to "0.2x").forEach { (spd, txt) ->
                val y = padY + speedToNormY(spd) * usableH
                val labelLayout = textMeasurer.measure(
                    text = txt,
                    style = ContextualMicroTickStyle.copy(color = colors.textTertiary.copy(alpha = 0.7f)),
                )
                drawText(
                    textLayoutResult = labelLayout,
                    topLeft = Offset(
                        x = 4.dp.toPx(),
                        y = (y - labelLayout.size.height / 2f).coerceIn(0f, size.height - labelLayout.size.height),
                    ),
                )
            }

            if (localPoints.size >= 2) {
                val coords = localPoints.map { pt ->
                    Offset(
                        x = padX + pt.x * usableW,
                        y = padY + speedToNormY(pt.speed) * usableH,
                    )
                }

                // Smooth horizontal-tangent cubic Bezier curve through all 5 control points
                val strokePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 0 until coords.lastIndex) {
                        val p0 = coords[i]
                        val p1 = coords[i + 1]
                        val midX = (p0.x + p1.x) / 2f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(strokePath)
                    lineTo(coords.last().x, size.height - padY * 0.4f)
                    lineTo(coords.first().x, size.height - padY * 0.4f)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(colors.cyan.copy(alpha = 0.24f), colors.cyan.copy(alpha = 0.02f)),
                    ),
                )

                drawPath(
                    path = strokePath,
                    color = colors.cyan,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )

                // Control point nodes
                coords.forEachIndexed { idx, offset ->
                    val isDragging = idx == activeIndex
                    if (isDragging) {
                        drawCircle(
                            color = colors.cyan.copy(alpha = 0.24f),
                            radius = 12.dp.toPx(),
                            center = offset,
                        )
                    }
                    drawCircle(
                        color = colors.trueBlack,
                        radius = 6.dp.toPx(),
                        center = offset,
                    )
                    drawCircle(
                        color = if (isDragging) colors.textPrimary else colors.cyan,
                        radius = if (isDragging) 5.5.dp.toPx() else 4.2.dp.toPx(),
                        center = offset,
                    )
                }
            }
        }

        // Live active point readout pill
        if (activeIndex in localPoints.indices) {
            val pt = localPoints[activeIndex]
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.glassScrim)
                    .border(0.5.dp, colors.cyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "${String.format(Locale.US, "%.2f", pt.speed)}x",
                    style = ContextualMicroTickStyle,
                    color = colors.cyan,
                )
            }
        }
    }
}
