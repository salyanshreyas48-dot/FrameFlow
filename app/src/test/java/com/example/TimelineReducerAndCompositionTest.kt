package com.example

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.GlProgram
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MultipleInputVideoGraph
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.SingleInputVideoGraph
import androidx.media3.transformer.Composition
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FrameFlowDatabase
import com.example.data.repository.OfflineTimelineRepository
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.ClipKind
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.ShaderPreset
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType
import com.example.domain.timeline.TimelineCommand
import com.example.media.ClipGainAndFadeAudioProcessor
import com.example.media.CompositionPreviewController
import com.example.media.CompositionVideoMode
import com.example.media.CustomGlShaderHook
import com.example.media.DeviceExportCapabilities
import com.example.media.ExportQualityPreset
import com.example.media.ExportResolutionPreset
import com.example.media.FrameFlowClipShaderEffect
import com.example.media.OverlayBitmapRenderer
import com.example.media.OverlayRendererMath
import com.example.media.ShaderHookRegistry
import com.example.media.TimelineCompositionBuilder
import com.example.media.VideoEncoderProfile
import com.example.media.computeBitrateBps
import com.example.media.computeTransitionEnvelope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimelineReducerAndCompositionTest {

    private lateinit var database: FrameFlowDatabase
    private lateinit var repository: OfflineTimelineRepository
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, FrameFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = OfflineTimelineRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun commands_trimSplitSpeedReorderDelete_updateRoomAndUndoRedo() = runTest {
        val projectId = repository.createProject(
            title = "Edit Session",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetFps = FrameRatePreset.FPS_30,
        )

        val initial = repository.observeTimelineState(projectId).first()!!
        val videoTrackId = initial.tracks.first { it.type == TrackType.VIDEO }.id

        val appendOutcome = repository.dispatchCommand(
            projectId,
            TimelineCommand.AppendClip(
                trackId = videoTrackId,
                displayName = "Clip_1.mp4",
                sourceUri = "content://media/external/video/101",
                sourceDurationMs = 10_000L,
            ),
        )
        assertTrue(appendOutcome.mutated)
        val clipId = appendOutcome.selectedClipId!!

        // Speed 2.0x halves effective timeline duration to 5,000ms
        repository.dispatchCommand(projectId, TimelineCommand.SetClipSpeed(clipId, 2.0f))
        val afterSpeed = repository.observeTimelineState(projectId).first()!!
        assertEquals(5_000L, afterSpeed.totalDurationMs)

        // Split at 2,000ms -> Left (2,000ms) + Right (3,000ms)
        val splitOutcome = repository.dispatchCommand(
            projectId,
            TimelineCommand.SplitClipAtPlayhead(clipId, playheadMs = 2_000L),
        )
        assertTrue(splitOutcome.mutated)
        val afterSplit = repository.observeTimelineState(projectId).first()!!
        val splitClips = afterSplit.tracks.first { it.id == videoTrackId }.clips
        assertEquals(2, splitClips.size)
        assertEquals(2_000L, splitClips[0].durationMs)
        assertEquals(3_000L, splitClips[1].durationMs)
        assertEquals(2_000L, splitClips[1].startTimeMs)

        // Reorder second clip to index 0
        val secondClipId = splitClips[1].id
        repository.dispatchCommand(projectId, TimelineCommand.ReorderClip(secondClipId, toIndex = 0))
        val afterReorder = repository.observeTimelineState(projectId).first()!!
        val reordered = afterReorder.tracks.first { it.id == videoTrackId }.clips
        assertEquals(3_000L, reordered[0].durationMs)
        assertEquals(0L, reordered[0].startTimeMs)
        assertEquals(2_000L, reordered[1].durationMs)
        assertEquals(3_000L, reordered[1].startTimeMs)

        // Trim first clip
        repository.dispatchCommand(
            projectId,
            TimelineCommand.TrimClip(
                clipId = reordered[0].id,
                newTrimStartMs = reordered[0].trimStartMs + 1_000L,
                newTrimEndMs = reordered[0].trimEndMs,
            ),
        )
        val afterTrim = repository.observeTimelineState(projectId).first()!!
        assertEquals(4_500L, afterTrim.totalDurationMs)

        // Delete first clip
        val firstAfterTrimId = afterTrim.tracks.first { it.id == videoTrackId }.clips.first().id
        repository.dispatchCommand(projectId, TimelineCommand.DeleteClip(firstAfterTrimId))
        val afterDelete = repository.observeTimelineState(projectId).first()!!
        assertEquals(1, afterDelete.tracks.first { it.id == videoTrackId }.clips.size)
        assertEquals(2_000L, afterDelete.totalDurationMs)

        // Undo restores the deleted clip
        assertTrue(repository.undo(projectId))
        val afterUndo = repository.observeTimelineState(projectId).first()!!
        assertEquals(2, afterUndo.tracks.first { it.type == TrackType.VIDEO }.clips.size)
        assertEquals(4_500L, afterUndo.totalDurationMs)

        // Redo deletes it again
        assertTrue(repository.redo(projectId))
        val afterRedo = repository.observeTimelineState(projectId).first()!!
        assertEquals(1, afterRedo.tracks.first { it.type == TrackType.VIDEO }.clips.size)
    }

    @Test
    fun compositionBuilder_buildsValidMedia3CompositionWithSpeedAndClipping() = runTest {
        val projectId = repository.createProject(
            title = "Media3 Build",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            targetFps = FrameRatePreset.FPS_30,
        )
        val initial = repository.observeTimelineState(projectId).first()!!
        val videoTrackId = initial.tracks.first { it.type == TrackType.VIDEO }.id
        val audioTrackId = initial.tracks.first { it.type == TrackType.AUDIO }.id

        val vClip = repository.dispatchCommand(
            projectId,
            TimelineCommand.AppendClip(videoTrackId, "Scene.mp4", "content://media/external/video/55", 8_000L),
        ).selectedClipId!!
        repository.dispatchCommand(projectId, TimelineCommand.SetClipSpeed(vClip, 1.5f))
        repository.dispatchCommand(
            projectId,
            TimelineCommand.AppendClip(audioTrackId, "Music.mp3", "content://media/external/audio/88", 12_000L),
        )

        val state = repository.observeTimelineState(projectId).first()!!
        val built = TimelineCompositionBuilder.build(state, emptyList())

        assertTrue(built.hasPlayableMedia)
        assertNotNull(built.composition)
        assertEquals(2, built.sequenceCount)
        assertEquals(2, built.playableClipCount)
        assertEquals(CompositionVideoMode.SINGLE_VIDEO, built.videoMode)
        assertFalse(built.usesMultipleVideoSequences)
    }

    @Test
    fun multiTrack_lockBlocksEdits_andSoloIsolatesCompositionSequences() = runTest {
        val projectId = repository.createProject(
            title = "Multi-Track Session",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetFps = FrameRatePreset.FPS_30,
        )
        val initial = repository.observeTimelineState(projectId).first()!!
        val videoTrackId = initial.tracks.first { it.type == TrackType.VIDEO }.id
        val audioTrackId = initial.tracks.first { it.type == TrackType.AUDIO }.id

        val aClipId = repository.dispatchCommand(
            projectId,
            TimelineCommand.AppendClip(audioTrackId, "Voice.m4a", "content://media/external/audio/12", 5_000L),
        ).selectedClipId!!

        // Set gain & fades on audio clip
        assertTrue(repository.dispatchCommand(projectId, TimelineCommand.SetClipGain(aClipId, 1.5f)).mutated)
        assertTrue(repository.dispatchCommand(projectId, TimelineCommand.SetClipFades(aClipId, 500L, 1_000L)).mutated)

        val styled = repository.observeTimelineState(projectId).first()!!
        val styledClip = styled.tracks.first { it.id == audioTrackId }.clips.first()
        assertEquals(1.5f, styledClip.volume, 0.001f)
        assertEquals(500L, styledClip.fadeInMs)
        assertEquals(1_000L, styledClip.fadeOutMs)

        // Lock audio track -> trim & gain edits are blocked
        assertTrue(repository.dispatchCommand(projectId, TimelineCommand.ToggleTrackLock(audioTrackId)).mutated)
        assertFalse(repository.dispatchCommand(projectId, TimelineCommand.SetClipGain(aClipId, 0.2f)).mutated)
        assertFalse(repository.dispatchCommand(projectId, TimelineCommand.TrimClip(aClipId, 500L, 4_000L)).mutated)

        // Unlock audio track -> audio trim works
        assertTrue(repository.dispatchCommand(projectId, TimelineCommand.ToggleTrackLock(audioTrackId)).mutated)
        assertTrue(repository.dispatchCommand(projectId, TimelineCommand.TrimClip(aClipId, 500L, 4_500L)).mutated)

        // Audio-only sequence selects AUDIO_ONLY videoMode + SingleInputVideoGraph.Factory
        val audioOnlyState = repository.observeTimelineState(projectId).first()!!
        val audioOnlyBuilt = TimelineCompositionBuilder.build(audioOnlyState, emptyList())
        assertEquals(CompositionVideoMode.AUDIO_ONLY, audioOnlyBuilt.videoMode)
        assertTrue(CompositionPreviewController.selectVideoGraphFactory(audioOnlyBuilt.videoMode) is SingleInputVideoGraph.Factory)

        // Add primary video + overlay video -> MULTI_VIDEO selects MultipleInputVideoGraph.Factory
        repository.dispatchCommand(projectId, TimelineCommand.AddTrack(TrackType.OVERLAY))
        val withOverlay = repository.observeTimelineState(projectId).first()!!
        val overlayTrackId = withOverlay.tracks.first { it.type == TrackType.OVERLAY }.id

        repository.dispatchCommand(
            projectId,
            TimelineCommand.AppendClip(videoTrackId, "Main.mp4", "content://media/external/video/1", 6_000L),
        )
        repository.dispatchCommand(
            projectId,
            TimelineCommand.InsertClipAtPlayhead(
                trackId = overlayTrackId,
                targetTrackType = TrackType.OVERLAY,
                displayName = "Overlay.mp4",
                sourceUri = "content://media/external/video/2",
                sourceDurationMs = 2_000L,
                playheadMs = 1_500L,
            ),
        )

        val multiState = repository.observeTimelineState(projectId).first()!!
        val multiBuilt = TimelineCompositionBuilder.build(multiState, emptyList())
        assertEquals(CompositionVideoMode.MULTI_VIDEO, multiBuilt.videoMode)
        assertTrue(multiBuilt.usesMultipleVideoSequences)
        assertEquals(1, multiBuilt.gapCount)
        assertTrue(CompositionPreviewController.selectVideoGraphFactory(multiBuilt.videoMode) is MultipleInputVideoGraph.Factory)

        // Soloing audio track leaves video visible (V1 + FX1) while soloing audio stream
        repository.dispatchCommand(projectId, TimelineCommand.ToggleTrackSolo(audioTrackId))
        val soloAudioState = repository.observeTimelineState(projectId).first()!!
        val soloBuilt = TimelineCompositionBuilder.build(soloAudioState, emptyList())
        assertEquals(1, soloBuilt.audioSequenceCount)
        assertEquals(2, soloBuilt.videoSequenceCount)
    }

    @Test
    fun insertVoiceoverRecording_placesAudioClipAtPlayheadWithGap() = runTest {
        val projectId = repository.createProject(
            title = "Voiceover Timing",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetFps = FrameRatePreset.FPS_30,
        )
        val voDir = File(context.filesDir, "voiceovers").apply { mkdirs() }
        val dummyVo = File(voDir, "VO_test.m4a").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        val outcome = repository.insertVoiceoverRecording(
            projectId = projectId,
            audioFile = dummyVo,
            durationMs = 2_500L,
            playheadMs = 3_000L,
        )
        assertTrue(outcome.mutated)

        val state = repository.observeTimelineState(projectId).first()!!
        val audioClip = state.tracks.first { it.type == TrackType.AUDIO }.clips.first()
        assertEquals(3_000L, audioClip.startTimeMs)
        assertEquals(2_500L, audioClip.durationMs)

        val built = TimelineCompositionBuilder.build(state, emptyList())
        assertEquals(CompositionVideoMode.AUDIO_ONLY, built.videoMode)
        assertEquals(1, built.gapCount)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun clipGainAndFadeAudioProcessor_scalesPcmAndAppliesFadeEnvelope() {
        val processor = ClipGainAndFadeAudioProcessor(
            gain = 1.5f,
            fadeInMs = 100L,
            fadeOutMs = 100L,
            totalDurationMs = 1_000L,
        )

        // Envelope checks at 0ms (fade in start), 50ms (mid fade in), 500ms (full gain), 950ms (mid fade out)
        assertEquals(0.0f, processor.computeSampleMultiplierForMs(0L), 0.01f)
        assertEquals(0.75f, processor.computeSampleMultiplierForMs(50L), 0.02f)
        assertEquals(1.5f, processor.computeSampleMultiplierForMs(500L), 0.01f)
        assertEquals(0.75f, processor.computeSampleMultiplierForMs(950L), 0.02f)

        // Process a 16-bit mono PCM buffer after seeking to 500ms
        processor.configure(AudioProcessor.AudioFormat(1_000, 1, C.ENCODING_PCM_16BIT))
        processor.flush(AudioProcessor.StreamMetadata(500_000L))
        assertTrue(processor.isActive())

        val input = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        input.putShort(1_000)
        input.putShort(-2_000)
        input.flip()

        processor.queueInput(input)
        val output = processor.output
        assertEquals(4, output.remaining())
        assertEquals(1_500, output.short.toInt())
        assertEquals(-3_000, output.short.toInt())
    }

    @Test
    fun textAndPipOverlays_persistTransformStyleTimingAndUndoRedo() = runTest {
        val projectId = repository.createProject(
            title = "Overlay Project",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetFps = FrameRatePreset.FPS_30,
        )

        val textOutcome = repository.dispatchCommand(
            projectId,
            TimelineCommand.InsertTextOverlay(
                text = "Golden Hour",
                playheadMs = 1_000L,
                durationMs = 3_000L,
            ),
        )
        assertTrue(textOutcome.mutated)
        val textClipId = textOutcome.selectedClipId!!

        // Adding a PiP overlay at the same playhead automatically places it on a second FX track without collision
        val pipOutcome = repository.dispatchCommand(
            projectId,
            TimelineCommand.InsertPipImageOverlay(
                displayName = "Badge.png",
                sourceUri = "content://media/external/images/9",
                playheadMs = 1_500L,
                durationMs = 2_500L,
            ),
        )
        assertTrue(pipOutcome.mutated)
        val pipClipId = pipOutcome.selectedClipId!!

        // Update style, normalized transform, and timing on text overlay
        assertTrue(
            repository.dispatchCommand(
                projectId,
                TimelineCommand.UpdateOverlayStyle(
                    clipId = textClipId,
                    text = "Sunset Cut",
                    fontFamily = OverlayFontFamily.MONO,
                    fontSizeSp = 36f,
                    textColorArgb = 0xFF00E5FFL,
                    bgColorArgb = 0xCC1E293BL,
                    bgPillEnabled = false,
                ),
            ).mutated,
        )
        assertTrue(
            repository.dispatchCommand(
                projectId,
                TimelineCommand.UpdateOverlayTransform(
                    clipId = textClipId,
                    posX = 0.25f,
                    posY = 0.80f,
                    scale = 1.6f,
                    rotationDeg = -22.5f,
                ),
            ).mutated,
        )
        assertTrue(
            repository.dispatchCommand(
                projectId,
                TimelineCommand.UpdateOverlayTiming(
                    clipId = textClipId,
                    newStartTimeMs = 500L,
                    newEndTimeMs = 4_500L,
                ),
            ).mutated,
        )

        val state = repository.observeTimelineState(projectId).first()!!
        val overlayTracks = state.tracks.filter { it.type == TrackType.OVERLAY }
        assertEquals(2, overlayTracks.size)

        val updatedText = overlayTracks.flatMap { it.clips }.first { it.id == textClipId }
        assertEquals(ClipKind.TEXT_OVERLAY, updatedText.clipKind)
        assertEquals("Sunset Cut", updatedText.overlayText)
        assertEquals(OverlayFontFamily.MONO, updatedText.overlayFontFamily)
        assertEquals(36f, updatedText.overlayFontSizeSp, 0.01f)
        assertFalse(updatedText.overlayBgPillEnabled)
        assertEquals(0.25f, updatedText.overlayPosX, 0.001f)
        assertEquals(0.80f, updatedText.overlayPosY, 0.001f)
        assertEquals(1.6f, updatedText.overlayScale, 0.001f)
        assertEquals(-22.5f, updatedText.overlayRotationDeg, 0.01f)
        assertEquals(500L, updatedText.startTimeMs)
        assertEquals(4_000L, updatedText.durationMs)

        // Lock FX track -> transform edits are blocked
        val pipTrackId = overlayTracks.flatMap { it.clips }.first { it.id == pipClipId }.trackId
        repository.dispatchCommand(projectId, TimelineCommand.ToggleTrackLock(pipTrackId))
        assertFalse(
            repository.dispatchCommand(
                projectId,
                TimelineCommand.UpdateOverlayTransform(pipClipId, 0.8f, 0.2f, 2.0f, 15f),
            ).mutated,
        )

        // Undo reverts the lock, then timing
        assertTrue(repository.undo(projectId))
        assertTrue(repository.undo(projectId))
        val reverted = repository.observeTimelineState(projectId).first()!!
        val revertedText = reverted.tracks
            .flatMap { it.clips }
            .first { it.clipKind == ClipKind.TEXT_OVERLAY }
        assertEquals(1_000L, revertedText.startTimeMs)
        assertEquals(3_000L, revertedText.durationMs)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun overlayRendererAndComposition_mapNormalizedTransformAndTimeWindowing() = runTest {
        val projectId = repository.createProject(
            title = "Overlay Effects",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetFps = FrameRatePreset.FPS_30,
        )
        val initial = repository.observeTimelineState(projectId).first()!!
        val videoTrackId = initial.tracks.first { it.type == TrackType.VIDEO }.id

        repository.dispatchCommand(
            projectId,
            TimelineCommand.AppendClip(videoTrackId, "Base.mp4", "content://media/external/video/77", 8_000L),
        )
        val textId = repository.dispatchCommand(
            projectId,
            TimelineCommand.InsertTextOverlay(text = "Title", playheadMs = 1_000L, durationMs = 2_000L),
        ).selectedClipId!!
        repository.dispatchCommand(
            projectId,
            TimelineCommand.UpdateOverlayTransform(textId, posX = 0.0f, posY = 0.0f, scale = 1.5f, rotationDeg = 35f),
        )
        repository.dispatchCommand(
            projectId,
            TimelineCommand.InsertPipImageOverlay(
                displayName = "Logo.png",
                sourceUri = "content://media/external/images/33",
                playheadMs = 2_000L,
                durationMs = 2_000L,
            ),
        )

        val state = repository.observeTimelineState(projectId).first()!!
        val textClip = state.tracks.flatMap { it.clips }.first { it.id == textId }

        // Render text bitmap
        val bmp = OverlayBitmapRenderer.renderTextBitmap(context, textClip)
        assertTrue(bmp.width > 32)
        assertTrue(bmp.height > 32)

        // Coordinate & rotation & alpha windowing checks
        val insideSettings = OverlayRendererMath.computeMedia3OverlaySettings(
            clip = textClip,
            videoSize = Size(1080, 1920),
            bitmapWidthPx = bmp.width,
            presentationTimeUs = 1_500_000L,
        )
        // posX=0.02f (clamped min), posY=0.02f (clamped min) -> top-left NDC near (-0.96, +0.96)
        assertEquals(-0.96f, insideSettings.backgroundFrameAnchor.first, 0.01f)
        assertEquals(0.96f, insideSettings.backgroundFrameAnchor.second, 0.01f)
        assertEquals(-35f, insideSettings.rotationDegrees, 0.01f)
        assertEquals(1.0f, insideSettings.alphaScale, 0.001f)
        assertEquals(1.5f, insideSettings.scale.first, 0.01f)
        assertEquals(1.5f, insideSettings.scale.second, 0.01f)

        val outsideSettings = OverlayRendererMath.computeMedia3OverlaySettings(
            clip = textClip,
            videoSize = Size(1080, 1920),
            bitmapWidthPx = bmp.width,
            presentationTimeUs = 4_000_000L,
        )
        assertEquals(0.0f, outsideSettings.alphaScale, 0.001f)

        // Composition keeps SINGLE_VIDEO mode and attaches Presentation + OverlayEffect
        val built = TimelineCompositionBuilder.buildExportComposition(context, state, emptyList())
        assertEquals(CompositionVideoMode.SINGLE_VIDEO, built.videoMode)
        assertFalse(built.usesMultipleVideoSequences)
        assertEquals(2, built.overlayCount)
        val videoEffects = built.composition!!.effects.videoEffects
        assertTrue(videoEffects.any { it is Presentation })
        assertTrue(videoEffects.any { it is OverlayEffect })
    }

    @Test
    fun effectsAndTransitions_persistUpdateUndoRedoAndRespectTrackLock() = runTest {
        val projectId = repository.createProject(
            title = "Color & Transition",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetFps = FrameRatePreset.FPS_30,
        )
        val initial = repository.observeTimelineState(projectId).first()!!
        val videoTrackId = initial.tracks.first { it.type == TrackType.VIDEO }.id

        val clipA = repository.dispatchCommand(
            projectId,
            TimelineCommand.AppendClip(videoTrackId, "ShotA.mp4", "content://media/external/video/201", 4_000L),
        ).selectedClipId!!
        val clipB = repository.dispatchCommand(
            projectId,
            TimelineCommand.AppendClip(videoTrackId, "ShotB.mp4", "content://media/external/video/202", 4_000L),
        ).selectedClipId!!

        // Update clip effects
        assertTrue(
            repository.dispatchCommand(
                projectId,
                TimelineCommand.UpdateClipEffects(
                    clipId = clipA,
                    brightness = 0.25f,
                    contrast = -0.15f,
                    saturation = 30f,
                    shaderPreset = ShaderPreset.CYBER_TEAL,
                    shaderIntensity = 0.85f,
                ),
            ).mutated,
        )

        // Update transition between ShotA and ShotB
        assertTrue(
            repository.dispatchCommand(
                projectId,
                TimelineCommand.UpdateTransition(
                    trackId = videoTrackId,
                    fromClipId = clipA,
                    toClipId = clipB,
                    type = TransitionType.DIP_TO_BLACK,
                    durationMs = 750L,
                ),
            ).mutated,
        )

        val updated = repository.observeTimelineState(projectId).first()!!
        val updatedClipA = updated.tracks.first { it.id == videoTrackId }.clips.first { it.id == clipA }
        assertEquals(0.25f, updatedClipA.brightness, 0.001f)
        assertEquals(-0.15f, updatedClipA.contrast, 0.001f)
        assertEquals(30f, updatedClipA.saturation, 0.01f)
        assertEquals(ShaderPreset.CYBER_TEAL, updatedClipA.shaderPreset)
        assertEquals(0.85f, updatedClipA.shaderIntensity, 0.001f)
        assertTrue(updatedClipA.hasColorOrShaderEffects)

        val transition = updated.tracks.first { it.id == videoTrackId }.transitions.first()
        assertEquals(TransitionType.DIP_TO_BLACK, transition.type)
        assertEquals(750L, transition.durationMs)

        // Lock track -> effect & transition updates blocked
        repository.dispatchCommand(projectId, TimelineCommand.ToggleTrackLock(videoTrackId))
        assertFalse(
            repository.dispatchCommand(
                projectId,
                TimelineCommand.UpdateClipEffects(clipA, 0f, 0f, 0f, ShaderPreset.NONE, 0.5f),
            ).mutated,
        )
        assertFalse(
            repository.dispatchCommand(
                projectId,
                TimelineCommand.UpdateTransition(videoTrackId, clipA, clipB, TransitionType.CUT, 0L),
            ).mutated,
        )

        // Undo lock + Undo transition -> returns to default CROSS_DISSOLVE (400ms)
        assertTrue(repository.undo(projectId))
        assertTrue(repository.undo(projectId))
        val afterUndo = repository.observeTimelineState(projectId).first()!!
        val restoredTransition = afterUndo.tracks.first { it.type == TrackType.VIDEO }.transitions.first()
        assertEquals(TransitionType.CROSS_DISSOLVE, restoredTransition.type)
        assertEquals(400L, restoredTransition.durationMs)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun customGlShaderHookAndTransitions_buildIntoExportCompositionAndComputeEnvelopes() = runTest {
        val hookId = "test_glow_hook"
        ShaderHookRegistry.registerHook(
            object : CustomGlShaderHook {
                override val id: String = hookId
                override val fragmentShaderGlsl: String = """
                    precision mediump float;
                    uniform sampler2D uTexSampler;
                    varying vec2 vTexSamplingCoord;
                    void main() {
                        gl_FragColor = texture2D(uTexSampler, vTexSamplingCoord);
                    }
                """

                override fun onBindUniforms(
                    glProgram: GlProgram,
                    presentationTimeUs: Long,
                    intensity: Float,
                    inputWidth: Int,
                    inputHeight: Int,
                ) = Unit
            },
        )

        try {
            val projectId = repository.createProject(
                title = "FX Export",
                aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
                targetFps = FrameRatePreset.FPS_30,
            )
            val initial = repository.observeTimelineState(projectId).first()!!
            val videoTrackId = initial.tracks.first { it.type == TrackType.VIDEO }.id

            val clipA = repository.dispatchCommand(
                projectId,
                TimelineCommand.AppendClip(videoTrackId, "SceneA.mp4", "content://media/external/video/301", 3_000L),
            ).selectedClipId!!
            val clipB = repository.dispatchCommand(
                projectId,
                TimelineCommand.AppendClip(videoTrackId, "SceneB.mp4", "content://media/external/video/302", 3_000L),
            ).selectedClipId!!

            repository.dispatchCommand(
                projectId,
                TimelineCommand.UpdateClipEffects(
                    clipId = clipA,
                    brightness = 0.2f,
                    contrast = 0.1f,
                    saturation = 20f,
                    shaderPreset = ShaderPreset.WARM_FILM,
                    shaderIntensity = 0.9f,
                ),
            )
            repository.dispatchCommand(
                projectId,
                TimelineCommand.UpdateTransition(
                    trackId = videoTrackId,
                    fromClipId = clipA,
                    toClipId = clipB,
                    type = TransitionType.CROSS_DISSOLVE,
                    durationMs = 800L,
                ),
            )

            val state = repository.observeTimelineState(projectId).first()!!
            val built = TimelineCompositionBuilder.buildExportComposition(
                context = context,
                timeline = state,
                mediaAssets = emptyList(),
                exportResolution = ExportResolutionPreset.RES_720P,
                exportFps = FrameRatePreset.FPS_24,
                customShaderHookId = hookId,
            )

            assertNotNull(built.composition)
            val composition = built.composition!!
            assertEquals(1, built.activeTransitionCount)
            assertTrue(built.effectCount >= 5) // Brightness + Contrast + HslAdjustment + 2x FrameFlowClipShaderEffect
            assertEquals(
                Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL,
                composition.hdrMode,
            )

            val items = composition.sequences.first().editedMediaItems
            val firstEffects = items[0].effects.videoEffects
            assertTrue(firstEffects.any { it is Brightness })
            assertTrue(firstEffects.any { it is Contrast })
            assertTrue(firstEffects.any { it is HslAdjustment })
            val customGl = firstEffects.filterIsInstance<FrameFlowClipShaderEffect>().first()
            assertEquals(ShaderPreset.WARM_FILM, customGl.params.shaderPreset)
            assertEquals(TransitionType.CROSS_DISSOLVE, customGl.params.transitionOutType)
            assertEquals(800L, customGl.params.transitionOutDurationMs)

            // Transition envelope math check: 800ms outgoing crossfade on 3000ms clip -> halfOut = 400ms (2600..3000ms)
            val midClip = computeTransitionEnvelope(
                clipDurationMs = 3_000L,
                transitionInType = TransitionType.CUT,
                transitionInDurationMs = 0L,
                transitionOutType = TransitionType.CROSS_DISSOLVE,
                transitionOutDurationMs = 800L,
                presentationTimeUs = 1_500_000L,
            )
            assertEquals(1.0f, midClip.envelopeFactor, 0.001f)

            val exitMid = computeTransitionEnvelope(
                clipDurationMs = 3_000L,
                transitionInType = TransitionType.CUT,
                transitionInDurationMs = 0L,
                transitionOutType = TransitionType.CROSS_DISSOLVE,
                transitionOutDurationMs = 800L,
                presentationTimeUs = 2_800_000L,
            )
            assertEquals(0.5f, exitMid.envelopeFactor, 0.02f)
        } finally {
            ShaderHookRegistry.unregisterHook(hookId)
        }
    }

    @Test
    fun exportCapabilitiesAndPresets_gateByHardwareAndComputeDimensionsBitrates() {
        val lowEnd = DeviceExportCapabilities.fromEncoderProfiles(
            listOf(
                VideoEncoderProfile(
                    codecName = "OMX.low.avc",
                    mimeType = "video/avc",
                    isHardwareAccelerated = true,
                    maxWidth = 1920,
                    maxHeight = 1080,
                    supports1080p = true,
                    supports4k = false,
                    supports60FpsAt1080p = false,
                    supports60FpsAt4k = false,
                ),
            ),
        )
        assertTrue(lowEnd.isResolutionSupported(ExportResolutionPreset.RES_720P))
        assertTrue(lowEnd.isResolutionSupported(ExportResolutionPreset.RES_1080P))
        assertFalse(lowEnd.isResolutionSupported(ExportResolutionPreset.RES_4K))
        assertFalse(lowEnd.isFpsSupported(FrameRatePreset.FPS_60, ExportResolutionPreset.RES_1080P))
        assertTrue(lowEnd.isFpsSupported(FrameRatePreset.FPS_30, ExportResolutionPreset.RES_1080P))

        val highEnd = DeviceExportCapabilities.fromEncoderProfiles(
            listOf(
                VideoEncoderProfile(
                    codecName = "c2.qti.hevc.encoder",
                    mimeType = "video/hevc",
                    isHardwareAccelerated = true,
                    maxWidth = 3840,
                    maxHeight = 2160,
                    supports1080p = true,
                    supports4k = true,
                    supports60FpsAt1080p = true,
                    supports60FpsAt4k = true,
                ),
            ),
        )
        assertTrue(highEnd.isResolutionSupported(ExportResolutionPreset.RES_4K))
        assertTrue(highEnd.isFpsSupported(FrameRatePreset.FPS_60, ExportResolutionPreset.RES_4K))

        // Aspect ratio + even-dimension checks
        assertEquals(720 to 1280, ExportResolutionPreset.RES_720P.dimensionsFor(AspectRatioPreset.PORTRAIT_9_16))
        assertEquals(1920 to 1080, ExportResolutionPreset.RES_1080P.dimensionsFor(AspectRatioPreset.LANDSCAPE_16_9))
        assertEquals(2160 to 2700, ExportResolutionPreset.RES_4K.dimensionsFor(AspectRatioPreset.PORTRAIT_4_5))

        // Bitrate scaling sanity
        val compact720 = computeBitrateBps(ExportResolutionPreset.RES_720P, FrameRatePreset.FPS_24, ExportQualityPreset.COMPACT)
        val balanced1080 = computeBitrateBps(ExportResolutionPreset.RES_1080P, FrameRatePreset.FPS_30, ExportQualityPreset.STANDARD)
        val master4k60 = computeBitrateBps(ExportResolutionPreset.RES_4K, FrameRatePreset.FPS_60, ExportQualityPreset.HIGH)
        assertTrue(compact720 < balanced1080)
        assertTrue(balanced1080 < master4k60)
    }
}
