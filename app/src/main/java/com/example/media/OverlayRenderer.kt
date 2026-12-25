package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.StaticOverlaySettings
import com.example.R
import com.example.domain.model.ClipKind
import com.example.domain.model.EvaluatedTextFrame
import com.example.domain.model.KeyframeEvaluator
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.TextAlignMode
import com.example.domain.model.TextAnimationEvaluator
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextFillMode
import com.example.domain.model.TimelineClip
import com.example.domain.model.applyAlphaToArgb
import java.io.File
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(UnstableApi::class)
object OverlayRendererMath {
    const val REFERENCE_STAGE_WIDTH_DP = 360f
    const val REFERENCE_CANVAS_WIDTH_PX = 1080f
    const val TEXT_REFERENCE_DENSITY = REFERENCE_CANVAS_WIDTH_PX / REFERENCE_STAGE_WIDTH_DP // 3.0f
    const val PIP_BASE_WIDTH_FRACTION = 0.36f
    const val MAX_PIP_DECODE_EDGE_PX = 720

    fun normalizedToNdc(posX: Float, posY: Float): Pair<Float, Float> {
        val ndcX = (posX.coerceIn(-0.5f, 1.5f) * 2f - 1f).coerceIn(-2f, 2f)
        val ndcY = (1f - posY.coerceIn(-0.5f, 1.5f) * 2f).coerceIn(-2f, 2f)
        return ndcX to ndcY
    }

    fun isClipVisibleAtUs(clip: TimelineClip, presentationTimeUs: Long): Boolean {
        val startUs = clip.startTimeMs.coerceAtLeast(0L) * 1_000L
        val endUs = clip.endTimeMs.coerceAtLeast(clip.startTimeMs) * 1_000L
        return presentationTimeUs in startUs until endUs
    }

    fun computeMedia3OverlaySettings(
        clip: TimelineClip,
        videoSize: Size,
        bitmapWidthPx: Int,
        presentationTimeUs: Long,
    ): StaticOverlaySettings {
        val localMs = (presentationTimeUs / 1_000L - clip.startTimeMs)
            .coerceIn(0L, clip.durationMs.coerceAtLeast(0L))
        val evaluated = KeyframeEvaluator.evaluateClipState(clip, localMs)
        val textFrame = if (clip.clipKind == ClipKind.TEXT_OVERLAY) {
            TextAnimationEvaluator.evaluate(clip, localMs)
        } else {
            null
        }

        val combinedPosX = evaluated.positionX + (textFrame?.offsetXNorm ?: 0f)
        val combinedPosY = evaluated.positionY + (textFrame?.offsetYNorm ?: 0f)
        val (ndcX, ndcY) = normalizedToNdc(combinedPosX, combinedPosY)
        val safeVideoWidth = videoSize.width.coerceAtLeast(1).toFloat()
        val safeBitmapWidth = bitmapWidthPx.coerceAtLeast(1).toFloat()

        val baseScale = when (clip.clipKind) {
            ClipKind.TEXT_OVERLAY -> {
                (safeVideoWidth / REFERENCE_CANVAS_WIDTH_PX) * evaluated.scale.coerceIn(0.25f, 3.0f)
            }
            ClipKind.PIP_IMAGE_OVERLAY -> {
                val targetWidthPx = PIP_BASE_WIDTH_FRACTION * safeVideoWidth
                (targetWidthPx / safeBitmapWidth) * evaluated.scale.coerceIn(0.25f, 3.0f)
            }
            ClipKind.MEDIA -> 1.0f
        }

        val scaleX = baseScale * (textFrame?.scaleX ?: 1f)
        val scaleY = baseScale * (textFrame?.scaleY ?: 1f)
        val combinedAlpha = (evaluated.opacity * (textFrame?.alpha ?: 1f)).coerceIn(0f, 1f)
        val alpha = if (isClipVisibleAtUs(clip, presentationTimeUs)) combinedAlpha else 0.0f

        return StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor(ndcX, ndcY)
            .setOverlayFrameAnchor(0f, 0f)
            .setScale(scaleX, scaleY)
            // Compose rotates CW for positive angles while OpenGL Matrix.rotateM rotates CCW.
            .setRotationDegrees(-evaluated.rotationDeg)
            .setAlphaScale(alpha)
            .build()
    }
}

object OverlayBitmapRenderer {

    fun renderClipBitmap(
        context: Context,
        clip: TimelineClip,
        textFrame: EvaluatedTextFrame? = null,
    ): Bitmap {
        return when (clip.clipKind) {
            ClipKind.TEXT_OVERLAY -> renderTextBitmap(context, clip, textFrame)
            ClipKind.PIP_IMAGE_OVERLAY -> loadPipBitmap(context, clip.sourceUri)
            ClipKind.MEDIA -> Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        }
    }

    fun renderTextBitmap(
        context: Context?,
        clip: TimelineClip,
        textFrame: EvaluatedTextFrame? = null,
    ): Bitmap {
        val scale = OverlayRendererMath.TEXT_REFERENCE_DENSITY
        val style = clip.textStyle
        val fullFormattedText = style.formattedText(clip.overlayText)
        val displayText = if (textFrame != null && textFrame.visibleCharCount < fullFormattedText.length) {
            fullFormattedText.take(textFrame.visibleCharCount.coerceAtLeast(0))
        } else {
            fullFormattedText
        }

        val fontSizePx = clip.overlayFontSizeSp.coerceIn(14f, 64f) * scale
        val typeface = resolveTypeface(context, clip.overlayFontFamily, style.fontWeight, style.isItalic)
        val alignment = when (style.textAlign) {
            TextAlignMode.LEFT -> Layout.Alignment.ALIGN_NORMAL
            TextAlignMode.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignMode.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val baseMeasurePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = fontSizePx
            this.typeface = typeface
            letterSpacing = style.letterSpacingEm.coerceIn(-0.1f, 0.45f)
        }

        val pillPadH = if (clip.overlayBgPillEnabled) style.pillPaddingHDp * scale else 6f * scale
        val pillPadV = if (clip.overlayBgPillEnabled) style.pillPaddingVDp * scale else 4f * scale

        val strokeMargin = if (style.strokeEnabled) (style.strokeWidthDp * scale * 1.4f) else 0f
        val shadowMargin = if (style.shadowEnabled) {
            max(
                style.shadowBlurDp * scale * 1.5f + kotlin.math.abs(style.shadowOffsetXDp * scale),
                style.shadowBlurDp * scale * 1.5f + kotlin.math.abs(style.shadowOffsetYDp * scale),
            )
        } else {
            0f
        }
        val glowMargin = if (style.glowEnabled) style.glowBlurDp * scale * 1.7f else 0f
        val waveMargin = if (textFrame?.isWaveActive == true) fontSizePx * 0.24f else 0f
        val outerBleed = max(max(strokeMargin, shadowMargin), max(glowMargin, waveMargin))

        // Measure full text so typewriter reveal doesn't jump/recenter erratically.
        val maxContentWidthPx = (OverlayRendererMath.REFERENCE_CANVAS_WIDTH_PX * 0.86f - pillPadH * 2f)
            .roundToInt()
            .coerceAtLeast(120)
        val rawLineWidth = fullFormattedText
            .lineSequence()
            .maxOfOrNull { line -> ceil(baseMeasurePaint.measureText(line).toDouble()).toInt() }
            ?: 120
        val layoutWidthPx = rawLineWidth.coerceIn(16, maxContentWidthPx)

        val fullLayout = buildStaticLayout(
            text = fullFormattedText,
            paint = baseMeasurePaint,
            widthPx = layoutWidthPx,
            alignment = alignment,
            lineHeightMultiplier = style.lineHeightMultiplier,
        )

        val textWidth = (0 until fullLayout.lineCount)
            .maxOfOrNull { line -> ceil(fullLayout.getLineWidth(line).toDouble()).toInt() }
            ?.coerceAtLeast(16)
            ?: layoutWidthPx
        val textHeight = fullLayout.height.coerceAtLeast(16)

        val pillWidth = (textWidth + pillPadH * 2f).coerceAtLeast(32f)
        val pillHeight = (textHeight + pillPadV * 2f).coerceAtLeast(32f)
        val bitmapWidth = (pillWidth + outerBleed * 2f).roundToInt().coerceAtLeast(32)
        val bitmapHeight = (pillHeight + outerBleed * 2f).roundToInt().coerceAtLeast(32)

        val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val pillRect = RectF(
            outerBleed,
            outerBleed,
            outerBleed + pillWidth,
            outerBleed + pillHeight,
        )

        // 1. Background Pill / Bubble layer
        if (clip.overlayBgPillEnabled) {
            val radius = style.pillCornerRadiusDp.coerceAtLeast(0f) * scale
            val effectiveBgColor = applyAlphaToArgb(clip.overlayBgColorArgb, style.pillOpacity).toInt()
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = effectiveBgColor
                this.style = Paint.Style.FILL
            }
            canvas.drawRoundRect(pillRect, radius, radius, bgPaint)

            if (style.pillBorderEnabled) {
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = style.pillBorderColorArgb.toInt()
                    this.style = Paint.Style.STROKE
                    strokeWidth = 1.5f * scale
                }
                canvas.drawRoundRect(pillRect, radius, radius, borderPaint)
            }
        }

        if (displayText.isEmpty()) {
            return bitmap
        }

        val textOriginX = pillRect.left + (pillWidth - fullLayout.width) / 2f
        val textOriginY = pillRect.top + pillPadV

        // 2. Outer Glow layer
        if (style.glowEnabled && style.glowBlurDp > 0f && style.glowIntensity > 0f) {
            val glowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                textSize = fontSizePx
                this.typeface = typeface
                letterSpacing = style.letterSpacingEm.coerceIn(-0.1f, 0.45f)
                color = applyAlphaToArgb(style.glowColorArgb, style.glowIntensity).toInt()
                this.style = Paint.Style.FILL_AND_STROKE
                strokeWidth = 1.5f * scale
                maskFilter = BlurMaskFilter(
                    (style.glowBlurDp * scale * 0.75f).coerceAtLeast(0.5f),
                    BlurMaskFilter.Blur.NORMAL,
                )
            }
            drawStyledTextPass(
                canvas = canvas,
                displayText = displayText,
                paint = glowPaint,
                originX = textOriginX,
                originY = textOriginY,
                layoutWidthPx = layoutWidthPx,
                alignment = alignment,
                lineHeightMultiplier = style.lineHeightMultiplier,
                textFrame = textFrame,
                waveAmpPx = fontSizePx * 0.14f,
            )
        }

        // 3. Drop Shadow layer
        if (style.shadowEnabled && style.shadowOpacity > 0f) {
            val shadowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                textSize = fontSizePx
                this.typeface = typeface
                letterSpacing = style.letterSpacingEm.coerceIn(-0.1f, 0.45f)
                color = applyAlphaToArgb(style.shadowColorArgb, style.shadowOpacity).toInt()
                this.style = Paint.Style.FILL
                if (style.shadowBlurDp > 0.2f) {
                    maskFilter = BlurMaskFilter(
                        (style.shadowBlurDp * scale * 0.65f).coerceAtLeast(0.5f),
                        BlurMaskFilter.Blur.NORMAL,
                    )
                }
            }
            drawStyledTextPass(
                canvas = canvas,
                displayText = displayText,
                paint = shadowPaint,
                originX = textOriginX + style.shadowOffsetXDp * scale,
                originY = textOriginY + style.shadowOffsetYDp * scale,
                layoutWidthPx = layoutWidthPx,
                alignment = alignment,
                lineHeightMultiplier = style.lineHeightMultiplier,
                textFrame = textFrame,
                waveAmpPx = fontSizePx * 0.14f,
            )
        }

        // 4. Stroke / Outline layer
        if (style.strokeEnabled && style.strokeWidthDp > 0f) {
            val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                textSize = fontSizePx
                this.typeface = typeface
                letterSpacing = style.letterSpacingEm.coerceIn(-0.1f, 0.45f)
                color = style.strokeColorArgb.toInt()
                this.style = Paint.Style.STROKE
                strokeWidth = style.strokeWidthDp * scale * 1.4f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            drawStyledTextPass(
                canvas = canvas,
                displayText = displayText,
                paint = strokePaint,
                originX = textOriginX,
                originY = textOriginY,
                layoutWidthPx = layoutWidthPx,
                alignment = alignment,
                lineHeightMultiplier = style.lineHeightMultiplier,
                textFrame = textFrame,
                waveAmpPx = fontSizePx * 0.14f,
            )
        }

        // 5. Primary Fill layer (Solid or Linear Gradient)
        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = fontSizePx
            this.typeface = typeface
            letterSpacing = style.letterSpacingEm.coerceIn(-0.1f, 0.45f)
            if (style.fillMode == TextFillMode.GRADIENT) {
                val angleRad = style.gradientAngleDeg * (PI / 180.0)
                val cx = layoutWidthPx / 2f
                val cy = textHeight / 2f
                val halfLen = max(layoutWidthPx, textHeight) / 2f
                val dx = (cos(angleRad) * halfLen).toFloat()
                val dy = (sin(angleRad) * halfLen).toFloat()
                shader = LinearGradient(
                    cx - dx,
                    cy - dy,
                    cx + dx,
                    cy + dy,
                    style.gradientStartArgb.toInt(),
                    style.gradientEndArgb.toInt(),
                    Shader.TileMode.CLAMP,
                )
            } else {
                color = clip.overlayTextColorArgb.toInt()
            }
        }
        drawStyledTextPass(
            canvas = canvas,
            displayText = displayText,
            paint = fillPaint,
            originX = textOriginX,
            originY = textOriginY,
            layoutWidthPx = layoutWidthPx,
            alignment = alignment,
            lineHeightMultiplier = style.lineHeightMultiplier,
            textFrame = textFrame,
            waveAmpPx = fontSizePx * 0.14f,
        )

        return bitmap
    }

    private fun buildStaticLayout(
        text: String,
        paint: TextPaint,
        widthPx: Int,
        alignment: Layout.Alignment,
        lineHeightMultiplier: Float,
    ): StaticLayout {
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(16))
            .setAlignment(alignment)
            .setLineSpacing(0f, lineHeightMultiplier.coerceIn(0.8f, 2.2f))
            .setIncludePad(false)
            .build()
    }

    private fun drawStyledTextPass(
        canvas: Canvas,
        displayText: String,
        paint: TextPaint,
        originX: Float,
        originY: Float,
        layoutWidthPx: Int,
        alignment: Layout.Alignment,
        lineHeightMultiplier: Float,
        textFrame: EvaluatedTextFrame?,
        waveAmpPx: Float,
    ) {
        if (textFrame?.isWaveActive == true) {
            val layout = buildStaticLayout(displayText, paint, layoutWidthPx, alignment, lineHeightMultiplier)
            var globalCharIdx = 0
            for (line in 0 until layout.lineCount) {
                val start = layout.getLineStart(line)
                val end = layout.getLineEnd(line)
                val lineLeft = originX + layout.getLineLeft(line)
                val baseline = originY + layout.getLineBaseline(line)
                var cursorX = lineLeft
                for (i in start until end) {
                    val ch = displayText[i]
                    if (ch == '\n') continue
                    val s = ch.toString()
                    val yOffset = sin(textFrame.wavePhaseRad + globalCharIdx * 0.55f) * waveAmpPx
                    canvas.drawText(s, cursorX, baseline + yOffset, paint)
                    cursorX += paint.measureText(s)
                    globalCharIdx++
                }
            }
        } else {
            val layout = buildStaticLayout(displayText, paint, layoutWidthPx, alignment, lineHeightMultiplier)
            canvas.save()
            canvas.translate(originX, originY)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    fun loadPipBitmap(context: Context, sourceUri: String): Bitmap {
        val decoded = runCatching {
            val uri = Uri.parse(sourceUri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            val sampleSize = calculateInSampleSize(
                bounds.outWidth,
                bounds.outHeight,
                OverlayRendererMath.MAX_PIP_DECODE_EDGE_PX,
            )
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = openStream(context, uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return fallbackPipBitmap()

            val exifRotation = readExifRotationDegrees(context, uri)
            if (exifRotation != 0) {
                val matrix = Matrix().apply { postRotate(exifRotation.toFloat()) }
                val rotated = Bitmap.createBitmap(
                    rawBitmap,
                    0,
                    0,
                    rawBitmap.width,
                    rawBitmap.height,
                    matrix,
                    true,
                )
                if (rotated !== rawBitmap) {
                    rawBitmap.recycle()
                }
                rotated
            } else {
                rawBitmap
            }
        }.getOrNull()

        return decoded ?: fallbackPipBitmap()
    }

    private fun resolveTypeface(
        context: Context?,
        fontFamily: OverlayFontFamily,
        fontWeight: Int,
        isItalic: Boolean,
    ): Typeface {
        val resId = when (fontFamily) {
            OverlayFontFamily.SANS -> R.font.plus_jakarta_sans
            OverlayFontFamily.DISPLAY -> R.font.space_grotesk
            OverlayFontFamily.MONO -> R.font.jetbrains_mono
            OverlayFontFamily.SERIF -> R.font.playfair_display
            OverlayFontFamily.HANDWRITTEN -> R.font.caveat
        }
        val loaded = if (context != null) {
            runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()
        } else {
            null
        }
        val base = loaded ?: when (fontFamily) {
            OverlayFontFamily.MONO -> Typeface.MONOSPACE
            OverlayFontFamily.SERIF -> Typeface.SERIF
            OverlayFontFamily.HANDWRITTEN -> Typeface.create("cursive", Typeface.NORMAL)
            else -> Typeface.SANS_SERIF
        }
        val isBold = fontWeight >= 600
        val styleInt = when {
            isBold && isItalic -> Typeface.BOLD_ITALIC
            isBold -> Typeface.BOLD
            isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return Typeface.create(base, styleInt)
    }

    private fun openStream(context: Context, uri: Uri) = when (uri.scheme) {
        "file" -> uri.path?.let { File(it).takeIf(File::exists)?.inputStream() }
        else -> context.contentResolver.openInputStream(uri)
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Int {
        return runCatching {
            openStream(context, uri)?.use { input ->
                val exif = ExifInterface(input)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var inSampleSize = 1
        val largest = max(width, height)
        if (largest <= 0) return 1
        while (largest / inSampleSize > maxEdge * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun fallbackPipBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0x6600E5FF)
        return bmp
    }
}

@OptIn(UnstableApi::class)
class TimelineBitmapOverlay(
    private val context: Context,
    private val clip: TimelineClip,
) : BitmapOverlay() {

    @Volatile
    private var videoSize: Size = Size(
        OverlayRendererMath.REFERENCE_CANVAS_WIDTH_PX.toInt(),
        1920,
    )

    private val requiresPerFrameBitmap: Boolean = clip.clipKind == ClipKind.TEXT_OVERLAY && (
        clip.textStyle.animationIn == TextAnimationType.TYPEWRITER ||
            clip.textStyle.animationOut == TextAnimationType.TYPEWRITER ||
            clip.textStyle.animationIn == TextAnimationType.WAVE ||
            clip.textStyle.animationOut == TextAnimationType.WAVE ||
            clip.textStyle.animationLoop == TextAnimationType.WAVE
        )

    private var cachedBucket: Long = Long.MIN_VALUE
    private var cachedBitmap: Bitmap? = null
    private val previousBitmaps = mutableListOf<Bitmap>()

    private fun resolveBitmapForUs(presentationTimeUs: Long): Bitmap {
        if (!requiresPerFrameBitmap) {
            cachedBitmap?.let { if (!it.isRecycled) return it }
            val created = OverlayBitmapRenderer.renderClipBitmap(context, clip)
            cachedBitmap = created
            return created
        }

        val localMs = (presentationTimeUs / 1_000L - clip.startTimeMs)
            .coerceIn(0L, clip.durationMs.coerceAtLeast(0L))
        // ~30fps frame bucket keeps typewriter/wave smooth without starving RAM during 4K exports.
        val bucket = localMs / 33L
        val current = cachedBitmap
        if (bucket == cachedBucket && current != null && !current.isRecycled) {
            return current
        }

        val textFrame = TextAnimationEvaluator.evaluate(clip, localMs)
        val rendered = OverlayBitmapRenderer.renderClipBitmap(context, clip, textFrame)
        if (current != null && current !== rendered) {
            previousBitmaps.add(current)
            if (previousBitmaps.size > 4) {
                val oldest = previousBitmaps.removeAt(0)
                if (!oldest.isRecycled) oldest.recycle()
            }
        }
        cachedBucket = bucket
        cachedBitmap = rendered
        return rendered
    }

    override fun configure(videoSize: Size) {
        super.configure(videoSize)
        if (videoSize.width > 0 && videoSize.height > 0) {
            this.videoSize = videoSize
        }
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap = resolveBitmapForUs(presentationTimeUs)

    override fun getOverlaySettings(presentationTimeUs: Long): StaticOverlaySettings {
        val bmp = resolveBitmapForUs(presentationTimeUs)
        return OverlayRendererMath.computeMedia3OverlaySettings(
            clip = clip,
            videoSize = videoSize,
            bitmapWidthPx = bmp.width,
            presentationTimeUs = presentationTimeUs,
        )
    }

    override fun release() {
        super.release()
        cachedBitmap?.let {
            if (!it.isRecycled) it.recycle()
        }
        cachedBitmap = null
        previousBitmaps.forEach { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        previousBitmaps.clear()
    }
}
