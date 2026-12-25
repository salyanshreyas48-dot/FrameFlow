package com.example

import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.ClipKeyframes
import com.example.domain.model.ClipKind
import com.example.domain.model.ClipMask
import com.example.domain.model.EasingCurve
import com.example.domain.model.EasingType
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeCodec
import com.example.domain.model.KeyframeEvaluator
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.KeyframeTrack
import com.example.domain.model.MaskShape
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineProject
import com.example.domain.model.TimelineState
import com.example.domain.model.TimelineTrack
import com.example.domain.model.TrackType
import com.example.domain.timeline.TimelineCommand
import com.example.domain.timeline.TimelineReducer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KeyframeAndMaskTest {

    private fun sampleTimeline(clip: TimelineClip = sampleClip()): TimelineState {
        val project = TimelineProject(
            id = 1L,
            title = "KF Test",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetFps = FrameRatePreset.FPS_30,
            createdAtMs = 0L,
            updatedAtMs = 0L,
            playheadMs = 0L,
            durationMs = clip.endTimeMs,
            trackCount = 1,
            clipCount = 1,
        )
        val track = TimelineTrack(
            id = 10L,
            projectId = 1L,
            type = TrackType.VIDEO,
            label = "V1",
            orderIndex = 0,
            isMuted = false,
            isLocked = false,
            isHidden = false,
            clips = listOf(clip),
            transitions = emptyList(),
        )
        return TimelineState(
            project = project,
            tracks = listOf(track),
            totalDurationMs = clip.endTimeMs,
            playheadMs = 0L,
            canUndo = false,
            canRedo = false,
            activeSnapshotIndex = 0,
            snapshotCount = 1,
        )
    }

    private fun sampleClip(
        id: Long = 100L,
        startTimeMs: Long = 0L,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 4_000L,
    ): TimelineClip = TimelineClip(
        id = id,
        projectId = 1L,
        trackId = 10L,
        displayName = "Clip.mp4",
        sourceUri = "content://frameflow/local/clip",
        sourceDurationMs = 4_000L,
        durationMs = (trimEndMs - trimStartMs).coerceAtLeast(250L),
        trimStartMs = trimStartMs,
        trimEndMs = trimEndMs,
        startTimeMs = startTimeMs,
        speed = 1.0f,
        volume = 1.0f,
        orderIndex = 0,
        clipKind = ClipKind.MEDIA,
    )

    @Test
    fun evaluator_linearInterpolation_exactMidpointAndClamping() {
        val track = KeyframeTrack(
            listOf(
                Keyframe(500L, 1.0f, EasingCurve.LINEAR),
                Keyframe(1500L, 2.0f, EasingCurve.LINEAR),
            ),
        )
        assertEquals(1.0f, KeyframeEvaluator.evaluate(track, 0L, 0.5f), 0.0001f)
        assertEquals(1.5f, KeyframeEvaluator.evaluate(track, 1000L, 0.5f), 0.0001f)
        assertEquals(2.0f, KeyframeEvaluator.evaluate(track, 3000L, 0.5f), 0.0001f)
    }

    @Test
    fun evaluator_overshootAndBounce_behaveAsExpected() {
        val overshootY = KeyframeEvaluator.applyEasing(0.6f, EasingCurve.OVERSHOOT)
        assertTrue("Overshoot curve should exceed 1.0f at t=0.6f, got $overshootY", overshootY > 1.0f)

        val bounceEnd = KeyframeEvaluator.applyEasing(1.0f, EasingCurve.BOUNCE)
        assertEquals(1.0f, bounceEnd, 0.0001f)

        val bounceMid = KeyframeEvaluator.applyEasing(0.5f, EasingCurve.BOUNCE)
        assertTrue("Bounce curve mid should be inside (0,1)", bounceMid in 0.1f..0.99f)
    }

    @Test
    fun evaluator_singleKeyframeAndEmptyFallback() {
        val empty = KeyframeTrack<Float>()
        assertEquals(0.42f, KeyframeEvaluator.evaluate(empty, 500L, 0.42f), 0.0001f)

        val single = KeyframeTrack(listOf(Keyframe(1200L, 0.77f, EasingCurve.SMOOTH)))
        assertEquals(0.77f, KeyframeEvaluator.evaluate(single, 0L, 0.1f), 0.0001f)
        assertEquals(0.77f, KeyframeEvaluator.evaluate(single, 9000L, 0.1f), 0.0001f)
    }

    @Test
    fun evaluator_easeInAndEaseOut_symmetry() {
        val easeInMid = KeyframeEvaluator.applyEasing(0.25f, EasingCurve.EASE_IN)
        val easeOutMid = KeyframeEvaluator.applyEasing(0.25f, EasingCurve.EASE_OUT)
        assertTrue("EaseIn starts slower than linear", easeInMid < 0.25f)
        assertTrue("EaseOut starts faster than linear", easeOutMid > 0.25f)
    }

    @Test
    fun codec_roundTripPreservesAllTracksAndCustomBezier() {
        val custom = EasingCurve(EasingType.CUSTOM_BEZIER, 0.22f, 1.38f, 0.61f, -0.12f)
        val original = ClipKeyframes(
            positionX = KeyframeTrack(listOf(Keyframe(0L, 0.2f, EasingCurve.SMOOTH))),
            positionY = KeyframeTrack(listOf(Keyframe(500L, 0.8f, EasingCurve.LINEAR))),
            scale = KeyframeTrack(listOf(Keyframe(100L, 1.0f, custom), Keyframe(900L, 1.8f, EasingCurve.OVERSHOOT))),
            rotation = KeyframeTrack(listOf(Keyframe(200L, 45f, EasingCurve.SNAPPY))),
            opacity = KeyframeTrack(listOf(Keyframe(0L, 0.0f, EasingCurve.LINEAR), Keyframe(300L, 1.0f, EasingCurve.BOUNCE))),
            volume = KeyframeTrack(listOf(Keyframe(0L, 1.2f, EasingCurve.EASE_IN))),
            blur = KeyframeTrack(listOf(Keyframe(400L, 0.6f, EasingCurve.EASE_OUT))),
        )
        val encoded = KeyframeCodec.encode(original)
        val decoded = KeyframeCodec.decode(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun reducer_toggleKeyframeAtPlayhead_addsAndRemoves() {
        val state0 = sampleTimeline()
        val addRes = TimelineReducer.reduce(
            state0,
            TimelineCommand.ToggleKeyframeAtPlayhead(clipId = 100L, playheadMs = 1_200L),
        )
        assertTrue(addRes.mutated)
        val clipAfterAdd = addRes.tracks.first().clips.first()
        assertTrue(clipAfterAdd.keyframes.hasKeyframeNear(1_200L))

        val state1 = state0.copy(tracks = addRes.tracks)
        val removeRes = TimelineReducer.reduce(
            state1,
            TimelineCommand.ToggleKeyframeAtPlayhead(clipId = 100L, playheadMs = 1_220L),
        )
        assertTrue(removeRes.mutated)
        val clipAfterRemove = removeRes.tracks.first().clips.first()
        assertFalse(clipAfterRemove.keyframes.hasKeyframeNear(1_200L))
    }

    @Test
    fun reducer_autoKeyframeOnOverlayTransformAndAudioVolume() {
        val seeded = sampleClip().copy(
            clipKind = ClipKind.TEXT_OVERLAY,
            keyframes = ClipKeyframes(
                positionX = KeyframeTrack(listOf(Keyframe(0L, 0.5f, EasingCurve.LINEAR))),
                volume = KeyframeTrack(listOf(Keyframe(0L, 1.0f, EasingCurve.LINEAR))),
            ),
        )
        val state0 = sampleTimeline(seeded)

        val transformRes = TimelineReducer.reduce(
            state0,
            TimelineCommand.UpdateOverlayTransform(
                clipId = 100L,
                posX = 0.72f,
                posY = 0.35f,
                scale = 1.4f,
                rotationDeg = 18f,
                playheadMs = 2_000L,
            ),
        )
        assertTrue(transformRes.mutated)
        val transformedClip = transformRes.tracks.first().clips.first()
        assertEquals(2, transformedClip.keyframes.positionX.size)
        assertEquals(0.72f, KeyframeEvaluator.evaluate(transformedClip.keyframes.positionX, 2_000L), 0.001f)

        val audioRes = TimelineReducer.reduce(
            state0.copy(tracks = transformRes.tracks),
            TimelineCommand.UpdateClipAudio(
                clipId = 100L,
                volume = 1.65f,
                fadeInMs = 0L,
                fadeOutMs = 0L,
                isMuted = false,
                playheadMs = 2_000L,
            ),
        )
        assertTrue(audioRes.mutated)
        val audioClip = audioRes.tracks.first().clips.first()
        assertEquals(2, audioClip.keyframes.volume.size)
        assertEquals(1.65f, KeyframeEvaluator.evaluate(audioClip.keyframes.volume, 2_000L), 0.001f)
    }

    @Test
    fun reducer_setKeyframeEasing_updatesTargetCurve() {
        val seeded = sampleClip().copy(
            keyframes = ClipKeyframes(
                scale = KeyframeTrack(
                    listOf(
                        Keyframe(0L, 1.0f, EasingCurve.LINEAR),
                        Keyframe(1_000L, 1.5f, EasingCurve.LINEAR),
                    ),
                ),
            ),
        )
        val state0 = sampleTimeline(seeded)
        val res = TimelineReducer.reduce(
            state0,
            TimelineCommand.SetKeyframeEasing(
                clipId = 100L,
                property = KeyframeProperty.SCALE,
                timeOffsetMs = 0L,
                easing = EasingCurve.OVERSHOOT,
            ),
        )
        assertTrue(res.mutated)
        val updatedEasing = res.tracks.first().clips.first().keyframes.scale.keyframes.first().easing
        assertEquals(EasingType.OVERSHOOT, updatedEasing.type)
    }

    @Test
    fun reducer_updateClipMask_clampsBoundsAndPreservesInvert() {
        val state0 = sampleTimeline()
        val mask = ClipMask(
            shape = MaskShape.RECTANGLE,
            centerX = 1.8f,
            centerY = -0.3f,
            width = 4.0f,
            height = 0.01f,
            rotationDeg = 27f,
            feather = 1.6f,
            cornerRadius = -0.2f,
            inverted = true,
        )
        val res = TimelineReducer.reduce(
            state0,
            TimelineCommand.UpdateClipMask(clipId = 100L, mask = mask),
        )
        assertTrue(res.mutated)
        val saved = res.tracks.first().clips.first().mask
        assertEquals(MaskShape.RECTANGLE, saved.shape)
        assertTrue(saved.centerX <= 1.0f)
        assertTrue(saved.centerY >= 0.0f)
        assertTrue(saved.feather in 0.0f..1.0f)
        assertTrue(saved.cornerRadius in 0.0f..1.0f)
        assertTrue(saved.inverted)
        assertEquals(MaskShape.HEART, ClipMask.defaultFor(MaskShape.HEART).shape)
    }
}
