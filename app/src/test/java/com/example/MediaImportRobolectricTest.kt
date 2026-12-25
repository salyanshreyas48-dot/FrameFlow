package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FrameFlowDatabase
import com.example.data.repository.OfflineTimelineRepository
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.ImportValidationStatus
import com.example.domain.model.MediaKind
import com.example.domain.model.MediaProbeOutcome
import com.example.domain.model.MediaProbeResult
import com.example.domain.model.TrackType
import com.example.media.MediaImportValidator
import com.example.media.MediaProbe
import com.example.media.RawMediaSnapshot
import com.example.media.ValidationDecision
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaImportRobolectricTest {

    private lateinit var database: FrameFlowDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FrameFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun validator_rejectsZeroByteOrUnreadableAndFlagsSessionUriWarning() {
        val emptyRejected = MediaImportValidator.validate(
            RawMediaSnapshot(
                displayName = "empty.mp4",
                mediaKind = MediaKind.VIDEO,
                mimeType = "video/mp4",
                durationMs = 2_000L,
                width = 1920,
                height = 1080,
                rotationDegrees = 0,
                frameRate = 30f,
                hasAudio = true,
                fileSizeBytes = 0L,
                hasPersistedPermission = true,
                isReadable = true,
            ),
        )
        assertTrue(emptyRejected is ValidationDecision.Rejected)

        val sessionWarning = MediaImportValidator.validate(
            RawMediaSnapshot(
                displayName = "picker_clip.mp4",
                mediaKind = MediaKind.VIDEO,
                mimeType = "video/mp4",
                durationMs = 5_000L,
                width = 1920,
                height = 1080,
                rotationDegrees = 90,
                frameRate = 30f,
                hasAudio = true,
                fileSizeBytes = 4_000_000L,
                hasPersistedPermission = false,
                isReadable = true,
            ),
        )
        assertTrue(sessionWarning is ValidationDecision.Accepted)
        val accepted = sessionWarning as ValidationDecision.Accepted
        assertEquals(ImportValidationStatus.WARNING, accepted.status)
    }

    @Test
    fun repository_importsVideoAndAudioToMediaBinAndAddsToMatchingTracks() = runTest {
        val fakeProbe = object : MediaProbe {
            override suspend fun probe(uri: Uri): MediaProbeOutcome {
                return when (uri.toString()) {
                    "content://saf/video1" -> MediaProbeOutcome.Success(
                        MediaProbeResult(
                            uri = uri.toString(),
                            displayName = "B_Roll.mp4",
                            mediaKind = MediaKind.VIDEO,
                            mimeType = "video/mp4",
                            durationMs = 6_200L,
                            width = 1920,
                            height = 1080,
                            rotationDegrees = 0,
                            frameRate = 30f,
                            hasAudio = true,
                            fileSizeBytes = 12_000_000L,
                            thumbnailPath = null,
                            hasPersistedPermission = true,
                            validationStatus = ImportValidationStatus.VALID,
                            validationNote = null,
                        ),
                    )

                    "content://saf/audio1" -> MediaProbeOutcome.Success(
                        MediaProbeResult(
                            uri = uri.toString(),
                            displayName = "Score.wav",
                            mediaKind = MediaKind.AUDIO,
                            mimeType = "audio/wav",
                            durationMs = 15_000L,
                            width = 0,
                            height = 0,
                            rotationDegrees = 0,
                            frameRate = null,
                            hasAudio = true,
                            fileSizeBytes = 2_400_000L,
                            thumbnailPath = null,
                            hasPersistedPermission = true,
                            validationStatus = ImportValidationStatus.VALID,
                            validationNote = null,
                        ),
                    )

                    else -> MediaProbeOutcome.Rejected(
                        displayName = "corrupt.bin",
                        reason = "Unsupported media format.",
                    )
                }
            }
        }

        val repository = OfflineTimelineRepository(database = database, mediaProbe = fakeProbe)
        val projectId = repository.createProject(
            title = "Import Test",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            targetFps = FrameRatePreset.FPS_30,
        )

        val result = repository.importMediaUris(
            projectId = projectId,
            uris = listOf(
                Uri.parse("content://saf/video1"),
                Uri.parse("content://saf/audio1"),
                Uri.parse("content://saf/corrupt"),
            ),
        )

        assertEquals(2, result.importedCount)
        assertEquals(1, result.rejectedItems.size)

        val assets = repository.observeMediaBin(projectId).first()
        assertEquals(2, assets.size)

        val videoAsset = assets.first { it.mediaKind == MediaKind.VIDEO }
        val audioAsset = assets.first { it.mediaKind == MediaKind.AUDIO }
        repository.addAssetToTimeline(projectId, videoAsset.id)
        repository.addAssetToTimeline(projectId, audioAsset.id)

        val timeline = repository.observeTimelineState(projectId).first()!!
        val vTrack = timeline.tracks.first { it.type == TrackType.VIDEO }
        val aTrack = timeline.tracks.first { it.type == TrackType.AUDIO }
        assertEquals("B_Roll.mp4", vTrack.clips.single().displayName)
        assertEquals("Score.wav", aTrack.clips.single().displayName)

        repository.removeMediaAsset(videoAsset.id)
        assertEquals(1, repository.observeMediaBin(projectId).first().size)
    }
}
