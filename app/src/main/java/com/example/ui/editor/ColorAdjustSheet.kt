package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Vignette
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ColorAdjustParam
import com.example.domain.model.TimelineClip
import com.example.ui.theme.FrameFlowThemeTokens
import kotlin.math.abs
import kotlin.math.roundToInt

private fun ColorAdjustParam.icon(): ImageVector = when (this) {
    ColorAdjustParam.EXPOSURE -> Icons.Outlined.Exposure
    ColorAdjustParam.BRIGHTNESS -> Icons.Outlined.Brightness6
    ColorAdjustParam.CONTRAST -> Icons.Outlined.Contrast
    ColorAdjustParam.SATURATION -> Icons.Outlined.Palette
    ColorAdjustParam.HIGHLIGHTS -> Icons.Outlined.WbSunny
    ColorAdjustParam.SHADOWS -> Icons.Outlined.NightsStay
    ColorAdjustParam.TEMP -> Icons.Outlined.Thermostat
    ColorAdjustParam.TINT -> Icons.Outlined.Colorize
    ColorAdjustParam.SHARPNESS -> Icons.Outlined.Details
    ColorAdjustParam.VIGNETTE -> Icons.Outlined.Vignette
}

@Composable
fun ColorAdjustSheet(
    clip: TimelineClip,
    enabled: Boolean,
    isComparing: Boolean,
    onDraftChange: (TimelineClip) -> Unit,
    onCompareChange: (Boolean) -> Unit,
    onConfirm: (TimelineClip) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    var draftClip by remember(clip.id) { mutableStateOf(clip) }
    var activeParam by remember(clip.id) { mutableStateOf(ColorAdjustParam.EXPOSURE) }

    LaunchedEffect(draftClip) {
        onDraftChange(draftClip)
    }

    val activeValue = draftClip.getColorParamValue(activeParam)
    val roundedDisplay = activeValue.roundToInt()
    val formattedValue = when {
        roundedDisplay > 0 -> "+$roundedDisplay"
        else -> "$roundedDisplay"
    }

    val compareCd = stringResource(R.string.cd_compare_original)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.obsidian)
            .testTag("adjust_contextual_sheet"),
    ) {
        ContextualSheetHeader(
            title = stringResource(R.string.sheet_title_adjust),
            enabled = enabled,
            onReset = {
                draftClip = draftClip.copy(
                    exposure = 0f,
                    brightness = 0f,
                    contrast = 0f,
                    saturation = 0f,
                    highlights = 0f,
                    shadows = 0f,
                    temperature = 0f,
                    tint = 0f,
                    sharpness = 0f,
                    vignette = 0f,
                )
            },
            onConfirm = {
                onCompareChange(false)
                onConfirm(draftClip)
            },
            testTagPrefix = "adjust_sheet",
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 8.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Parameter readout + Press-and-hold Compare eye button in top-right corner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = activeParam.label,
                        style = ContextualSheetTitleStyle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                    )
                    Text(
                        text = formattedValue,
                        style = ContextualTabularValueStyle.copy(fontSize = 15.sp),
                        color = if (roundedDisplay != 0) colors.cyan else colors.textPrimary,
                        modifier = Modifier.testTag("adjust_active_value_text"),
                    )
                }

                // Long-press / press-and-hold Before/After Compare eye icon
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(if (isComparing) colors.cyan.copy(alpha = 0.16f) else colors.charcoal)
                        .border(
                            width = 0.75.dp,
                            color = if (isComparing) colors.cyan else colors.hairlineStrong,
                            shape = CircleShape,
                        )
                        .pointerInput(enabled) {
                            detectTapGestures(
                                onPress = {
                                    onCompareChange(true)
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        onCompareChange(false)
                                    }
                                },
                            )
                        }
                        .padding(8.dp)
                        .semantics { contentDescription = compareCd }
                        .testTag("adjust_compare_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isComparing) Icons.Rounded.Visibility else Icons.Outlined.Visibility,
                        contentDescription = compareCd,
                        tint = if (isComparing) colors.cyan else colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Single precision center-zero ruler slider (-100 .. +100)
            PrecisionRulerSlider(
                fraction = ((activeValue + 100f) / 200f).coerceIn(0f, 1f),
                onFractionChange = { f ->
                    val nextVal = ((f * 200f) - 100f).coerceIn(-100f, 100f)
                    val snapped = if (abs(nextVal) < 1.5f) 0f else nextVal
                    draftClip = draftClip.withColorParamValue(activeParam, snapped)
                },
                enabled = enabled,
                bipolar = true,
                tickCount = 40,
                magnetThreshold = 0.025f,
                testTag = "adjust_param_ruler",
                modifier = Modifier.padding(horizontal = 14.dp),
            )

            // Horizontal icon pill bar for all 10 parameters with subtle dot badge on non-zero values
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ColorAdjustParam.entries.forEach { param ->
                    val value = draftClip.getColorParamValue(param)
                    val hasValue = abs(value) >= 0.5f
                    val isSelected = param == activeParam
                    ColorParamPill(
                        icon = param.icon(),
                        label = param.label,
                        selected = isSelected,
                        hasAdjustment = hasValue,
                        onClick = { activeParam = param },
                        modifier = Modifier.testTag("adjust_param_${param.name}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorParamPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    hasAdjustment: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val shape = RoundedCornerShape(10.dp)

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 58.dp)
            .clip(shape)
            .background(if (selected) colors.cyan.copy(alpha = 0.12f) else Color.Transparent)
            .border(
                width = if (selected) 0.75.dp else 0.dp,
                color = if (selected) colors.cyan.copy(alpha = 0.45f) else Color.Transparent,
                shape = shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.cyan.copy(alpha = 0.2f)),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) colors.cyan else colors.textSecondary,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            style = ContextualMicroTickStyle.copy(fontSize = 9.5.sp),
            color = if (selected) colors.cyan else colors.textSecondary,
            maxLines = 1,
        )
        if (hasAdjustment) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(colors.cyan),
            )
        } else {
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
