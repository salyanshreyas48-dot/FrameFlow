package com.example

import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.ClipKind
import com.example.domain.model.EasingType
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.TextAlignMode
import com.example.domain.model.TextAnimationEvaluator
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextFillMode
import com.example.domain.model.TextPillPreset
import com.example.domain.model.TextStyleCodec
import com.example.domain.model.TextStyleSpec
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineProject
import com.example.domain.model.TimelineState
import com.example.domain.model.TimelineTrack
import com.example.domain.model.TrackType
import com.example.domain.timeline.TimelineCommand
import com.example.domain.timeline.TimelineReducer
import com.example.media.OverlayBitmapRenderer
import com.example.media.OverlayRendererMath
import androidx.media3.common.util.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProTypographyEngineTest {

    private fun sampleTextClip(
        text: String = "FrameFlow Pro",
        fontFamily: OverlayFontFamily = OverlayFontFamily.DISPLAY,
        durationMs: Long = 3_000L,
        textStyle: TextStyleSpec = TextStyleSpec(),
    ): TimelineClip = TimelineClip(
        id = 42L,
        projectId = 1L,
        trackId = 7L,
        sourceUri = "overlay://text/42",
        displayName = text,
        startTimeMs = 1_000L,
        durationMs = durationMs,
        sourceDurationMs = 60_000L,
        trimStartMs = 0L,
        trimEndMs = durationMs,
        speed = 1f,
        volume = 0f,
        orderIndex = 0,
        clipKind = ClipKind.TEXT_OVERLAY,
        overlayText = text,
        overlayFontFamily = fontFamily,
        overlayFontSizeSp = 32f,
        overlayTextColorArgb = 0xFFF3F5F8L,
        overlayBgColorArgb = 0xCC0E1014L,
        overlayBgPillEnabled = true,
        textStyle = textStyle,
    )

    private fun sampleState(clip: TimelineClip, trackLocked: Boolean = false): TimelineState {
        val track = TimelineTrack(
            id = clip.trackId,
            projectId = clip.projectId,
            type = TrackType.OVERLAY,
            label = "O1",
            orderIndex = 0,
            isMuted = false,
            isLocked = trackLocked,
            isHidden = false,
            clips = listOf(clip),
            transitions = emptyList(),
        )
        return TimelineState(
            project = TimelineProject(
                id = 1L,
                title = "Typography Test",
                aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
                targetFps = FrameRatePreset.FPS_30,
                createdAtMs = 0L,
                updatedAtMs = 0L,
                playheadMs = 1_000L,
                durationMs = clip.endTimeMs,
                trackCount = 1,
                clipCount = 1,
            ),
            tracks = listOf(track),
            playheadMs = 1_000L,
            totalDurationMs = clip.endTimeMs,
            canUndo = false,
            canRedo = false,
            activeSnapshotIndex = 0,
            snapshotCount = 1,
        )
    }

    @Test
    fun codec_roundTripPreservesAllTypographyFields() {
        val original = TextStyleSpec(
            fontWeight = 400,
            isItalic = true,
            letterSpacingEm = 0.14f,
            lineHeightMultiplier = 1.45f,
            textAlign = TextAlignMode.RIGHT,
            isAllCaps = true,
            fillMode = TextFillMode.GRADIENT,
            gradientStartArgb = 0xFF00E5FFL,
            gradientEndArgb = 0xFFFF5A79L,
            gradientAngleDeg = 45f,
            strokeEnabled = true,
            strokeColorArgb = 0xFF000000L,
            strokeWidthDp = 3.5f,
            pillOpacity = 0.55f,
            pillCornerRadiusDp = 20f,
            pillPaddingHDp = 24f,
            pillPaddingVDp = 12f,
            pillBorderEnabled = true,
            pillBorderColorArgb = 0xFF00E5FFL,
            shadowEnabled = true,
            shadowColorArgb = 0xFF111827L,
            shadowOffsetXDp = 2f,
            shadowOffsetYDp = 6f,
            shadowBlurDp = 12f,
            shadowOpacity = 0.78f,
            glowEnabled = true,
            glowColorArgb = 0xFF8B5CF6L,
            glowIntensity = 0.85f,
            glowBlurDp = 18f,
            animationIn = TextAnimationType.TYPEWRITER,
            animationInDurationMs = 800L,
            animationInEasing = EasingType.EASE_OUT,
            animationOut = TextAnimationType.SLIDE_DOWN,
            animationOutDurationMs = 500L,
            animationOutEasing = EasingType.EASE_IN,
            animationLoop = TextAnimationType.WAVE,
            animationLoopDurationMs = 1_400L,
        )

        val encoded = TextStyleCodec.encode(original)
        val decoded = TextStyleCodec.decode(encoded)

        assertEquals(original, decoded)
        assertTrue(decoded.hasActiveMotion)
    }

    @Test
    fun textAnimationEvaluator_typewriterAndFadeAndWaveWork() {
        val typewriterClip = sampleTextClip(
            text = "Hello World",
            textStyle = TextStyleSpec(
                animationIn = TextAnimationType.TYPEWRITER,
                animationInDurationMs = 1_000L,
                animationOut = TextAnimationType.FADE,
                animationOutDurationMs = 500L,
                animationLoop = TextAnimationType.WAVE,
                animationLoopDurationMs = 1_000L,
            ),
        )

        val atStart = TextAnimationEvaluator.evaluate(typewriterClip, clipLocalMs = 200L)
        assertTrue(atStart.visibleCharCount < "Hello World".length)
        assertTrue(atStart.isWaveActive)

        val atMiddle = TextAnimationEvaluator.evaluate(typewriterClip, clipLocalMs = 1_500L)
        assertEquals(Int.MAX_VALUE, atMiddle.visibleCharCount)
        assertTrue(atMiddle.alpha > 0.99f)
        assertTrue(atMiddle.isWaveActive)

        val nearEnd = TextAnimationEvaluator.evaluate(typewriterClip, clipLocalMs = 2_900L)
        assertTrue(nearEnd.alpha < 0.5f)
    }

    @Test
    fun textAnimationEvaluator_slideUpAndPopMoveTransform() {
        val slideClip = sampleTextClip(
            textStyle = TextStyleSpec(
                animationIn = TextAnimationType.SLIDE_UP,
                animationInDurationMs = 600L,
            ),
        )
        val early = TextAnimationEvaluator.evaluate(slideClip, clipLocalMs = 50L)
        val settled = TextAnimationEvaluator.evaluate(slideClip, clipLocalMs = 1_000L)
        assertTrue(early.offsetYNorm > 0.05f)
        assertEquals(0f, settled.offsetYNorm, 0.001f)

        val popClip = sampleTextClip(
            textStyle = TextStyleSpec(
                animationIn = TextAnimationType.POP,
                animationInDurationMs = 600L,
            ),
        )
        val popEarly = TextAnimationEvaluator.evaluate(popClip, clipLocalMs = 60L)
        assertTrue(popEarly.scaleX < 0.8f)
    }

    @Test
    fun pillPresets_applyExpectedColorsAndBorders() {
        val base = TextStyleSpec()

        val (noneOn, _) = base.applyPillPreset(TextPillPreset.NONE)
        assertFalse(noneOn)

        val (glassOn, glassPair) = base.applyPillPreset(TextPillPreset.CLEAN_GLASS)
        assertTrue(glassOn)
        assertTrue(glassPair.second.pillBorderEnabled)

        val (neonOn, neonPair) = base.applyPillPreset(TextPillPreset.NEON_OUTLINE)
        assertTrue(neonOn)
        assertTrue(neonPair.second.pillBorderEnabled)
        assertTrue(neonPair.second.glowEnabled)

        val (markerOn, markerPair) = base.applyPillPreset(TextPillPreset.HIGHLIGHT_MARKER)
        assertTrue(markerOn)
        assertEquals(0xFFFACC15L, markerPair.first)
    }

    @Test
    fun reducer_updateTextClipProStyle_mutatesAndRespectsLockedTrack() {
        val clip = sampleTextClip()
        val style = TextStyleSpec(
            fillMode = TextFillMode.GRADIENT,
            strokeEnabled = true,
            strokeWidthDp = 40f, // should clamp to 12f
            isAllCaps = true,
        )
        val cmd = TimelineCommand.UpdateTextClipProStyle(
            clipId = clip.id,
            text = "  Launch Day  ",
            fontFamily = OverlayFontFamily.HANDWRITTEN,
            fontSizeSp = 40f,
            textColorArgb = 0xFF00E5FFL,
            bgColorArgb = 0xFF0E1014L,
            bgPillEnabled = true,
            textStyle = style,
        )

        val result = TimelineReducer.reduce(sampleState(clip, trackLocked = false), cmd)
        assertTrue(result.mutated)
        val updated = result.tracks.first().clips.first()
        assertEquals("Launch Day", updated.overlayText)
        assertEquals(OverlayFontFamily.HANDWRITTEN, updated.overlayFontFamily)
        assertEquals(12f, updated.textStyle.strokeWidthDp, 0.001f)
        assertTrue(updated.textStyle.isAllCaps)

        val lockedResult = TimelineReducer.reduce(sampleState(clip, trackLocked = true), cmd)
        assertFalse(lockedResult.mutated)
    }

    @Test
    fun overlayBitmapRenderer_rendersMultiLayerHandwrittenBitmap() {
        val context = RuntimeEnvironment.getApplication()
        val clip = sampleTextClip(
            text = "Kinetic Title",
            fontFamily = OverlayFontFamily.HANDWRITTEN,
            textStyle = TextStyleSpec(
                isItalic = true,
                fillMode = TextFillMode.GRADIENT,
                strokeEnabled = true,
                strokeWidthDp = 2.5f,
                shadowEnabled = true,
                glowEnabled = true,
                pillBorderEnabled = true,
                animationLoop = TextAnimationType.WAVE,
            ),
        )
        val frame = TextAnimationEvaluator.evaluate(clip, clipLocalMs = 350L)
        val bitmap = OverlayBitmapRenderer.renderTextBitmap(context, clip, frame)

        assertTrue(bitmap.width > 64)
        assertTrue(bitmap.height > 40)
        bitmap.recycle()
    }

    @Test
    fun overlayRendererMath_combinesAnimationAlphaAndVisibility() {
        val clip = sampleTextClip(
            textStyle = TextStyleSpec(
                animationIn = TextAnimationType.FADE,
                animationInDurationMs = 1_000L,
            ),
        )
        val early = OverlayRendererMath.computeMedia3OverlaySettings(
            clip = clip,
            videoSize = Size(1080, 1920),
            bitmapWidthPx = 420,
            presentationTimeUs = (clip.startTimeMs + 100L) * 1_000L,
        )
        val outside = OverlayRendererMath.computeMedia3OverlaySettings(
            clip = clip,
            videoSize = Size(1080, 1920),
            bitmapWidthPx = 420,
            presentationTimeUs = (clip.endTimeMs + 500L) * 1_000L,
        )

        assertTrue(early.alphaScale < 0.35f)
        assertEquals(0f, outside.alphaScale, 0.001f)
    }
}
