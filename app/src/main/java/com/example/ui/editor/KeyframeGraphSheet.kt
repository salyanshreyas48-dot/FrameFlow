package com.example.ui.editor

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.EasingCurve
import com.example.domain.model.EasingType
import com.example.domain.model.KeyframeEvaluator
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.TimelineClip
import com.example.ui.theme.FrameFlowThemeTokens
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Obsidian bottom half-sheet containing an interactive Compose Canvas Cubic Bezier
 * easing curve editor with two draggable tangent handles and one-tap motion presets.
 */
@Composable
fun KeyframeGraphSheet(
    clip: TimelineClip,
    playheadMs: Long,
    enabled: Boolean,
    onDraftChange: (TimelineClip) -> Unit,
    onConfirm: (property: KeyframeProperty, targetOffsetMs: Long, easing: EasingCurve) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val localOffsetMs = (playheadMs - clip.startTimeMs).coerceIn(0L, clip.durationMs.coerceAtLeast(0L))

    val initialProperty = remember(clip.id) {
        KeyframeProperty.entries.firstOrNull { clip.keyframes.trackFor(it).isNotEmpty }
            ?: KeyframeProperty.SCALE
    }
    var selectedProperty by remember(clip.id) { mutableStateOf(initialProperty) }

    val activeTrack = clip.keyframes.trackFor(selectedProperty)
    val targetKeyframe = remember(activeTrack, localOffsetMs) {
        if (activeTrack.isEmpty) {
            null
        } else {
            activeTrack.findNear(localOffsetMs)
                ?: activeTrack.keyframes.lastOrNull { it.timeOffsetMs <= localOffsetMs }
                ?: activeTrack.keyframes.first()
        }
    }

    var workingCurve by remember(clip.id, selectedProperty, targetKeyframe?.timeOffsetMs) {
        mutableStateOf(targetKeyframe?.easing ?: EasingCurve.SMOOTH)
    }

    fun pushCurve(next: EasingCurve) {
        workingCurve = next
        if (targetKeyframe != null) {
            val updatedTrack = activeTrack.updateEasingNear(targetKeyframe.timeOffsetMs, next)
            val updatedClip = clip.copy(
                keyframes = clip.keyframes.withTrack(selectedProperty, updatedTrack),
            )
            onDraftChange(updatedClip)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.obsidian)
            .testTag("keyframe_graph_sheet"),
    ) {
        ContextualSheetHeader(
            title = stringResource(R.string.sheet_title_graphs),
            enabled = enabled,
            onReset = { pushCurve(EasingCurve.LINEAR) },
            onConfirm = {
                val offsetToCommit = targetKeyframe?.timeOffsetMs ?: localOffsetMs
                onConfirm(selectedProperty, offsetToCommit, workingCurve)
            },
            testTagPrefix = "graphs_sheet",
        )

        // Property strip + compact easing presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KeyframeProperty.entries.forEach { prop ->
                val hasTrack = clip.keyframes.trackFor(prop).isNotEmpty
                ContextualPillChip(
                    label = prop.shortLabel,
                    selected = prop == selectedProperty,
                    enabled = enabled,
                    onClick = { selectedProperty = prop },
                    leadingIcon = if (hasTrack) {
                        {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(colors.cyan),
                            )
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.testTag("graph_prop_${prop.name}"),
                )
            }
        }

        // Main editor row: interactive Bezier Canvas (left) + preset buttons & readout (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1.35f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.trueBlack)
                    .border(0.75.dp, colors.hairlineStrong, RoundedCornerShape(10.dp)),
            ) {
                CubicBezierCurveEditorCanvas(
                    curve = workingCurve,
                    enabled = enabled,
                    onCurveChange = { updated -> pushCurve(updated) },
                    modifier = Modifier.fillMaxSize(),
                )

                // Live tabular Bezier handle coordinates badge
                Text(
                    text = String.format(
                        Locale.US,
                        "(%.2f, %.2f) · (%.2f, %.2f)",
                        workingCurve.x1,
                        workingCurve.y1,
                        workingCurve.x2,
                        workingCurve.y2,
                    ),
                    style = ContextualMicroTickStyle.copy(fontSize = 8.5.sp),
                    color = colors.textSecondary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("bezier_readout"),
                )

                if (targetKeyframe == null) {
                    Text(
                        text = stringResource(R.string.graphs_no_keyframe_hint),
                        style = ContextualMicroTickStyle.copy(fontSize = 8.5.sp),
                        color = colors.textTertiary,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }

            // Presets column on the right for single-hand ergonomics
            Column(
                modifier = Modifier
                    .weight(0.65f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EasingCurve.EDITOR_PRESETS.forEach { preset ->
                    val isSelected = workingCurve.type == preset.type &&
                        abs(workingCurve.x1 - preset.x1) < 0.01f &&
                        abs(workingCurve.y1 - preset.y1) < 0.01f
                    ContextualPillChip(
                        label = preset.type.label,
                        selected = isSelected,
                        enabled = enabled,
                        onClick = { pushCurve(preset) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bezier_preset_${preset.type.name}"),
                    )
                }
            }
        }
    }
}

private enum class BezierHandle {
    NONE,
    P1,
    P2,
}

@Composable
private fun CubicBezierCurveEditorCanvas(
    curve: EasingCurve,
    enabled: Boolean,
    onCurveChange: (EasingCurve) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activeHandle by remember { mutableStateOf(BezierHandle.NONE) }

    val transition = rememberInfiniteTransition(label = "bezier_dot")
    val previewProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "bezier_progress",
    )

    val padXFrac = 0.11f
    val padTopFrac = 0.24f
    val padBottomFrac = 0.18f

    // Logical Y domain includes overshoot headroom (-0.35 .. 1.55)
    val yMin = -0.35f
    val yMax = 1.55f
    val ySpan = yMax - yMin

    fun toCanvas(bx: Float, by: Float, w: Float, h: Float): Offset {
        val left = w * padXFrac
        val usableW = w * (1f - padXFrac * 2f)
        val top = h * padTopFrac
        val usableH = h * (1f - padTopFrac - padBottomFrac)
        val px = left + bx * usableW
        val py = top + ((yMax - by) / ySpan) * usableH
        return Offset(px, py)
    }

    fun fromCanvas(pos: Offset, w: Float, h: Float): Pair<Float, Float> {
        val left = w * padXFrac
        val usableW = (w * (1f - padXFrac * 2f)).coerceAtLeast(1f)
        val top = h * padTopFrac
        val usableH = (h * (1f - padTopFrac - padBottomFrac)).coerceAtLeast(1f)
        val bx = ((pos.x - left) / usableW).coerceIn(0f, 1f)
        val by = (yMax - ((pos.y - top) / usableH) * ySpan).coerceIn(-0.45f, 1.65f)
        return bx to by
    }

    Canvas(
        modifier = modifier
            .onSizeChanged { canvasSize = it }
            .pointerInput(enabled, curve) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { start ->
                        val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                        val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                        val p1 = toCanvas(curve.x1, curve.y1, w, h)
                        val p2 = toCanvas(curve.x2, curve.y2, w, h)
                        val d1 = hypot(start.x - p1.x, start.y - p1.y)
                        val d2 = hypot(start.x - p2.x, start.y - p2.y)
                        val touchRadius = 42.dp.toPx()
                        activeHandle = when {
                            d1 <= d2 && d1 <= touchRadius -> BezierHandle.P1
                            d2 < d1 && d2 <= touchRadius -> BezierHandle.P2
                            else -> BezierHandle.NONE
                        }
                    },
                    onDrag = { change, _ ->
                        if (activeHandle == BezierHandle.NONE) return@detectDragGestures
                        change.consume()
                        val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                        val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                        val (bx, by) = fromCanvas(change.position, w, h)
                        val next = when (activeHandle) {
                            BezierHandle.P1 -> curve.copy(
                                type = EasingType.CUSTOM_BEZIER,
                                x1 = bx,
                                y1 = by,
                            )
                            BezierHandle.P2 -> curve.copy(
                                type = EasingType.CUSTOM_BEZIER,
                                x2 = bx,
                                y2 = by,
                            )
                            BezierHandle.NONE -> curve
                        }
                        onCurveChange(next)
                    },
                    onDragEnd = { activeHandle = BezierHandle.NONE },
                    onDragCancel = { activeHandle = BezierHandle.NONE },
                )
            }
            .testTag("bezier_curve_canvas"),
    ) {
        val w = size.width
        val h = size.height
        val p0 = toCanvas(0f, 0f, w, h)
        val p3 = toCanvas(1f, 1f, w, h)
        val topLeftUnit = toCanvas(0f, 1f, w, h)
        val bottomRightUnit = toCanvas(1f, 0f, w, h)
        val p1 = toCanvas(curve.x1, curve.y1, w, h)
        val p2 = toCanvas(curve.x2, curve.y2, w, h)

        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

        // Subtle unit grid (0..1 box)
        for (i in 0..4) {
            val f = i / 4f
            val gx = toCanvas(f, 0f, w, h).x
            drawLine(
                color = if (i == 0 || i == 4) colors.hairlineStrong else colors.hairline.copy(alpha = 0.65f),
                start = Offset(gx, topLeftUnit.y),
                end = Offset(gx, bottomRightUnit.y),
                strokeWidth = 0.75.dp.toPx(),
            )
            val gy = toCanvas(0f, f, w, h).y
            drawLine(
                color = if (i == 0 || i == 4) colors.hairlineStrong else colors.hairline.copy(alpha = 0.65f),
                start = Offset(topLeftUnit.x, gy),
                end = Offset(bottomRightUnit.x, gy),
                strokeWidth = 0.75.dp.toPx(),
            )
        }

        // Linear diagonal baseline
        drawLine(
            color = colors.textTertiary.copy(alpha = 0.32f),
            start = p0,
            end = p3,
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash,
        )

        // Sample evaluated curve path (accurately displays BOUNCE and OVERSHOOT curves too!)
        val samples = 64
        val curvePath = Path()
        for (i in 0..samples) {
            val t = i.toFloat() / samples.toFloat()
            val yVal = KeyframeEvaluator.applyEasing(t, curve)
            val pt = toCanvas(t, yVal, w, h)
            if (i == 0) curvePath.moveTo(pt.x, pt.y) else curvePath.lineTo(pt.x, pt.y)
        }

        // Soft cyan outer glow stroke
        drawPath(
            path = curvePath,
            color = colors.cyan.copy(alpha = 0.24f),
            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // Crisp primary Bezier stroke
        drawPath(
            path = curvePath,
            brush = Brush.horizontalGradient(
                colors = listOf(colors.cyan.copy(alpha = 0.85f), colors.cyan),
                startX = p0.x,
                endX = p3.x,
            ),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Tangent control lines from P0->P1 and P3->P2
        drawLine(
            color = colors.textSecondary.copy(alpha = 0.65f),
            start = p0,
            end = p1,
            strokeWidth = 1.1.dp.toPx(),
        )
        drawLine(
            color = colors.textSecondary.copy(alpha = 0.65f),
            start = p3,
            end = p2,
            strokeWidth = 1.1.dp.toPx(),
        )

        // Endpoint anchors P0 and P3
        drawCircle(color = colors.textPrimary, radius = 3.5.dp.toPx(), center = p0)
        drawCircle(color = colors.textPrimary, radius = 3.5.dp.toPx(), center = p3)

        // Animated preview dot riding the curve
        val dotY = KeyframeEvaluator.applyEasing(previewProgress, curve)
        val dotPt = toCanvas(previewProgress, dotY, w, h)
        drawCircle(color = colors.cyan.copy(alpha = 0.28f), radius = 7.dp.toPx(), center = dotPt)
        drawCircle(color = Color.White, radius = 3.dp.toPx(), center = dotPt)

        // Draggable tangent handles P1 and P2
        val h1Radius = if (activeHandle == BezierHandle.P1) 8.dp.toPx() else 6.5.dp.toPx()
        val h2Radius = if (activeHandle == BezierHandle.P2) 8.dp.toPx() else 6.5.dp.toPx()

        drawCircle(color = colors.trueBlack, radius = h1Radius + 1.5.dp.toPx(), center = p1)
        drawCircle(
            color = if (activeHandle == BezierHandle.P1) colors.cyan else colors.obsidian,
            radius = h1Radius,
            center = p1,
        )
        drawCircle(
            color = colors.cyan,
            radius = h1Radius,
            center = p1,
            style = Stroke(width = 1.8.dp.toPx()),
        )

        drawCircle(color = colors.trueBlack, radius = h2Radius + 1.5.dp.toPx(), center = p2)
        drawCircle(
            color = if (activeHandle == BezierHandle.P2) colors.cyan else colors.obsidian,
            radius = h2Radius,
            center = p2,
        )
        drawCircle(
            color = colors.cyan,
            radius = h2Radius,
            center = p2,
            style = Stroke(width = 1.8.dp.toPx()),
        )
    }
}
