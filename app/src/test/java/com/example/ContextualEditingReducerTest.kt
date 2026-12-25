package com.example

import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.ClipKind
import com.example.domain.model.ColorAdjustParam
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.SpeedCurveCodec
import com.example.domain.model.SpeedCurvePreset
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

class ContextualEditingReducerTest {

    private fun baseState(
        extraTracks: List<TimelineTrack> = emptyList(),
    ): TimelineState {
        val videoClip = TimelineClip(
            id = 10L,
            projectId = 1L,
            trackId = 1L,
            sourceUri = "file:///tmp/a.mp4",
            displayName = "ClipA",
            startTimeMs = 0L,
            durationMs = 4_000L,
            sourceDurationMs = 4_000L,
            trimStartMs = 0L,
            trimEndMs = 4_000L,
            speed = 1.0f,
            volume = 1.0f,
            orderIndex = 0,
        )
        val videoClip2 = videoClip.copy(
            id = 11L,
            displayName = "ClipB",
            startTimeMs = 4_000L,
            durationMs = 3_000L,
            sourceDurationMs = 3_000L,
            trimEndMs = 3_000L,
            orderIndex = 1,
        )
        val videoTrack = TimelineTrack(
            id = 1L,
            projectId = 1L,
            type = TrackType.VIDEO,
            label = "V1",
            orderIndex = 0,
            isMuted = false,
            isLocked = false,
            isHidden = false,
            clips = listOf(videoClip, videoClip2),
            transitions = emptyList(),
        )
        val project = TimelineProject(
            id = 1L,
            title = "Studio Test",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetFps = FrameRatePreset.FPS_30,
            createdAtMs = 0L,
            updatedAtMs = 0L,
            playheadMs = 0L,
            durationMs = 7_000L,
            trackCount = 1 + extraTracks.size,
            clipCount = 2 + extraTracks.sumOf { it.clips.size },
        )
        return TimelineState(
            project = project,
            tracks = listOf(videoTrack) + extraTracks,
            playheadMs = 0L,
            totalDurationMs = 7_000L,
            canUndo = false,
            canRedo = false,
            activeSnapshotIndex = 0,
            snapshotCount = 1,
        )
    }

    @Test
    fun setClipSpeed_supportsExtendedRangeKeepPitchAndCurve() {
        val state = baseState()
        val fastResult = TimelineReducer.reduce(
            state,
            TimelineCommand.SetClipSpeed(
                clipId = 10L,
                speed = 12.0f, // clamps to 10.0x
                keepPitch = false,
            ),
        )
        assertTrue(fastResult.mutated)
        val fastClip = fastResult.tracks.first().clips.first { it.id == 10L }
        assertEquals(10.0f, fastClip.speed, 0.001f)
        assertFalse(fastClip.keepPitch)
        assertEquals(400L, fastClip.durationMs)

        val slowResult = TimelineReducer.reduce(
            state,
            TimelineCommand.SetClipSpeed(clipId = 10L, speed = 0.05f),
        )
        val slowClip = slowResult.tracks.first().clips.first { it.id == 10L }
        assertEquals(0.1f, slowClip.speed, 0.001f)

        val montagePoints = SpeedCurvePreset.defaultPointsFor(SpeedCurvePreset.MONTAGE)
        val encoded = SpeedCurveCodec.encode(montagePoints)
        val curveResult = TimelineReducer.reduce(
            state,
            TimelineCommand.SetClipSpeed(
                clipId = 10L,
                speed = 1.0f,
                speedCurvePreset = SpeedCurvePreset.MONTAGE,
                speedCurvePoints = encoded,
            ),
        )
        val curveClip = curveResult.tracks.first().clips.first { it.id == 10L }
        assertEquals(SpeedCurvePreset.MONTAGE, curveClip.speedCurvePreset)
        assertTrue(curveClip.hasActiveSpeedCurve)
        assertEquals(5, SpeedCurveCodec.decode(curveClip.speedCurvePoints).size)
    }

    @Test
    fun updateAudioAndApplyAll_respectsLocksAndOverlays() {
        val overlayClip = TimelineClip(
            id = 50L,
            projectId = 1L,
            trackId = 2L,
            sourceUri = "overlay://text/50",
            displayName = "Title",
            startTimeMs = 0L,
            durationMs = 2_000L,
            sourceDurationMs = 2_000L,
            trimStartMs = 0L,
            trimEndMs = 2_000L,
            speed = 1.0f,
            volume = 0.0f,
            orderIndex = 0,
            clipKind = ClipKind.TEXT_OVERLAY,
        )
        val overlayTrack = TimelineTrack(
            id = 2L,
            projectId = 1L,
            type = TrackType.OVERLAY,
            label = "FX1",
            orderIndex = 1,
            isMuted = false,
            isLocked = false,
            isHidden = false,
            clips = listOf(overlayClip),
            transitions = emptyList(),
        )
        val state = baseState(extraTracks = listOf(overlayTrack))

        val single = TimelineReducer.reduce(
            state,
            TimelineCommand.UpdateClipAudio(
                clipId = 10L,
                volume = 1.75f,
                fadeInMs = 800L,
                fadeOutMs = 1_200L,
                isMuted = true,
            ),
        )
        assertTrue(single.mutated)
        val updated = single.tracks.first().clips.first { it.id == 10L }
        assertEquals(1.75f, updated.volume, 0.001f)
        assertEquals(800L, updated.fadeInMs)
        assertEquals(1_200L, updated.fadeOutMs)
        assertTrue(updated.isMuted)
        assertEquals(0f, updated.effectiveVolume, 0.001f)

        val allResult = TimelineReducer.reduce(
            state,
            TimelineCommand.ApplyAudioToAllClips(
                volume = 1.4f,
                fadeInMs = 500L,
                fadeOutMs = 500L,
                isMuted = false,
            ),
        )
        assertTrue(allResult.mutated)
        assertTrue(allResult.tracks.first().clips.all { it.volume == 1.4f && it.fadeInMs == 500L && it.fadeOutMs == 500L })
        assertEquals(0.0f, allResult.tracks[1].clips.first().volume, 0.001f)
    }

    @Test
    fun extractAudioFromClip_createsAudioLaneAndMutesVideoSource() {
        val state = baseState()
        val result = TimelineReducer.reduce(
            state,
            TimelineCommand.ExtractAudioFromClip(clipId = 10L),
        )
        assertTrue(result.mutated)
        assertEquals(2, result.tracks.size)
        val videoClip = result.tracks.first { it.type == TrackType.VIDEO }.clips.first { it.id == 10L }
        assertTrue(videoClip.isMuted)
        val audioTrack = result.tracks.first { it.type == TrackType.AUDIO }
        assertEquals(1, audioTrack.clips.size)
        val extracted = audioTrack.clips.first()
        assertFalse(extracted.isMuted)
        assertEquals(videoClip.sourceUri, extracted.sourceUri)
        assertEquals(0f, extracted.exposure, 0.001f)
    }

    @Test
    fun updateColorAdjust_persistsAllTenParamsAndRoundTrips() {
        val state = baseState()
        val result = TimelineReducer.reduce(
            state,
            TimelineCommand.UpdateClipColorAdjust(
                clipId = 10L,
                exposure = 25f,
                brightness = 0.2f,
                contrast = -0.15f,
                saturation = 40f,
                highlights = -30f,
                shadows = 35f,
                temperature = 18f,
                tint = -12f,
                sharpness = 50f,
                vignette = 28f,
            ),
        )
        assertTrue(result.mutated)
        val clip = result.tracks.first().clips.first { it.id == 10L }
        assertTrue(clip.hasAdvancedColorAdjustments)
        assertTrue(clip.hasColorOrShaderEffects)
        assertEquals(25f, clip.getColorParamValue(ColorAdjustParam.EXPOSURE), 0.1f)
        assertEquals(40f, clip.getColorParamValue(ColorAdjustParam.BRIGHTNESS), 0.5f)
        assertEquals(-30f, clip.getColorParamValue(ColorAdjustParam.CONTRAST), 0.5f)
        assertEquals(40f, clip.getColorParamValue(ColorAdjustParam.SATURATION), 0.1f)
        assertEquals(-30f, clip.getColorParamValue(ColorAdjustParam.HIGHLIGHTS), 0.1f)
        assertEquals(35f, clip.getColorParamValue(ColorAdjustParam.SHADOWS), 0.1f)
        assertEquals(18f, clip.getColorParamValue(ColorAdjustParam.TEMP), 0.1f)
        assertEquals(-12f, clip.getColorParamValue(ColorAdjustParam.TINT), 0.1f)
        assertEquals(50f, clip.getColorParamValue(ColorAdjustParam.SHARPNESS), 0.1f)
        assertEquals(28f, clip.getColorParamValue(ColorAdjustParam.VIGNETTE), 0.1f)
    }
}
