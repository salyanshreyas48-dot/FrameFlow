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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.EffectCategory
import com.example.domain.model.EffectSpec
import com.example.domain.model.EffectType
import com.example.domain.model.TimelineClip
import com.example.ui.components.studioPressScale
import com.example.ui.theme.FrameFlowThemeTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Obsidian bottom half-sheet for applying real GPU GLSL shader effects either to
 * the selected clip (`Clip`) or onto the timeline's global FX track (`Global Track`).
 */
@Composable
fun EffectsSheet(
    selectedClip: TimelineClip?,
    globalEffects: List<EffectSpec>,
    playheadMs: Long,
    totalDurationMs: Long,
    enabled: Boolean,
    initialEffectId: String? = null,
    onApplyEffect: (isGlobal: Boolean, spec: EffectSpec) -> Unit,
    onRemoveEffect: (isGlobal: Boolean, effectId: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val initialGlobal = selectedClip == null || globalEffects.any { it.id == initialEffectId }
    var isGlobalScope by remember(selectedClip?.id, initialEffectId) {
        mutableStateOf(initialGlobal)
    }
    var selectedCategory by remember { mutableStateOf(EffectCategory.TRENDING) }

    val existingForScope = if (isGlobalScope) {
        globalEffects.firstOrNull { it.id == initialEffectId }
            ?: globalEffects.firstOrNull { playheadMs in it.startTimeMs..it.endTimeMs }
            ?: globalEffects.lastOrNull()
    } else {
        selectedClip?.effects?.firstOrNull { it.id == initialEffectId }
            ?: selectedClip?.effects?.lastOrNull()
    }

    var draftEffect by remember(isGlobalScope, selectedClip?.id, initialEffectId) {
        mutableStateOf(
            existingForScope ?: createDefaultEffectSpec(
                type = EffectType.VHS_TRACKING,
                isGlobal = isGlobalScope,
                selectedClip = selectedClip,
                playheadMs = playheadMs,
                totalDurationMs = totalDurationMs,
            ),
        )
    }

    val categoryEffects = remember(selectedCategory) {
        EffectType.forCategory(selectedCategory)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.obsidian)
            .testTag("effects_sheet"),
    ) {
        ContextualSheetHeader(
            title = stringResource(R.string.sheet_title_effects),
            enabled = enabled,
            onReset = {
                existingForScope?.let { onRemoveEffect(isGlobalScope, it.id) }
                draftEffect = createDefaultEffectSpec(
                    type = draftEffect.type,
                    isGlobal = isGlobalScope,
                    selectedClip = selectedClip,
                    playheadMs = playheadMs,
                    totalDurationMs = totalDurationMs,
                ).copy(intensity = 0f)
            },
            onConfirm = {
                if (draftEffect.intensity > 0.001f) {
                    onApplyEffect(isGlobalScope, draftEffect.copy(isGlobal = isGlobalScope))
                } else {
                    onRemoveEffect(isGlobalScope, draftEffect.id)
                }
                onDismiss()
            },
            testTagPrefix = "effects_sheet",
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Scope toggle row: Clip vs Global Track + Delete button if active
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ContextualSegmentedTabs(
                    labels = listOf(
                        stringResource(R.string.effects_scope_clip),
                        stringResource(R.string.effects_scope_global),
                    ),
                    selectedIndex = if (isGlobalScope) 1 else 0,
                    onSelect = { idx ->
                        val nextGlobal = idx == 1
                        if (!nextGlobal && selectedClip == null) return@ContextualSegmentedTabs
                        isGlobalScope = nextGlobal
                        val target = if (nextGlobal) {
                            globalEffects.firstOrNull { playheadMs in it.startTimeMs..it.endTimeMs }
                                ?: globalEffects.lastOrNull()
                        } else {
                            selectedClip?.effects?.lastOrNull()
                        }
                        draftEffect = target ?: createDefaultEffectSpec(
                            type = draftEffect.type,
                            isGlobal = nextGlobal,
                            selectedClip = selectedClip,
                            playheadMs = playheadMs,
                            totalDurationMs = totalDurationMs,
                        )
                    },
                    testTagPrefix = "effects_scope_tab",
                )

                if (existingForScope != null) {
                    IconButton(
                        onClick = {
                            onRemoveEffect(isGlobalScope, existingForScope.id)
                            draftEffect = createDefaultEffectSpec(
                                type = draftEffect.type,
                                isGlobal = isGlobalScope,
                                selectedClip = selectedClip,
                                playheadMs = playheadMs,
                                totalDurationMs = totalDurationMs,
                            )
                        },
                        modifier = Modifier.testTag("effects_delete_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_remove_effect),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Category pills row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EffectCategory.entries.forEach { category ->
                    ContextualPillChip(
                        label = category.label,
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        modifier = Modifier.testTag("effect_category_${category.name}"),
                    )
                }
            }

            // Horizontal card strip with procedural Canvas shader thumbnails
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                categoryEffects.forEach { effectType ->
                    val isSelected = draftEffect.type == effectType && draftEffect.intensity > 0.001f
                    EffectPreviewCard(
                        effectType = effectType,
                        selected = isSelected,
                        enabled = enabled,
                        onClick = {
                            val updated = if (draftEffect.type == effectType && draftEffect.intensity > 0.001f) {
                                draftEffect
                            } else {
                                draftEffect.copy(
                                    type = effectType,
                                    intensity = effectType.defaultIntensity,
                                    speed = effectType.defaultSpeed,
                                    param = effectType.defaultParam,
                                )
                            }
                            draftEffect = updated
                            onApplyEffect(isGlobalScope, updated.copy(isGlobal = isGlobalScope))
                        },
                        modifier = Modifier.testTag("effect_card_${effectType.name}"),
                    )
                }
            }

            // Precision sliders directly below cards
            EffectSliderRow(
                label = stringResource(R.string.effects_param_intensity),
                valueText = "${(draftEffect.intensity * 100f).roundToInt()}%",
                fraction = draftEffect.intensity,
                enabled = enabled,
                onFractionChange = { next ->
                    val updated = draftEffect.copy(intensity = next)
                    draftEffect = updated
                    onApplyEffect(isGlobalScope, updated.copy(isGlobal = isGlobalScope))
                },
                testTag = "effect_intensity_slider",
            )

            EffectSliderRow(
                label = draftEffect.type.speedLabel,
                valueText = "${(draftEffect.speed * 100f).roundToInt()}%",
                fraction = draftEffect.speed,
                enabled = enabled,
                onFractionChange = { next ->
                    val updated = draftEffect.copy(speed = next)
                    draftEffect = updated
                    onApplyEffect(isGlobalScope, updated.copy(isGlobal = isGlobalScope))
                },
                testTag = "effect_speed_slider",
            )

            EffectSliderRow(
                label = draftEffect.type.paramLabel,
                valueText = "${(draftEffect.param * 100f).roundToInt()}%",
                fraction = draftEffect.param,
                enabled = enabled,
                onFractionChange = { next ->
                    val updated = draftEffect.copy(param = next)
                    draftEffect = updated
                    onApplyEffect(isGlobalScope, updated.copy(isGlobal = isGlobalScope))
                },
                testTag = "effect_param_slider",
            )

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

private fun createDefaultEffectSpec(
    type: EffectType,
    isGlobal: Boolean,
    selectedClip: TimelineClip?,
    playheadMs: Long,
    totalDurationMs: Long,
): EffectSpec {
    val startMs = if (isGlobal) playheadMs.coerceAtLeast(0L) else 0L
    val endMs = if (isGlobal) {
        val defaultEnd = startMs + 3_000L
        maxOf(defaultEnd, minOf(totalDurationMs.coerceAtLeast(3_000L), startMs + 3_000L))
    } else {
        selectedClip?.durationMs?.coerceAtLeast(500L) ?: 3_000L
    }
    return EffectSpec(
        type = type,
        startTimeMs = startMs,
        endTimeMs = endMs,
        intensity = type.defaultIntensity,
        speed = type.defaultSpeed,
        param = type.defaultParam,
        isGlobal = isGlobal,
    )
}

@Composable
private fun EffectSliderRow(
    label: String,
    valueText: String,
    fraction: Float,
    enabled: Boolean,
    onFractionChange: (Float) -> Unit,
    testTag: String,
) {
    val colors = FrameFlowThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = ContextualSheetTitleStyle.copy(fontSize = 11.sp),
                color = colors.textSecondary,
            )
            Text(
                text = valueText,
                style = ContextualTabularValueStyle.copy(fontSize = 11.sp),
                color = colors.cyan,
            )
        }
        PrecisionRulerSlider(
            fraction = fraction,
            onFractionChange = onFractionChange,
            enabled = enabled,
            tickCount = 30,
            testTag = testTag,
        )
    }
}

@Composable
private fun EffectPreviewCard(
    effectType: EffectType,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .width(68.dp)
            .studioPressScale(interactionSource, pressedScale = 0.94f)
            .clip(shape)
            .background(colors.charcoal)
            .border(
                width = if (selected) 1.5.dp else 0.75.dp,
                color = if (selected) colors.cyan else colors.hairlineStrong,
                shape = shape,
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = colors.cyan.copy(alpha = 0.22f)),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EffectThumbnailCanvas(
            type = effectType,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(7.dp)),
        )
        Text(
            text = effectType.label,
            style = ContextualSheetTitleStyle.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) colors.cyan else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EffectThumbnailCanvas(
    type: EffectType,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val errColor = MaterialTheme.colorScheme.error

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f

        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(colors.trueBlack, colors.charcoalElevated),
                start = Offset.Zero,
                end = Offset(w, h),
            ),
        )

        when (type) {
            EffectType.VHS_TRACKING -> {
                for (i in 1..6) {
                    val y = h * i / 7f
                    drawLine(
                        color = colors.textTertiary.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                drawRect(
                    color = colors.cyan.copy(alpha = 0.35f),
                    topLeft = Offset(0f, h * 0.42f),
                    size = Size(w, h * 0.14f),
                )
                drawRect(
                    color = errColor.copy(alpha = 0.5f),
                    topLeft = Offset(w * 0.18f, h * 0.44f),
                    size = Size(w * 0.4f, 2.dp.toPx()),
                )
            }

            EffectType.FILM_GRAIN -> {
                val dotCount = 26
                for (i in 0 until dotCount) {
                    val rx = ((i * 37) % 100) / 100f * w
                    val ry = ((i * 61 + 17) % 100) / 100f * h
                    drawCircle(
                        color = if (i % 3 == 0) colors.textPrimary.copy(alpha = 0.55f) else colors.textAccent.copy(alpha = 0.35f),
                        radius = (0.8f + (i % 2) * 0.6f).dp.toPx(),
                        center = Offset(rx, ry),
                    )
                }
            }

            EffectType.HALFTONE_CRT -> {
                val step = 6.dp.toPx()
                var y = step * 0.5f
                while (y < h) {
                    var x = step * 0.5f
                    while (x < w) {
                        val c = when (((x / step).toInt()) % 3) {
                            0 -> errColor
                            1 -> colors.audioAccent
                            else -> colors.videoAccent
                        }
                        drawCircle(color = c.copy(alpha = 0.6f), radius = 1.4.dp.toPx(), center = Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }

            EffectType.CHROMATIC_ABERRATION -> {
                val r = h * 0.28f
                drawCircle(color = errColor.copy(alpha = 0.65f), radius = r, center = Offset(cx - 5.dp.toPx(), cy), style = Stroke(2.dp.toPx()))
                drawCircle(color = colors.audioAccent.copy(alpha = 0.55f), radius = r, center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
                drawCircle(color = colors.cyan.copy(alpha = 0.75f), radius = r, center = Offset(cx + 5.dp.toPx(), cy), style = Stroke(2.dp.toPx()))
            }

            EffectType.DIGITAL_GLITCH -> {
                val bars = listOf(0.16f to 0.15f, 0.38f to -0.18f, 0.62f to 0.22f, 0.80f to -0.12f)
                bars.forEachIndexed { idx, (yf, shift) ->
                    drawRect(
                        color = if (idx % 2 == 0) colors.cyan.copy(alpha = 0.7f) else colors.overlayAccent.copy(alpha = 0.65f),
                        topLeft = Offset(w * (0.15f + shift), h * yf),
                        size = Size(w * 0.7f, 4.dp.toPx()),
                    )
                }
            }

            EffectType.RIPPLE_WAVE -> {
                for (i in 1..3) {
                    drawCircle(
                        color = colors.cyan.copy(alpha = 0.8f - i * 0.2f),
                        radius = (i * 7.5f).dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(1.3.dp.toPx()),
                    )
                }
            }

            EffectType.FISHEYE_LENS -> {
                drawRoundRect(
                    color = colors.videoAccent.copy(alpha = 0.7f),
                    topLeft = Offset(w * 0.12f, h * 0.1f),
                    size = Size(w * 0.76f, h * 0.8f),
                    cornerRadius = CornerRadius(22.dp.toPx(), 22.dp.toPx()),
                    style = Stroke(1.5.dp.toPx()),
                )
                drawCircle(
                    color = colors.cyan.copy(alpha = 0.35f),
                    radius = h * 0.26f,
                    center = Offset(cx, cy),
                )
            }

            EffectType.MOTION_BLUR -> {
                for (i in -2..2) {
                    val alpha = 1f - kotlin.math.abs(i) * 0.22f
                    drawLine(
                        color = colors.cyan.copy(alpha = alpha * 0.78f),
                        start = Offset(w * 0.16f + i * 5.dp.toPx(), h * 0.32f + (i + 2) * 3.dp.toPx()),
                        end = Offset(w * 0.72f + i * 5.dp.toPx(), h * 0.32f + (i + 2) * 3.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            EffectType.VIGNETTE_PRO -> {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(colors.textPrimary.copy(alpha = 0.38f), Color.Transparent, colors.trueBlack),
                        center = Offset(cx, cy),
                        radius = w * 0.62f,
                    ),
                )
            }

            EffectType.GLOW_BLOOM -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(colors.textAccent.copy(alpha = 0.9f), colors.textAccent.copy(alpha = 0.2f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = h * 0.65f,
                    ),
                    radius = h * 0.65f,
                    center = Offset(cx, cy),
                )
                drawCircle(color = colors.textPrimary, radius = 4.dp.toPx(), center = Offset(cx, cy))
            }

            EffectType.EDGE_NEON -> {
                val r = h * 0.3f
                val pathPoints = (0..5).map { i ->
                    val ang = (i * 60.0 - 30.0) * PI / 180.0
                    Offset(cx + cos(ang).toFloat() * r, cy + sin(ang).toFloat() * r)
                }
                pathPoints.forEachIndexed { i, p ->
                    val next = pathPoints[(i + 1) % pathPoints.size]
                    drawLine(
                        color = if (i % 2 == 0) colors.cyan else colors.overlayAccent,
                        start = p,
                        end = next,
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}
