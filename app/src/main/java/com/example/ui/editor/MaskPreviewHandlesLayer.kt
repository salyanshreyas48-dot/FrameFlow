package com.example.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ClipMask
import com.example.domain.model.MaskShape
import com.example.ui.theme.FrameFlowThemeTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class MaskDragMode {
    NONE,
    MOVE,
    SCALE,
    ROTATE,
    FEATHER,
}

/**
 * Interactive cyan mask overlay rendered directly over the live video stage while the Mask sheet
 * is open. Supports moving, scaling (pinch or handle), rotating, and dragging the perpendicular
 * feather (soft-edge blur) arrow handle in exact aspect-corrected coordinates matching the GPU shader.
 */
@Composable
fun MaskPreviewHandlesLayer(
    mask: ClipMask,
    onMaskChange: (ClipMask) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!mask.isActive) return

    val colors = FrameFlowThemeTokens.colors
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var dragMode by remember { mutableStateOf(MaskDragMode.NONE) }
    var snapCenterX by remember { mutableStateOf(false) }
    var snapCenterY by remember { mutableStateOf(false) }

    fun toLocal(world: Offset, center: Offset, rotRad: Float): Offset {
        val dx = world.x - center.x
        val dy = world.y - center.y
        val c = cos(-rotRad)
        val s = sin(-rotRad)
        return Offset(c * dx - s * dy, s * dx + c * dy)
    }

    fun toWorld(local: Offset, center: Offset, rotRad: Float): Offset {
        val c = cos(rotRad)
        val s = sin(rotRad)
        return Offset(center.x + c * local.x - s * local.y, center.y + s * local.x + c * local.y)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { stageSize = it }
            .pointerInput(mask.shape, mask.inverted) {
                detectTransformGestures(panZoomLock = false) { _, pan, zoom, rotation ->
                    if (dragMode != MaskDragMode.NONE) return@detectTransformGestures
                    val w = stageSize.width.toFloat().coerceAtLeast(1f)
                    val h = stageSize.height.toFloat().coerceAtLeast(1f)
                    val rawX = (mask.centerX + pan.x / w).coerceIn(0.05f, 0.95f)
                    val rawY = (mask.centerY + pan.y / h).coerceIn(0.05f, 0.95f)
                    snapCenterX = abs(rawX - 0.5f) < 0.02f
                    snapCenterY = abs(rawY - 0.5f) < 0.02f
                    onMaskChange(
                        mask.copy(
                            centerX = if (snapCenterX) 0.5f else rawX,
                            centerY = if (snapCenterY) 0.5f else rawY,
                            width = (mask.width * zoom).coerceIn(0.10f, 1.50f),
                            height = (mask.height * zoom).coerceIn(0.10f, 1.50f),
                            rotationDeg = normalizeMaskAngle(mask.rotationDeg + rotation),
                        ),
                    )
                }
            }
            .pointerInput(mask) {
                detectDragGestures(
                    onDragStart = { start ->
                        val w = stageSize.width.toFloat().coerceAtLeast(1f)
                        val h = stageSize.height.toFloat().coerceAtLeast(1f)
                        val center = Offset(mask.centerX * w, mask.centerY * h)
                        val rotRad = mask.rotationDeg * PI.toFloat() / 180f
                        val halfW = (mask.width * 0.5f * w).coerceAtLeast(18f)
                        val halfH = (mask.height * 0.5f * h).coerceAtLeast(18f)
                        val featherOffsetPx = (mask.feather * minOf(w, h) * 0.24f) + 28.dp.toPx()

                        val local = toLocal(start, center, rotRad)
                        val hitR = 28.dp.toPx()

                        val rotHandle = Offset(0f, -(if (mask.shape == MaskShape.LINEAR_SPLIT) 46.dp.toPx() else halfH + 28.dp.toPx()))
                        val featherHandle = Offset(0f, (if (mask.shape == MaskShape.LINEAR_SPLIT) 0f else halfH) + featherOffsetPx)
                        val scaleHandle = Offset(halfW, halfH)

                        dragMode = when {
                            hypot(local.x - featherHandle.x, local.y - featherHandle.y) <= hitR -> MaskDragMode.FEATHER
                            hypot(local.x - rotHandle.x, local.y - rotHandle.y) <= hitR -> MaskDragMode.ROTATE
                            mask.shape != MaskShape.LINEAR_SPLIT &&
                                hypot(local.x - scaleHandle.x, local.y - scaleHandle.y) <= hitR -> MaskDragMode.SCALE
                            else -> MaskDragMode.MOVE
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val w = stageSize.width.toFloat().coerceAtLeast(1f)
                        val h = stageSize.height.toFloat().coerceAtLeast(1f)
                        val center = Offset(mask.centerX * w, mask.centerY * h)
                        val rotRad = mask.rotationDeg * PI.toFloat() / 180f
                        val localPos = toLocal(change.position, center, rotRad)
                        val halfH = (mask.height * 0.5f * h).coerceAtLeast(18f)

                        when (dragMode) {
                            MaskDragMode.MOVE -> {
                                val rawX = (mask.centerX + dragAmount.x / w).coerceIn(0.05f, 0.95f)
                                val rawY = (mask.centerY + dragAmount.y / h).coerceIn(0.05f, 0.95f)
                                snapCenterX = abs(rawX - 0.5f) < 0.02f
                                snapCenterY = abs(rawY - 0.5f) < 0.02f
                                onMaskChange(
                                    mask.copy(
                                        centerX = if (snapCenterX) 0.5f else rawX,
                                        centerY = if (snapCenterY) 0.5f else rawY,
                                    ),
                                )
                            }

                            MaskDragMode.SCALE -> {
                                val nextW = (abs(localPos.x) * 2f / w).coerceIn(0.10f, 1.50f)
                                val nextH = (abs(localPos.y) * 2f / h).coerceIn(0.10f, 1.50f)
                                onMaskChange(mask.copy(width = nextW, height = nextH))
                            }

                            MaskDragMode.ROTATE -> {
                                val dx = change.position.x - center.x
                                val dy = change.position.y - center.y
                                val deg = atan2(dy, dx) * (180f / PI.toFloat()) + 90f
                                val snappedDeg = when {
                                    abs(normalizeMaskAngle(deg)) < 4f -> 0f
                                    abs(normalizeMaskAngle(deg) - 90f) < 4f -> 90f
                                    abs(normalizeMaskAngle(deg) + 90f) < 4f -> -90f
                                    abs(abs(normalizeMaskAngle(deg)) - 180f) < 4f -> 180f
                                    else -> normalizeMaskAngle(deg)
                                }
                                onMaskChange(mask.copy(rotationDeg = snappedDeg))
                            }

                            MaskDragMode.FEATHER -> {
                                val baseEdgeY = if (mask.shape == MaskShape.LINEAR_SPLIT) 0f else halfH
                                val distPx = (localPos.y - baseEdgeY - 28.dp.toPx()).coerceAtLeast(0f)
                                val maxSpan = (minOf(w, h) * 0.24f).coerceAtLeast(32f)
                                onMaskChange(mask.copy(feather = (distPx / maxSpan).coerceIn(0f, 1f)))
                            }

                            MaskDragMode.NONE -> Unit
                        }
                    },
                    onDragEnd = {
                        dragMode = MaskDragMode.NONE
                        snapCenterX = false
                        snapCenterY = false
                    },
                    onDragCancel = {
                        dragMode = MaskDragMode.NONE
                        snapCenterX = false
                        snapCenterY = false
                    },
                )
            }
            .testTag("mask_preview_handles_layer"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(mask.centerX * w, mask.centerY * h)
            val halfW = (mask.width * 0.5f * w).coerceAtLeast(18f)
            val halfH = (mask.height * 0.5f * h).coerceAtLeast(18f)
            val rotRad = mask.rotationDeg * PI.toFloat() / 180f
            val cyan = colors.cyan
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

            // Center alignment snap guides while dragging mask
            if (snapCenterX) {
                drawLine(
                    color = cyan.copy(alpha = 0.85f),
                    start = Offset(w / 2f, 0f),
                    end = Offset(w / 2f, h),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            if (snapCenterY) {
                drawLine(
                    color = cyan.copy(alpha = 0.85f),
                    start = Offset(0f, h / 2f),
                    end = Offset(w, h / 2f),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // Build local shape path centered at origin matching the GPU shader SDFs
            val maskPath = Path().apply {
                when (mask.shape) {
                    MaskShape.NONE -> Unit
                    MaskShape.LINEAR_SPLIT -> {
                        // In OpenGL y-up, dist=p.y keeps bottom half; in Compose y-down, localY > 0 is visible.
                        addRect(androidx.compose.ui.geometry.Rect(-w * 2f, 0f, w * 2f, h * 2f))
                    }
                    MaskShape.MIRROR -> {
                        val bandH = halfH * 0.65f
                        addRect(androidx.compose.ui.geometry.Rect(-w * 2f, -bandH, w * 2f, bandH))
                    }
                    MaskShape.CIRCLE -> {
                        addOval(androidx.compose.ui.geometry.Rect(-halfW, -halfH, halfW, halfH))
                    }
                    MaskShape.RECTANGLE -> {
                        val r = mask.cornerRadius.coerceIn(0f, 1f) * minOf(halfW, halfH)
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                left = -halfW,
                                top = -halfH,
                                right = halfW,
                                bottom = halfH,
                                cornerRadius = CornerRadius(r, r),
                            ),
                        )
                    }
                    MaskShape.HEART -> {
                        val s = minOf(halfW, halfH)
                        addPath(buildHeartPath(0f, 0f, s, s))
                    }
                    MaskShape.STAR -> {
                        val r = minOf(halfW, halfH)
                        addPath(buildStarPath(0f, 0f, r, r * 0.45f))
                    }
                }
            }

            // Semi-transparent preview scrim showing masked-out region cleanly
            rotate(degrees = mask.rotationDeg, pivot = center) {
                val scrimPath = Path().apply {
                    if (mask.inverted) {
                        addPath(maskPath, Offset(center.x, center.y))
                    } else {
                        fillType = PathFillType.EvenOdd
                        addRect(androidx.compose.ui.geometry.Rect(-w * 2f, -h * 2f, w * 3f, h * 3f))
                        addPath(maskPath, Offset(center.x, center.y))
                    }
                }
                clipPath(scrimPath) {
                    drawRect(color = colors.trueBlack.copy(alpha = 0.46f))
                }

                // Crisp cyan wireframe outline
                when (mask.shape) {
                    MaskShape.LINEAR_SPLIT -> {
                        drawLine(
                            color = cyan,
                            start = Offset(center.x - w, center.y),
                            end = Offset(center.x + w, center.y),
                            strokeWidth = 1.6.dp.toPx(),
                        )
                    }
                    MaskShape.MIRROR -> {
                        val bandH = halfH * 0.65f
                        drawLine(
                            color = cyan,
                            start = Offset(center.x - w, center.y - bandH),
                            end = Offset(center.x + w, center.y - bandH),
                            strokeWidth = 1.5.dp.toPx(),
                        )
                        drawLine(
                            color = cyan,
                            start = Offset(center.x - w, center.y + bandH),
                            end = Offset(center.x + w, center.y + bandH),
                            strokeWidth = 1.5.dp.toPx(),
                        )
                    }
                    else -> {
                        val translated = Path().apply { addPath(maskPath, Offset(center.x, center.y)) }
                        drawPath(
                            path = translated,
                            color = cyan,
                            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }

                // Soft dashed feather boundary hint
                if (mask.feather > 0.02f) {
                    val fPad = mask.feather * minOf(w, h) * 0.14f
                    if (mask.shape == MaskShape.LINEAR_SPLIT) {
                        drawLine(
                            color = cyan.copy(alpha = 0.45f),
                            start = Offset(center.x - w, center.y + fPad),
                            end = Offset(center.x + w, center.y + fPad),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dash,
                        )
                    } else if (mask.shape == MaskShape.RECTANGLE || mask.shape == MaskShape.CIRCLE) {
                        drawRoundRect(
                            color = cyan.copy(alpha = 0.4f),
                            topLeft = Offset(center.x - halfW - fPad * 0.5f, center.y - halfH - fPad * 0.5f),
                            size = Size((halfW + fPad * 0.5f) * 2f, (halfH + fPad * 0.5f) * 2f),
                            cornerRadius = CornerRadius(
                                if (mask.shape == MaskShape.CIRCLE) (halfW + fPad) else (mask.cornerRadius * minOf(halfW, halfH) + fPad * 0.5f),
                            ),
                            style = Stroke(width = 1.dp.toPx(), pathEffect = dash),
                        )
                    }
                }
            }

            // World-space crisp control handles
            val rotStemStart = toWorld(
                Offset(0f, if (mask.shape == MaskShape.LINEAR_SPLIT) 0f else -halfH),
                center,
                rotRad,
            )
            val rotHandlePos = toWorld(
                Offset(0f, -(if (mask.shape == MaskShape.LINEAR_SPLIT) 46.dp.toPx() else halfH + 28.dp.toPx())),
                center,
                rotRad,
            )
            drawLine(color = cyan.copy(alpha = 0.8f), start = rotStemStart, end = rotHandlePos, strokeWidth = 1.2.dp.toPx())
            drawCircle(color = colors.trueBlack, radius = 8.dp.toPx(), center = rotHandlePos)
            drawCircle(
                color = if (dragMode == MaskDragMode.ROTATE) cyan else colors.obsidian,
                radius = 6.5.dp.toPx(),
                center = rotHandlePos,
            )
            drawCircle(color = cyan, radius = 6.5.dp.toPx(), center = rotHandlePos, style = Stroke(width = 1.6.dp.toPx()))

            // Corner scale handle (for non-linear masks)
            if (mask.shape != MaskShape.LINEAR_SPLIT) {
                val scaleHandlePos = toWorld(Offset(halfW, halfH), center, rotRad)
                drawCircle(color = colors.trueBlack, radius = 8.dp.toPx(), center = scaleHandlePos)
                drawCircle(
                    color = if (dragMode == MaskDragMode.SCALE) cyan else colors.obsidian,
                    radius = 6.5.dp.toPx(),
                    center = scaleHandlePos,
                )
                drawCircle(color = cyan, radius = 6.5.dp.toPx(), center = scaleHandlePos, style = Stroke(width = 1.6.dp.toPx()))
            }

            // Perpendicular Feather (soft-edge blur) arrow handle
            val featherBaseY = if (mask.shape == MaskShape.LINEAR_SPLIT) 0f else halfH
            val featherOffsetPx = (mask.feather * minOf(w, h) * 0.24f) + 28.dp.toPx()
            val featherStart = toWorld(Offset(0f, featherBaseY), center, rotRad)
            val featherEnd = toWorld(Offset(0f, featherBaseY + featherOffsetPx), center, rotRad)
            drawLine(color = cyan, start = featherStart, end = featherEnd, strokeWidth = 1.4.dp.toPx())

            // Draw crisp arrowhead pointing outward along feather normal
            val tipLocal = Offset(0f, featherBaseY + featherOffsetPx)
            val arrowLeft = toWorld(Offset(-6.dp.toPx(), tipLocal.y - 8.dp.toPx()), center, rotRad)
            val arrowRight = toWorld(Offset(6.dp.toPx(), tipLocal.y - 8.dp.toPx()), center, rotRad)
            val arrowPath = Path().apply {
                moveTo(featherEnd.x, featherEnd.y)
                lineTo(arrowLeft.x, arrowLeft.y)
                lineTo(arrowRight.x, arrowRight.y)
                close()
            }
            drawPath(path = arrowPath, color = if (dragMode == MaskDragMode.FEATHER) Color.White else cyan)

            // Center dot
            drawCircle(color = colors.trueBlack, radius = 4.dp.toPx(), center = center)
            drawCircle(color = cyan, radius = 2.6.dp.toPx(), center = center)
        }

        // Compact tabular readout pill when adjusting feather or rotation
        if (dragMode == MaskDragMode.FEATHER || dragMode == MaskDragMode.ROTATE || dragMode == MaskDragMode.SCALE) {
            val badgeText = when (dragMode) {
                MaskDragMode.FEATHER -> "Feather ${(mask.feather * 100f).roundToInt()}%"
                MaskDragMode.ROTATE -> "${mask.rotationDeg.roundToInt()}°"
                MaskDragMode.SCALE -> "${(mask.width * 100f).roundToInt()}% × ${(mask.height * 100f).roundToInt()}%"
                else -> ""
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.glassScrim)
                    .border(0.75.dp, colors.cyan.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = badgeText,
                    style = ContextualTabularValueStyle.copy(fontSize = 10.5.sp),
                    color = colors.cyan,
                )
            }
        }
    }
}

private fun normalizeMaskAngle(degrees: Float): Float {
    var wrapped = degrees % 360f
    if (wrapped > 180f) wrapped -= 360f
    if (wrapped < -180f) wrapped += 360f
    return wrapped
}
