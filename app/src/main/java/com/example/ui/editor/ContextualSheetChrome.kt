package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.StudioHairlineDivider
import com.example.ui.components.studioPressScale
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlin.math.abs

val ContextualSheetTitleStyle = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.2.sp,
)

val ContextualTabularValueStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 13.sp,
    lineHeight = 16.sp,
    fontFeatureSettings = "tnum",
)

val ContextualMicroTickStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 9.sp,
    lineHeight = 11.sp,
    fontFeatureSettings = "tnum",
)

/**
 * Shared header for FrameFlow's contextual editing sheets:
 * Left = Reset icon button | Center = 13.sp Medium title | Right = Electric Cyan confirm checkmark.
 */
@Composable
fun ContextualSheetHeader(
    title: String,
    enabled: Boolean,
    onReset: () -> Unit,
    onConfirm: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        StudioHairlineDivider(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
        )

        IconButton(
            onClick = onReset,
            enabled = enabled,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .testTag("${testTagPrefix}_reset_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = stringResource(R.string.cd_reset_tool),
                tint = if (enabled) colors.textSecondary else colors.textTertiary.copy(alpha = 0.45f),
                modifier = Modifier.size(19.dp),
            )
        }

        Text(
            text = title,
            style = ContextualSheetTitleStyle,
            color = colors.textPrimary,
            modifier = Modifier.align(Alignment.Center),
        )

        IconButton(
            onClick = onConfirm,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp)
                .testTag("${testTagPrefix}_confirm_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.cd_confirm_tool),
                tint = colors.cyan,
                modifier = Modifier.size(21.dp),
            )
        }

        StudioHairlineDivider(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
        )
    }
}

data class RulerDetent(
    val fraction: Float,
    val label: String,
)

/**
 * Precision tactile Canvas ruler slider with optional magnetic detent ticks and center-zero fill.
 * Reports continuous normalized position (0f..1f) directly so live previews stay responsive.
 */
@Composable
fun PrecisionRulerSlider(
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    bipolar: Boolean = false,
    tickCount: Int = 40,
    detents: List<RulerDetent> = emptyList(),
    magnetThreshold: Float = 0.024f,
    accentColor: Color = FrameFlowThemeTokens.colors.cyan,
    testTag: String = "precision_ruler_slider",
) {
    val colors = FrameFlowThemeTokens.colors
    val textMeasurer = rememberTextMeasurer()
    var widthPx by remember { mutableFloatStateOf(1f) }
    val clamped = fraction.coerceIn(0f, 1f)

    fun snapWithDetents(rawFraction: Float): Float {
        val c = rawFraction.coerceIn(0f, 1f)
        val nearest = detents.minByOrNull { abs(it.fraction - c) }
        return if (nearest != null && abs(nearest.fraction - c) <= magnetThreshold) {
            nearest.fraction
        } else if (bipolar && abs(c - 0.5f) <= magnetThreshold) {
            0.5f
        } else {
            c
        }
    }

    val hasLabels = detents.any { it.label.isNotEmpty() }
    val heightDp = if (hasLabels) 48.dp else 36.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled, detents, bipolar) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val pad = 12.dp.toPx()
                    val usable = (widthPx - pad * 2f).coerceAtLeast(1f)
                    val raw = (offset.x - pad) / usable
                    onFractionChange(snapWithDetents(raw))
                }
            }
            .pointerInput(enabled, detents, bipolar) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val pad = 12.dp.toPx()
                    val usable = (widthPx - pad * 2f).coerceAtLeast(1f)
                    val raw = (change.position.x - pad) / usable
                    onFractionChange(snapWithDetents(raw))
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(heightDp),
        ) {
            val pad = 12.dp.toPx()
            val usableW = (size.width - pad * 2f).coerceAtLeast(1f)
            val tickCenterY = if (hasLabels) size.height * 0.42f else size.height * 0.5f
            val baseTrackY = tickCenterY

            // Horizontal baseline hairline
            drawLine(
                color = colors.hairlineStrong,
                start = Offset(pad, baseTrackY),
                end = Offset(pad + usableW, baseTrackY),
                strokeWidth = 1.dp.toPx(),
            )

            // Active fill segment (either from 0 or from 0.5 center-zero)
            val thumbX = pad + clamped * usableW
            val fillStartX = if (bipolar) pad + 0.5f * usableW else pad
            drawLine(
                color = accentColor,
                start = Offset(minOf(fillStartX, thumbX), baseTrackY),
                end = Offset(maxOf(fillStartX, thumbX), baseTrackY),
                strokeWidth = 2.dp.toPx(),
            )

            // Minor & major tick marks
            val safeTicks = tickCount.coerceAtLeast(8)
            for (i in 0..safeTicks) {
                val f = i.toFloat() / safeTicks.toFloat()
                val x = pad + f * usableW
                val isMajor = (i % 5 == 0) || (bipolar && abs(f - 0.5f) < 0.005f)
                val tickHalf = if (isMajor) 7.dp.toPx() else 3.5.dp.toPx()
                val isActiveTick = if (bipolar) {
                    val lo = minOf(0.5f, clamped)
                    val hi = maxOf(0.5f, clamped)
                    f in lo..hi
                } else {
                    f <= clamped
                }
                drawLine(
                    color = when {
                        isActiveTick -> accentColor.copy(alpha = if (isMajor) 0.9f else 0.55f)
                        isMajor -> colors.textTertiary.copy(alpha = 0.72f)
                        else -> colors.hairlineStrong
                    },
                    start = Offset(x, tickCenterY - tickHalf),
                    end = Offset(x, tickCenterY + tickHalf),
                    strokeWidth = if (isMajor) 1.2.dp.toPx() else 0.8.dp.toPx(),
                )
            }

            // Magnetic detent diamond/tall ticks + monospace labels
            detents.forEach { detent ->
                val dx = pad + detent.fraction.coerceIn(0f, 1f) * usableW
                val isSnapped = abs(clamped - detent.fraction) <= magnetThreshold * 0.85f
                drawLine(
                    color = if (isSnapped) accentColor else colors.textSecondary.copy(alpha = 0.85f),
                    start = Offset(dx, tickCenterY - 9.dp.toPx()),
                    end = Offset(dx, tickCenterY + 9.dp.toPx()),
                    strokeWidth = if (isSnapped) 1.8.dp.toPx() else 1.2.dp.toPx(),
                )
                if (detent.label.isNotEmpty()) {
                    val measured = textMeasurer.measure(
                        text = detent.label,
                        style = ContextualMicroTickStyle.copy(
                            color = if (isSnapped) accentColor else colors.textTertiary,
                        ),
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            x = (dx - measured.size.width / 2f).coerceIn(0f, size.width - measured.size.width),
                            y = tickCenterY + 12.dp.toPx(),
                        ),
                    )
                }
            }

            // Center-zero notch marker for bipolar sliders
            if (bipolar && detents.isEmpty()) {
                val midX = pad + 0.5f * usableW
                drawCircle(
                    color = if (abs(clamped - 0.5f) < 0.01f) accentColor else colors.textSecondary,
                    radius = 2.5.dp.toPx(),
                    center = Offset(midX, baseTrackY - 12.dp.toPx()),
                )
            }

            // Precision vertical indicator needle + crisp pill cap
            val needleW = 3.dp.toPx()
            val needleH = 22.dp.toPx()
            drawRoundRect(
                color = colors.trueBlack.copy(alpha = 0.8f),
                topLeft = Offset(thumbX - needleW / 2f - 1.dp.toPx(), tickCenterY - needleH / 2f - 1.dp.toPx()),
                size = Size(needleW + 2.dp.toPx(), needleH + 2.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(thumbX - needleW / 2f, tickCenterY - needleH / 2f),
                size = Size(needleW, needleH),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
        }
    }
}

/**
 * Compact dark studio pill chip enforcing 48.dp touch target and press-scale feedback.
 */
@Composable
fun ContextualPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = FrameFlowThemeTokens.colors.cyan,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = FrameFlowThemeTokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .studioPressScale(interactionSource, pressedScale = 0.94f)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .clip(shape)
            .background(if (selected) accentColor.copy(alpha = 0.14f) else colors.charcoal)
            .border(
                width = if (selected) 1.dp else 0.75.dp,
                color = if (selected) accentColor else colors.hairlineStrong,
                shape = shape,
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = accentColor.copy(alpha = 0.22f)),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (leadingIcon != null) {
                leadingIcon()
            }
            Text(
                text = label,
                style = ContextualSheetTitleStyle.copy(fontSize = 11.5.sp),
                color = if (selected) accentColor else colors.textPrimary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Subtle surface container for segmented tabs inside contextual sheets.
 */
@Composable
fun ContextualSegmentedTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "sheet_tab",
) {
    val colors = FrameFlowThemeTokens.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = colors.charcoal,
        border = BorderStroke(0.5.dp, colors.hairline),
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) colors.charcoalElevated else Color.Transparent)
                        .clickable(
                            role = Role.Tab,
                            onClick = { onSelect(idx) },
                        )
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                        .testTag("${testTagPrefix}_$idx"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = ContextualSheetTitleStyle.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) colors.cyan else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
