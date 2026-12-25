package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.TimelineTransition
import com.example.domain.model.TransitionCategory
import com.example.domain.model.TransitionType
import com.example.ui.components.studioPressScale
import com.example.ui.theme.FrameFlowThemeTokens
import java.util.Locale

/**
 * Compact Obsidian (~35% height) Transitions half-sheet opened by tapping any
 * seam node between two adjacent clips on the Main Video Track.
 */
@Composable
fun TransitionsSheet(
    transition: TimelineTransition,
    seamTimeMs: Long,
    seamCount: Int,
    enabled: Boolean,
    onApplyTransition: (type: TransitionType, durationMs: Long, applyToAll: Boolean) -> Unit,
    onPreviewSeamLoop: (seamTimeMs: Long, durationMs: Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    var selectedCategory by remember(transition.id, transition.fromClipId) {
        mutableStateOf(transition.type.category)
    }
    var selectedType by remember(transition.id, transition.fromClipId) {
        mutableStateOf(transition.type)
    }
    var durationMs by remember(transition.id, transition.fromClipId) {
        mutableLongStateOf(
            if (transition.type == TransitionType.CUT) 400L else transition.durationMs.coerceIn(100L, 2_000L),
        )
    }
    var applyToAll by remember { mutableStateOf(false) }

    val presets = remember(selectedCategory) {
        TransitionType.forCategory(selectedCategory)
    }

    val durationFraction = ((durationMs - 100L).toFloat() / 1_900f).coerceIn(0f, 1f)
    val durationLabel = String.format(Locale.US, "%.2fs", durationMs / 1000f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.obsidian)
            .testTag("transitions_sheet"),
    ) {
        ContextualSheetHeader(
            title = stringResource(R.string.sheet_title_transitions),
            enabled = enabled,
            onReset = {
                selectedType = TransitionType.CUT
                durationMs = 400L
                applyToAll = false
                onApplyTransition(TransitionType.CUT, 0L, false)
            },
            onConfirm = {
                onApplyTransition(
                    selectedType,
                    if (selectedType == TransitionType.CUT) 0L else durationMs,
                    applyToAll,
                )
                onDismiss()
            },
            testTagPrefix = "transitions_sheet",
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Category pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TransitionCategory.entries.forEach { category ->
                    ContextualPillChip(
                        label = category.label,
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        modifier = Modifier.testTag("transition_category_${category.name}"),
                    )
                }
            }

            // Preset grid row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { type ->
                    val isSelected = selectedType == type
                    TransitionPresetCard(
                        type = type,
                        selected = isSelected,
                        enabled = enabled,
                        onClick = {
                            selectedType = type
                            onApplyTransition(
                                type,
                                if (type == TransitionType.CUT) 0L else durationMs,
                                applyToAll,
                            )
                        },
                        modifier = Modifier.testTag("transition_preset_${type.name}"),
                    )
                }
            }

            // Duration ruler slider (0.1s - 2.0s)
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.transitions_duration_label),
                        style = ContextualSheetTitleStyle.copy(fontSize = 11.sp),
                        color = colors.textSecondary,
                    )
                    Text(
                        text = if (selectedType == TransitionType.CUT) "0.00s" else durationLabel,
                        style = ContextualTabularValueStyle.copy(fontSize = 11.sp),
                        color = if (selectedType == TransitionType.CUT) colors.textTertiary else colors.cyan,
                    )
                }

                PrecisionRulerSlider(
                    fraction = durationFraction,
                    onFractionChange = { f ->
                        val nextMs = (100L + (f * 1_900f).toLong()).coerceIn(100L, 2_000L)
                        // Snap cleanly to 50ms increments
                        durationMs = ((nextMs + 25L) / 50L) * 50L
                        if (selectedType != TransitionType.CUT) {
                            onApplyTransition(selectedType, durationMs, applyToAll)
                        }
                    },
                    enabled = enabled && selectedType != TransitionType.CUT,
                    tickCount = 38,
                    detents = listOf(
                        RulerDetent(fraction = 0.0f, label = "0.1s"),
                        RulerDetent(fraction = (500L - 100L) / 1900f, label = "0.5s"),
                        RulerDetent(fraction = (1000L - 100L) / 1900f, label = "1.0s"),
                        RulerDetent(fraction = 1.0f, label = "2.0s"),
                    ),
                    testTag = "transition_duration_slider",
                )
            }

            // Bottom action strip: Live seam preview loop + Apply to All
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = { onPreviewSeamLoop(seamTimeMs, durationMs) },
                    shape = RoundedCornerShape(999.dp),
                    color = colors.charcoal,
                    border = BorderStroke(0.75.dp, colors.hairlineStrong),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("transition_preview_loop_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            tint = colors.cyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.transitions_preview_loop),
                            style = ContextualSheetTitleStyle.copy(fontSize = 11.5.sp),
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }

                if (seamCount > 1) {
                    Surface(
                        onClick = {
                            val next = !applyToAll
                            applyToAll = next
                            if (next) {
                                onApplyTransition(
                                    selectedType,
                                    if (selectedType == TransitionType.CUT) 0L else durationMs,
                                    true,
                                )
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = if (applyToAll) colors.cyan.copy(alpha = 0.16f) else colors.charcoal,
                        border = BorderStroke(
                            width = if (applyToAll) 1.dp else 0.75.dp,
                            color = if (applyToAll) colors.cyan else colors.hairlineStrong,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("transition_apply_all_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = null,
                                tint = if (applyToAll) colors.cyan else colors.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.transitions_apply_all),
                                style = ContextualSheetTitleStyle.copy(fontSize = 11.5.sp),
                                color = if (applyToAll) colors.cyan else colors.textPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun TransitionPresetCard(
    type: TransitionType,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)
    val icon = transitionIconFor(type.category)

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .width(72.dp)
            .studioPressScale(interactionSource, pressedScale = 0.94f)
            .clip(shape)
            .background(if (selected) colors.cyan.copy(alpha = 0.14f) else colors.charcoal)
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
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(if (selected) colors.cyan.copy(alpha = 0.22f) else colors.charcoalElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (type == TransitionType.CUT) Icons.Outlined.CompareArrows else icon,
                contentDescription = type.label,
                tint = if (selected) colors.cyan else colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = type.label,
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

fun transitionIconFor(category: TransitionCategory): ImageVector = when (category) {
    TransitionCategory.BASIC -> Icons.Outlined.BlurOn
    TransitionCategory.MOVEMENT -> Icons.Outlined.SwapHoriz
    TransitionCategory.LIGHT -> Icons.Outlined.AutoAwesome
    TransitionCategory.GLITCH -> Icons.Outlined.Bolt
}
