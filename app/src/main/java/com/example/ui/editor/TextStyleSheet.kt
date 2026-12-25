package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.TextStyleSpec
import com.example.domain.model.TimelineClip
import com.example.ui.components.StudioHairlineDivider
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily

private val TextStyleTabs = listOf("Font", "Style", "Bubble", "Anim", "Layout")

/**
 * Compact 5-tab Pro Typography half-sheet docked in the Obsidian bottom workspace.
 * Every adjustment emits live draft updates immediately without closing the sheet.
 */
@Composable
fun TextStyleSheet(
    clip: TimelineClip,
    enabled: Boolean,
    onDraftChange: (TimelineClip) -> Unit,
    onConfirm: (TimelineClip) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    var selectedTab by remember(clip.id) { mutableIntStateOf(0) }
    var draftClip by remember(clip.id) { mutableStateOf(clip) }

    fun pushDraft(updated: TimelineClip) {
        draftClip = updated
        onDraftChange(updated)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.obsidian)
            .testTag("text_style_sheet"),
    ) {
        ContextualSheetHeader(
            title = stringResource(R.string.sheet_title_text),
            enabled = enabled,
            onReset = {
                pushDraft(
                    draftClip.copy(
                        overlayFontFamily = OverlayFontFamily.DISPLAY,
                        overlayFontSizeSp = 28f,
                        overlayTextColorArgb = 0xFFF3F5F8L,
                        overlayBgColorArgb = 0xCC0E1014L,
                        overlayBgPillEnabled = true,
                        textStyle = TextStyleSpec(),
                    ),
                )
            },
            onConfirm = { onConfirm(draftClip) },
            testTagPrefix = "text_style",
        )

        // Compact 5-tab strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextStyleTabs.forEachIndexed { idx, label ->
                val isActive = idx == selectedTab
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isActive) colors.cyan.copy(alpha = 0.14f) else colors.charcoal)
                        .border(
                            width = if (isActive) 1.dp else 0.5.dp,
                            color = if (isActive) colors.cyan else colors.hairline,
                            shape = RoundedCornerShape(6.dp),
                        )
                        .clickable(
                            role = Role.Tab,
                            onClick = { selectedTab = idx },
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("text_style_tab_$idx"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = ContextualSheetTitleStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isActive) colors.cyan else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }

        StudioHairlineDivider(modifier = Modifier.fillMaxWidth())

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (selectedTab) {
                0 -> TextFontTab(
                    clip = draftClip,
                    enabled = enabled,
                    onUpdate = ::pushDraft,
                )

                1 -> TextStyleLayerTab(
                    clip = draftClip,
                    enabled = enabled,
                    onUpdate = ::pushDraft,
                )

                2 -> TextBubbleTab(
                    clip = draftClip,
                    enabled = enabled,
                    onUpdate = ::pushDraft,
                )

                3 -> TextAnimationTab(
                    clip = draftClip,
                    enabled = enabled,
                    onUpdate = ::pushDraft,
                )

                4 -> TextLayoutTab(
                    clip = draftClip,
                    enabled = enabled,
                    onUpdate = ::pushDraft,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/**
 * Translucent inline keyboard editor floating directly over the preview canvas
 * when a user double-taps any text overlay, preserving full timeline context.
 */
@Composable
fun InlineTextOverlayEditor(
    initialText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val focusRequester = remember { FocusRequester() }
    var fieldValue by remember(initialText) {
        mutableStateOf(
            TextFieldValue(
                text = initialText,
                selection = TextRange(initialText.length),
            ),
        )
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.trueBlack.copy(alpha = 0.72f))
            .testTag("inline_text_editor_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.obsidian.copy(alpha = 0.94f))
                .border(1.dp, colors.cyan.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("inline_text_cancel_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Text(
                    text = stringResource(R.string.overlay_edit_text_title),
                    style = ContextualSheetTitleStyle,
                    color = colors.textPrimary,
                )

                IconButton(
                    onClick = { onConfirm(fieldValue.text.trim().ifEmpty { "Caption" }) },
                    modifier = Modifier.testTag("inline_text_confirm_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.action_save),
                        tint = colors.cyan,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            BasicTextField(
                value = fieldValue,
                onValueChange = { fieldValue = it },
                textStyle = TextStyle(
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(colors.cyan),
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.charcoal)
                    .border(0.75.dp, colors.hairlineStrong, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .focusRequester(focusRequester)
                    .testTag("inline_text_input"),
            )
        }
    }
}

@Composable
internal fun TextSliderRow(
    label: String,
    valueText: String,
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    enabled: Boolean,
    bipolar: Boolean = false,
    tickCount: Int = 32,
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
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
            )
            Text(
                text = valueText,
                style = ContextualTabularValueStyle.copy(fontSize = 11.5.sp),
                color = colors.cyan,
            )
        }
        PrecisionRulerSlider(
            fraction = fraction,
            onFractionChange = onFractionChange,
            enabled = enabled,
            bipolar = bipolar,
            tickCount = tickCount,
            testTag = testTag,
        )
    }
}

@Composable
internal fun TextSwatchRow(
    selectedArgb: Long,
    onSelectArgb: (Long) -> Unit,
    enabled: Boolean,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextStyleSpec.CURATED_SWATCHES.forEachIndexed { idx, argb ->
            val isSelected = (argb and 0x00FFFFFFL) == (selectedArgb and 0x00FFFFFFL)
            val swatchCd = "Color swatch ${idx + 1}"
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) colors.cyan else colors.hairlineStrong,
                        shape = CircleShape,
                    )
                    .clickable(
                        enabled = enabled,
                        role = Role.Button,
                        onClick = { onSelectArgb(argb) },
                    )
                    .semantics { contentDescription = swatchCd }
                    .testTag("${testTagPrefix}_swatch_$idx"),
            )
        }
    }
}

@Composable
internal fun HexColorInputRow(
    currentArgb: Long,
    onApplyArgb: (Long) -> Unit,
    enabled: Boolean,
    testTag: String,
) {
    val colors = FrameFlowThemeTokens.colors
    val initialHex = remember(currentArgb) {
        String.format("#%06X", (currentArgb and 0x00FFFFFFL).toInt())
    }
    var hexText by remember(currentArgb) { mutableStateOf(initialHex) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "HEX",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
        )
        Box(
            modifier = Modifier
                .width(108.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.charcoal)
                .border(0.75.dp, colors.hairlineStrong, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            BasicTextField(
                value = hexText,
                onValueChange = { raw ->
                    val cleaned = raw.uppercase().take(9)
                    hexText = cleaned
                    parseHexArgb(cleaned)?.let(onApplyArgb)
                },
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    color = colors.textPrimary,
                    fontFeatureSettings = "tnum",
                ),
                cursorBrush = SolidColor(colors.cyan),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag),
            )
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(currentArgb))
                .border(0.75.dp, colors.hairlineStrong, RoundedCornerShape(4.dp)),
        )
    }
}

private fun parseHexArgb(input: String): Long? {
    val hex = input.trim().removePrefix("#")
    return when (hex.length) {
        6 -> hex.toLongOrNull(16)?.or(0xFF000000L)
        8 -> hex.toLongOrNull(16)
        else -> null
    }
}
