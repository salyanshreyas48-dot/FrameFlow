package com.example.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ClipMask
import com.example.domain.model.MaskShape
import com.example.domain.model.TimelineClip
import com.example.ui.components.studioPressScale
import com.example.ui.theme.FrameFlowThemeTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Obsidian contextual masking sheet for choosing non-destructive video/overlay shape masks,
 * adjusting soft-edge Feather blur, Rectangle Corner Radius, and Invert Mask toggle.
 */
@Composable
fun MaskSheet(
    clip: TimelineClip,
    enabled: Boolean,
    onDraftChange: (TimelineClip) -> Unit,
    onConfirm: (ClipMask) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    var draftMask by remember(clip.id, clip.mask) { mutableStateOf(clip.mask) }

    fun pushMask(next: ClipMask) {
        draftMask = next
        onDraftChange(clip.copy(mask = next))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.obsidian)
            .testTag("mask_sheet"),
    ) {
        ContextualSheetHeader(
            title = stringResource(R.string.sheet_title_mask),
            enabled = enabled,
            onReset = { pushMask(ClipMask(shape = MaskShape.NONE)) },
            onConfirm = { onConfirm(draftMask) },
            testTagPrefix = "mask_sheet",
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Shape selector strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MaskShape.entries.forEach { shape ->
                    MaskShapeOptionCard(
                        shape = shape,
                        selected = draftMask.shape == shape,
                        enabled = enabled,
                        onClick = {
                            val next = if (shape == MaskShape.NONE) {
                                ClipMask(shape = MaskShape.NONE)
                            } else if (draftMask.shape == MaskShape.NONE) {
                                ClipMask.defaultFor(shape).copy(inverted = draftMask.inverted)
                            } else {
                                draftMask.copy(shape = shape)
                            }
                            pushMask(next)
                        },
                        modifier = Modifier.testTag("mask_shape_${shape.name}"),
                    )
                }
            }

            if (draftMask.isActive) {
                // Feather slider row
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.mask_feather),
                            style = ContextualSheetTitleStyle.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary,
                        )
                        Text(
                            text = "${(draftMask.feather * 100f).roundToInt()}%",
                            style = ContextualTabularValueStyle.copy(fontSize = 11.5.sp),
                            color = colors.cyan,
                        )
                    }
                    PrecisionRulerSlider(
                        fraction = draftMask.feather,
                        onFractionChange = { f -> pushMask(draftMask.copy(feather = f.coerceIn(0f, 1f))) },
                        enabled = enabled,
                        tickCount = 30,
                        testTag = "mask_feather_slider",
                    )
                }

                // Corner radius ruler for Rectangle mask
                if (draftMask.shape == MaskShape.RECTANGLE) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.mask_corner_radius),
                                style = ContextualSheetTitleStyle.copy(fontSize = 11.5.sp),
                                color = colors.textSecondary,
                            )
                            Text(
                                text = "${(draftMask.cornerRadius * 100f).roundToInt()}%",
                                style = ContextualTabularValueStyle.copy(fontSize = 11.5.sp),
                                color = colors.cyan,
                            )
                        }
                        PrecisionRulerSlider(
                            fraction = draftMask.cornerRadius,
                            onFractionChange = { r -> pushMask(draftMask.copy(cornerRadius = r.coerceIn(0f, 1f))) },
                            enabled = enabled,
                            tickCount = 24,
                            testTag = "mask_corner_radius_slider",
                        )
                    }
                }

                // Invert toggle chip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start,
                ) {
                    ContextualPillChip(
                        label = stringResource(R.string.mask_invert),
                        selected = draftMask.inverted,
                        enabled = enabled,
                        onClick = { pushMask(draftMask.copy(inverted = !draftMask.inverted)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.InvertColors,
                                contentDescription = null,
                                tint = if (draftMask.inverted) colors.cyan else colors.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                        },
                        modifier = Modifier.testTag("mask_invert_toggle"),
                    )
                }
            }
        }
    }
}

@Composable
private fun MaskShapeOptionCard(
    shape: MaskShape,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val label = when (shape) {
        MaskShape.NONE -> stringResource(R.string.mask_shape_none)
        MaskShape.LINEAR_SPLIT -> stringResource(R.string.mask_shape_split)
        MaskShape.MIRROR -> stringResource(R.string.mask_shape_mirror)
        MaskShape.CIRCLE -> stringResource(R.string.mask_shape_circle)
        MaskShape.RECTANGLE -> stringResource(R.string.mask_shape_rectangle)
        MaskShape.HEART -> stringResource(R.string.mask_shape_heart)
        MaskShape.STAR -> stringResource(R.string.mask_shape_star)
    }

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .studioPressScale(interactionSource, pressedScale = 0.93f)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.cyan.copy(alpha = 0.14f) else colors.charcoal)
            .border(
                width = if (selected) 1.dp else 0.75.dp,
                color = if (selected) colors.cyan else colors.hairlineStrong,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = colors.cyan.copy(alpha = 0.22f)),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 11.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        MaskShapeIconGlyph(
            shape = shape,
            color = if (selected) colors.cyan else colors.textPrimary,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = ContextualMicroTickStyle.copy(fontSize = 9.5.sp),
            color = if (selected) colors.cyan else colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun MaskShapeIconGlyph(
    shape: MaskShape,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val stroke = Stroke(width = 1.6.dp.toPx())

        when (shape) {
            MaskShape.NONE -> {
                drawCircle(color = color.copy(alpha = 0.7f), radius = w * 0.36f, style = stroke)
                drawLine(
                    color = color.copy(alpha = 0.85f),
                    start = Offset(w * 0.24f, h * 0.76f),
                    end = Offset(w * 0.76f, h * 0.24f),
                    strokeWidth = 1.6.dp.toPx(),
                )
            }
            MaskShape.LINEAR_SPLIT -> {
                drawRect(
                    color = color.copy(alpha = 0.35f),
                    topLeft = Offset(w * 0.14f, cy),
                    size = Size(w * 0.72f, h * 0.36f),
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.10f, cy),
                    end = Offset(w * 0.90f, cy),
                    strokeWidth = 1.8.dp.toPx(),
                )
            }
            MaskShape.MIRROR -> {
                drawRect(
                    color = color.copy(alpha = 0.28f),
                    topLeft = Offset(w * 0.14f, h * 0.28f),
                    size = Size(w * 0.72f, h * 0.44f),
                )
                drawLine(color = color, start = Offset(w * 0.10f, h * 0.28f), end = Offset(w * 0.90f, h * 0.28f), strokeWidth = 1.6.dp.toPx())
                drawLine(color = color, start = Offset(w * 0.10f, h * 0.72f), end = Offset(w * 0.90f, h * 0.72f), strokeWidth = 1.6.dp.toPx())
            }
            MaskShape.CIRCLE -> {
                drawCircle(color = color, radius = w * 0.36f, style = stroke)
            }
            MaskShape.RECTANGLE -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.14f, h * 0.22f),
                    size = Size(w * 0.72f, h * 0.56f),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = stroke,
                )
            }
            MaskShape.HEART -> {
                val p = buildHeartPath(cx, cy, w * 0.40f, h * 0.38f)
                drawPath(path = p, color = color, style = stroke)
            }
            MaskShape.STAR -> {
                val p = buildStarPath(cx, cy, w * 0.42f, w * 0.19f)
                drawPath(path = p, color = color, style = stroke)
            }
        }
    }
}

internal fun buildHeartPath(cx: Float, cy: Float, halfW: Float, halfH: Float): Path = Path().apply {
    moveTo(cx, cy + halfH * 0.85f)
    cubicTo(
        cx - halfW * 1.15f, cy + halfH * 0.15f,
        cx - halfW * 1.10f, cy - halfH * 0.95f,
        cx, cy - halfH * 0.25f,
    )
    cubicTo(
        cx + halfW * 1.10f, cy - halfH * 0.95f,
        cx + halfW * 1.15f, cy + halfH * 0.15f,
        cx, cy + halfH * 0.85f,
    )
    close()
}

internal fun buildStarPath(cx: Float, cy: Float, outerR: Float, innerR: Float): Path = Path().apply {
    val points = 5
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) outerR else innerR
        val angle = (-PI / 2.0) + (i * PI / points)
        val x = cx + (cos(angle) * r).toFloat()
        val y = cy + (sin(angle) * r).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
