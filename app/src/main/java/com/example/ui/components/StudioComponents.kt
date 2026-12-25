package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.StudioTextStyles

/**
 * Spring-based subtle press-scale modifier for pro-tool tactile feedback.
 */
fun Modifier.studioPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f,
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "studio_press_scale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Sleek compact action pill replacing bulky default Material 3 Buttons.
 */
@Composable
fun StudioActionPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = FrameFlowThemeTokens.colors.cyan,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    border: BorderStroke? = null,
    shape: Shape = RoundedCornerShape(999.dp),
    horizontalPadding: Dp = 16.dp,
    minHeight: Dp = 40.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val alpha = if (enabled) 1f else 0.42f

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .studioPressScale(interactionSource, pressedScale = 0.96f)
            .graphicsLayer { this.alpha = alpha }
            .clip(shape)
            .background(containerColor, shape)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = contentColor.copy(alpha = 0.25f)),
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = minHeight)
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                content = content,
            )
        }
    }
}

/**
 * Frosted glassmorphic metadata badge for dark preview thumbnails.
 */
@Composable
fun StudioGlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    accentDotColor: Color? = null,
) {
    val colors = FrameFlowThemeTokens.colors
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.glassScrim)
            .border(width = 0.5.dp, color = colors.glassBorder, shape = shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (accentDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(accentDotColor),
                )
            }
            Text(
                text = text,
                style = StudioTextStyles.BadgeMetric,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Compact hairline-bordered selectable chip with cyan active highlight.
 */
@Composable
fun StudioSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val colors = FrameFlowThemeTokens.colors
    val shape = RoundedCornerShape(8.dp)
    val interactionSource = remember { MutableInteractionSource() }

    val backgroundBrush = if (selected) {
        Brush.linearGradient(
            colors = listOf(
                colors.cyan.copy(alpha = 0.16f),
                colors.cyanMuted,
            ),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                colors.obsidian.copy(alpha = 0.85f),
                colors.obsidian.copy(alpha = 0.85f),
            ),
        )
    }
    val borderColor = if (selected) colors.cyan.copy(alpha = 0.72f) else colors.hairline
    val labelColor = if (selected) colors.cyan else colors.textSecondary

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .studioPressScale(interactionSource, pressedScale = 0.95f)
            .clip(shape)
            .background(backgroundBrush, shape)
            .border(width = if (selected) 1.dp else 0.75.dp, color = borderColor, shape = shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = colors.cyan.copy(alpha = 0.2f)),
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (leadingContent != null) {
                CompositionLocalProvider(LocalContentColor provides labelColor) {
                    leadingContent()
                }
            }
            Text(
                text = label,
                style = StudioTextStyles.ChipLabel,
                color = labelColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * Hairline separator using FrameFlow Studio Dark #242934 at 0.5.dp.
 */
@Composable
fun StudioHairlineDivider(
    modifier: Modifier = Modifier,
) {
    Surface(
        color = FrameFlowThemeTokens.colors.hairline,
        modifier = modifier.heightIn(min = 0.5.dp, max = 0.5.dp),
        content = {},
    )
}
