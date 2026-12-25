package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.model.ClipKind
import com.example.domain.model.EvaluatedTextFrame
import com.example.domain.model.KeyframeEvaluator
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.TextAlignMode
import com.example.domain.model.TextAnimationEvaluator
import com.example.domain.model.TextFillMode
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineState
import com.example.domain.model.TrackType
import com.example.domain.model.applyAlphaToArgb
import com.example.media.OverlayRendererMath
import com.example.ui.theme.CaveatFontFamily
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun OverlayPreviewLayer(
    timeline: TimelineState,
    playheadMs: Long,
    selectedClipId: Long?,
    renderNativeOverlaysOnVideo: Boolean,
    onSelectClip: (Long) -> Unit,
    onCommitTransform: (clipId: Long, posX: Float, posY: Float, scale: Float, rotationDeg: Float) -> Unit,
    modifier: Modifier = Modifier,
    forceComposePreviewClipId: Long? = null,
    onDoubleTapText: (TimelineClip) -> Unit = {},
) {
    val anyVideoSolo = remember(timeline.tracks) {
        timeline.tracks.any { it.isSolo && (it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY) }
    }

    val activeOverlays = remember(timeline.tracks, timeline.totalDurationMs, playheadMs, anyVideoSolo) {
        timeline.tracks
            .sortedBy { it.orderIndex }
            .filter { track ->
                track.type == TrackType.OVERLAY &&
                    !track.isHidden &&
                    (!anyVideoSolo || track.isSolo)
            }
            .flatMap { it.clips }
            .filter { clip ->
                clip.isVisualOverlay && (
                    playheadMs in clip.startTimeMs until clip.endTimeMs ||
                        (timeline.totalDurationMs > 0L &&
                            playheadMs == timeline.totalDurationMs &&
                            clip.endTimeMs == timeline.totalDurationMs)
                    )
            }
    }

    var activeCenterSnapX by remember { mutableStateOf(false) }
    var activeCenterSnapY by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("overlay_preview_layer"),
    ) {
        val density = LocalDensity.current
        val stageWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val stageHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val stageScale = (maxWidth.value / OverlayRendererMath.REFERENCE_STAGE_WIDTH_DP).coerceAtLeast(0.2f)

        activeOverlays.forEach { clip ->
            OverlayTransformItem(
                clip = clip,
                playheadMs = playheadMs,
                isSelected = clip.id == selectedClipId,
                renderNativeOverlaysOnVideo = renderNativeOverlaysOnVideo,
                forceComposePixels = clip.id == forceComposePreviewClipId,
                stageWidthDp = maxWidth.value,
                stageWidthPx = stageWidthPx,
                stageHeightPx = stageHeightPx,
                stageScale = stageScale,
                onSelect = { onSelectClip(clip.id) },
                onDoubleTapText = { onDoubleTapText(clip) },
                onSnapStateChange = { snapX, snapY ->
                    activeCenterSnapX = snapX
                    activeCenterSnapY = snapY
                },
                onCommitTransform = { posX, posY, scale, rotation ->
                    activeCenterSnapX = false
                    activeCenterSnapY = false
                    onCommitTransform(clip.id, posX, posY, scale, rotation)
                },
            )
        }

        val cyan = FrameFlowThemeTokens.colors.cyan
        if (activeCenterSnapX) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(cyan.copy(alpha = 0.18f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(cyan.copy(alpha = 0.95f))
                    .testTag("snap_guide_vertical"),
            )
        }
        if (activeCenterSnapY) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .height(3.dp)
                    .fillMaxWidth()
                    .background(cyan.copy(alpha = 0.18f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .height(1.dp)
                    .fillMaxWidth()
                    .background(cyan.copy(alpha = 0.95f))
                    .testTag("snap_guide_horizontal"),
            )
        }
        if (activeCenterSnapX && activeCenterSnapY) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(cyan),
            )
        }
    }
}

@Composable
private fun OverlayTransformItem(
    clip: TimelineClip,
    playheadMs: Long,
    isSelected: Boolean,
    renderNativeOverlaysOnVideo: Boolean,
    forceComposePixels: Boolean,
    stageWidthDp: Float,
    stageWidthPx: Float,
    stageHeightPx: Float,
    stageScale: Float,
    onSelect: () -> Unit,
    onDoubleTapText: () -> Unit,
    onSnapStateChange: (snapX: Boolean, snapY: Boolean) -> Unit,
    onCommitTransform: (posX: Float, posY: Float, scale: Float, rotationDeg: Float) -> Unit,
) {
    val localMs = (playheadMs - clip.startTimeMs).coerceIn(0L, clip.durationMs.coerceAtLeast(0L))
    val evaluated = remember(clip, localMs) {
        KeyframeEvaluator.evaluateClipState(clip, localMs)
    }
    val textFrame = remember(clip, localMs) {
        if (clip.clipKind == ClipKind.TEXT_OVERLAY) {
            TextAnimationEvaluator.evaluate(clip, localMs)
        } else {
            null
        }
    }

    var livePosX by remember(clip.id, evaluated.positionX) { mutableFloatStateOf(evaluated.positionX) }
    var livePosY by remember(clip.id, evaluated.positionY) { mutableFloatStateOf(evaluated.positionY) }
    var liveScale by remember(clip.id, evaluated.scale) { mutableFloatStateOf(evaluated.scale) }
    var liveRotation by remember(clip.id, evaluated.rotationDeg) {
        mutableFloatStateOf(evaluated.rotationDeg)
    }
    var isTransforming by remember(clip.id) { mutableStateOf(false) }
    var itemSize by remember(clip.id) { mutableStateOf(IntSize.Zero) }

    val animOffX = textFrame?.offsetXNorm ?: 0f
    val animOffY = textFrame?.offsetYNorm ?: 0f
    val animScaleX = textFrame?.scaleX ?: 1f
    val animScaleY = textFrame?.scaleY ?: 1f
    val animAlpha = textFrame?.alpha ?: 1f

    val displayPosX = (if (isTransforming) livePosX else evaluated.positionX) + if (isTransforming) 0f else animOffX
    val displayPosY = (if (isTransforming) livePosY else evaluated.positionY) + if (isTransforming) 0f else animOffY
    val displayScaleX = (if (isTransforming) liveScale else evaluated.scale) * if (isTransforming) 1f else animScaleX
    val displayScaleY = (if (isTransforming) liveScale else evaluated.scale) * if (isTransforming) 1f else animScaleY
    val displayRotation = if (isTransforming) liveRotation else evaluated.rotationDeg

    val showComposePixels = !renderNativeOverlaysOnVideo || isTransforming || forceComposePixels
    val centerX = (displayPosX * stageWidthPx).roundToInt()
    val centerY = (displayPosY * stageHeightPx).roundToInt()
    val cyan = FrameFlowThemeTokens.colors.cyan

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = centerX - (itemSize.width / 2),
                    y = centerY - (itemSize.height / 2),
                )
            }
            .onSizeChanged { itemSize = it }
            .graphicsLayer {
                scaleX = displayScaleX
                scaleY = displayScaleY
                rotationZ = displayRotation
                alpha = (evaluated.opacity * animAlpha).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin.Center
            }
            .pointerInput(clip.id, clip.clipKind) {
                detectTapGestures(
                    onTap = { onSelect() },
                    onDoubleTap = {
                        onSelect()
                        if (clip.clipKind == ClipKind.TEXT_OVERLAY) {
                            onDoubleTapText()
                        }
                    },
                )
            }
            .pointerInput(clip.id, stageWidthPx, stageHeightPx) {
                detectTransformGestures(panZoomLock = false) { _, pan, zoom, rotation ->
                    isTransforming = true
                    onSelect()

                    val rawX = (livePosX + pan.x / stageWidthPx).coerceIn(0.02f, 0.98f)
                    val rawY = (livePosY + pan.y / stageHeightPx).coerceIn(0.02f, 0.98f)
                    val snapX = abs(rawX - 0.5f) < 0.018f
                    val snapY = abs(rawY - 0.5f) < 0.018f

                    livePosX = if (snapX) 0.5f else rawX
                    livePosY = if (snapY) 0.5f else rawY
                    liveScale = (liveScale * zoom).coerceIn(0.25f, 3.0f)
                    liveRotation = normalizeAngleDeg(liveRotation + rotation)
                    onSnapStateChange(snapX, snapY)
                }
            }
            .pointerInput(clip.id, stageWidthPx, stageHeightPx) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (isTransforming && event.changes.none { it.pressed }) {
                            isTransforming = false
                            onSnapStateChange(false, false)
                            onCommitTransform(livePosX, livePosY, liveScale, liveRotation)
                        }
                    }
                }
            }
            .testTag("overlay_stage_item_${clip.id}"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (isSelected) {
                        Modifier
                            .border(
                                width = (1.5 / liveScale.coerceAtLeast(0.5f)).dp,
                                color = cyan,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .padding(3.dp)
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(modifier = Modifier.alpha(if (showComposePixels) 1f else 0f)) {
                when (clip.clipKind) {
                    ClipKind.TEXT_OVERLAY -> {
                        ProTextOverlayPreview(
                            clip = clip,
                            textFrame = textFrame,
                            stageWidthDp = stageWidthDp,
                            stageScale = stageScale,
                        )
                    }

                    ClipKind.PIP_IMAGE_OVERLAY -> {
                        val pipWidth = (stageWidthDp * OverlayRendererMath.PIP_BASE_WIDTH_FRACTION)
                            .coerceAtLeast(48f)
                        AsyncImage(
                            model = clip.sourceUri,
                            contentDescription = clip.displayName,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .width(pipWidth.dp)
                                .heightIn(min = 32.dp, max = 240.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )
                    }

                    ClipKind.MEDIA -> Unit
                }
            }

            if (isSelected) {
                val cornerDotSize = (6 / liveScale.coerceAtLeast(0.6f)).coerceIn(4f, 8f).dp
                // Decorative Electric Cyan corner handles on top-left, top-right, bottom-left
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(cornerDotSize)
                        .clip(CircleShape)
                        .background(cyan),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(cornerDotSize)
                        .clip(CircleShape)
                        .background(cyan),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .size(cornerDotSize)
                        .clip(CircleShape)
                        .background(cyan),
                )

                // Interactive scale + rotate handle on bottom-right
                Surface(
                    shape = CircleShape,
                    color = cyan,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size((18 / liveScale.coerceAtLeast(0.6f)).coerceIn(12f, 22f).dp)
                        .pointerInput(clip.id, stageWidthPx, stageHeightPx) {
                            var startRadius = 0f
                            var startAngle = 0f
                            var startRot = liveRotation
                            detectDragGestures(
                                onDragStart = {
                                    isTransforming = true
                                    startRadius = hypot(
                                        (itemSize.width * liveScale) / 2f,
                                        (itemSize.height * liveScale) / 2f,
                                    ).coerceAtLeast(24f)
                                    startAngle = atan2(
                                        itemSize.height.toFloat(),
                                        itemSize.width.toFloat(),
                                    ) * (180f / PI.toFloat())
                                    startRot = liveRotation
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val dx = change.position.x - (itemSize.width / 2f)
                                    val dy = change.position.y - (itemSize.height / 2f)
                                    val radiusDelta = (dragAmount.x + dragAmount.y) * 0.5f
                                    startRadius = (startRadius + radiusDelta).coerceAtLeast(16f)
                                    val baseRadius = hypot(
                                        itemSize.width / 2f,
                                        itemSize.height / 2f,
                                    ).coerceAtLeast(24f)
                                    liveScale = (startRadius / baseRadius).coerceIn(0.25f, 3.0f)

                                    val currentAngle = atan2(dy, dx) * (180f / PI.toFloat())
                                    val angleDelta = currentAngle - startAngle
                                    if (abs(angleDelta) < 60f) {
                                        liveRotation = normalizeAngleDeg(startRot + angleDelta)
                                        startRot = liveRotation
                                    }
                                },
                                onDragEnd = {
                                    isTransforming = false
                                    onCommitTransform(livePosX, livePosY, liveScale, liveRotation)
                                },
                                onDragCancel = {
                                    isTransforming = false
                                    onCommitTransform(livePosX, livePosY, liveScale, liveRotation)
                                },
                            )
                        }
                        .testTag("overlay_transform_handle_${clip.id}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.OpenWith,
                            contentDescription = "Scale or rotate overlay",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProTextOverlayPreview(
    clip: TimelineClip,
    textFrame: EvaluatedTextFrame?,
    stageWidthDp: Float,
    stageScale: Float,
) {
    val style = clip.textStyle
    val density = LocalDensity.current
    val fullText = style.formattedText(clip.overlayText)
    val displayText = if (textFrame != null && textFrame.visibleCharCount < fullText.length) {
        fullText.take(textFrame.visibleCharCount.coerceAtLeast(0))
    } else {
        fullText
    }

    val padH = (if (clip.overlayBgPillEnabled) style.pillPaddingHDp else 6f) * stageScale
    val padV = (if (clip.overlayBgPillEnabled) style.pillPaddingVDp else 4f) * stageScale
    val cornerRadius = (style.pillCornerRadiusDp * stageScale).coerceAtLeast(0f).dp
    val pillShape = RoundedCornerShape(cornerRadius)
    val maxTextW = (stageWidthDp * 0.86f).coerceAtLeast(48f)

    val composeAlign = when (style.textAlign) {
        TextAlignMode.LEFT -> TextAlign.Start
        TextAlignMode.CENTER -> TextAlign.Center
        TextAlignMode.RIGHT -> TextAlign.End
    }

    val fontSizeSp = (clip.overlayFontSizeSp * stageScale).coerceAtLeast(8f)
    val baseTextStyle = TextStyle(
        fontFamily = resolveComposeFontFamily(clip.overlayFontFamily),
        fontWeight = FontWeight(style.fontWeight.coerceIn(300, 900)),
        fontStyle = if (style.isItalic) FontStyle.Italic else FontStyle.Normal,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * style.lineHeightMultiplier).sp,
        letterSpacing = style.letterSpacingEm.em,
        textAlign = composeAlign,
    )

    val fillBrush = remember(style.fillMode, style.gradientStartArgb, style.gradientEndArgb, style.gradientAngleDeg) {
        if (style.fillMode == TextFillMode.GRADIENT) {
            val rad = style.gradientAngleDeg * (PI / 180.0)
            val dx = cos(rad).toFloat() * 200f
            val dy = sin(rad).toFloat() * 80f
            Brush.linearGradient(
                colors = listOf(Color(style.gradientStartArgb), Color(style.gradientEndArgb)),
                start = Offset(100f - dx, 40f - dy),
                end = Offset(100f + dx, 40f + dy),
            )
        } else {
            null
        }
    }

    val strokeWidthPx = with(density) { (style.strokeWidthDp * stageScale * 1.4f).dp.toPx() }
    val glowShadow = if (style.glowEnabled && style.glowBlurDp > 0f && style.glowIntensity > 0f) {
        Shadow(
            color = Color(applyAlphaToArgb(style.glowColorArgb, style.glowIntensity)),
            offset = Offset.Zero,
            blurRadius = with(density) { (style.glowBlurDp * stageScale).dp.toPx() },
        )
    } else {
        null
    }
    val dropShadow = if (style.shadowEnabled && style.shadowOpacity > 0f) {
        Shadow(
            color = Color(applyAlphaToArgb(style.shadowColorArgb, style.shadowOpacity)),
            offset = with(density) {
                Offset(
                    x = (style.shadowOffsetXDp * stageScale).dp.toPx(),
                    y = (style.shadowOffsetYDp * stageScale).dp.toPx(),
                )
            },
            blurRadius = with(density) { (style.shadowBlurDp * stageScale).dp.toPx().coerceAtLeast(0.5f) },
        )
    } else {
        null
    }

    val pillColor = Color(applyAlphaToArgb(clip.overlayBgColorArgb, style.pillOpacity))

    Box(
        modifier = Modifier
            .widthIn(min = 48.dp, max = maxTextW.dp)
            .clip(pillShape)
            .then(
                if (clip.overlayBgPillEnabled) {
                    Modifier.background(pillColor)
                } else {
                    Modifier
                },
            )
            .then(
                if (clip.overlayBgPillEnabled && style.pillBorderEnabled) {
                    Modifier.border(
                        width = (1.25f * stageScale).coerceAtLeast(0.75f).dp,
                        color = Color(style.pillBorderColorArgb),
                        shape = pillShape,
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = padH.dp, vertical = padV.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (textFrame?.isWaveActive == true && displayText.isNotEmpty() && '\n' !in displayText) {
            val waveAmpPx = with(density) { (fontSizeSp * 0.14f).dp.toPx() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                displayText.forEachIndexed { idx, ch ->
                    val charY = sin(textFrame.wavePhaseRad + idx * 0.55f) * waveAmpPx
                    Box(
                        modifier = Modifier.graphicsLayer { translationY = charY },
                        contentAlignment = Alignment.Center,
                    ) {
                        LayeredGlyphText(
                            text = ch.toString(),
                            baseTextStyle = baseTextStyle,
                            solidColor = Color(clip.overlayTextColorArgb),
                            fillBrush = fillBrush,
                            strokeEnabled = style.strokeEnabled,
                            strokeColor = Color(style.strokeColorArgb),
                            strokeWidthPx = strokeWidthPx,
                            glowShadow = glowShadow,
                            dropShadow = dropShadow,
                        )
                    }
                }
            }
        } else {
            LayeredGlyphText(
                text = displayText,
                baseTextStyle = baseTextStyle,
                solidColor = Color(clip.overlayTextColorArgb),
                fillBrush = fillBrush,
                strokeEnabled = style.strokeEnabled,
                strokeColor = Color(style.strokeColorArgb),
                strokeWidthPx = strokeWidthPx,
                glowShadow = glowShadow,
                dropShadow = dropShadow,
            )
        }
    }
}

@Composable
private fun LayeredGlyphText(
    text: String,
    baseTextStyle: TextStyle,
    solidColor: Color,
    fillBrush: Brush?,
    strokeEnabled: Boolean,
    strokeColor: Color,
    strokeWidthPx: Float,
    glowShadow: Shadow?,
    dropShadow: Shadow?,
) {
    Box(contentAlignment = Alignment.Center) {
        if (glowShadow != null) {
            Text(
                text = text,
                style = baseTextStyle.copy(
                    color = glowShadow.color.copy(alpha = (glowShadow.color.alpha * 0.55f).coerceIn(0f, 1f)),
                    shadow = glowShadow,
                ),
            )
        }
        if (dropShadow != null) {
            Text(
                text = text,
                style = baseTextStyle.copy(
                    color = Color.Transparent,
                    shadow = dropShadow,
                ),
            )
        }
        if (strokeEnabled && strokeWidthPx > 0.2f) {
            Text(
                text = text,
                style = baseTextStyle.copy(
                    color = strokeColor,
                    drawStyle = Stroke(
                        width = strokeWidthPx,
                        join = StrokeJoin.Round,
                    ),
                ),
            )
        }
        if (fillBrush != null) {
            Text(
                text = text,
                style = baseTextStyle.copy(brush = fillBrush),
            )
        } else {
            Text(
                text = text,
                style = baseTextStyle.copy(color = solidColor),
            )
        }
    }
}

internal fun resolveComposeFontFamily(fontFamily: OverlayFontFamily): FontFamily = when (fontFamily) {
    OverlayFontFamily.SANS -> PlusJakartaSansFontFamily
    OverlayFontFamily.DISPLAY -> SpaceGroteskFontFamily
    OverlayFontFamily.MONO -> JetBrainsMonoFontFamily
    OverlayFontFamily.SERIF -> PlayfairDisplayFontFamily
    OverlayFontFamily.HANDWRITTEN -> CaveatFontFamily
}

private fun normalizeAngleDeg(degrees: Float): Float {
    var wrapped = degrees % 360f
    if (wrapped > 180f) wrapped -= 360f
    if (wrapped < -180f) wrapped += 360f
    return wrapped
}
