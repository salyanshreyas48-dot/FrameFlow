package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FrameFlowDatabase
import com.example.data.repository.OfflineTimelineRepository
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimelineRepositoryRobolectricTest {

    private lateinit var database: FrameFlowDatabase
    private lateinit var repository: OfflineTimelineRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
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
    fun createProject_initializesTracksAndSnapshot_andSupportsUndoRedo() = runTest {
        val projectId = repository.createProject(
            title = "Night Reel",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            targetFps = FrameRatePreset.FPS_60,
        )

        val initialState = repository.observeTimelineState(projectId).first()
        assertNotNull(initialState)
        initialState!!
        assertEquals("Night Reel", initialState.project.title)
        assertEquals(AspectRatioPreset.LANDSCAPE_16_9, initialState.project.aspectRatio)
        assertEquals(FrameRatePreset.FPS_60, initialState.project.targetFps)
        assertEquals(2, initialState.tracks.size)
        assertFalse(initialState.canUndo)
        assertFalse(initialState.canRedo)

        val videoTrackId = initialState.tracks.first { it.type == TrackType.VIDEO }.id
        repository.addClipToTrack(projectId, videoTrackId, "Intro.mp4", "content://clip/1", 3_000L)
        repository.addClipToTrack(projectId, videoTrackId, "Main.mp4", "content://clip/2", 4_500L)

        val afterClips = repository.observeTimelineState(projectId).first()!!
        val updatedVideoTrack = afterClips.tracks.first { it.type == TrackType.VIDEO }
        assertEquals(2, updatedVideoTrack.clips.size)
        assertEquals(7_500L, afterClips.totalDurationMs)
        assertEquals(1, updatedVideoTrack.transitions.size)
        assertEquals(TransitionType.CROSS_DISSOLVE, updatedVideoTrack.transitions.first().type)
        assertTrue(afterClips.canUndo)
        assertFalse(afterClips.canRedo)

        assertTrue(repository.undo(projectId))
        val afterUndo = repository.observeTimelineState(projectId).first()!!
        assertEquals(1, afterUndo.tracks.first { it.type == TrackType.VIDEO }.clips.size)
        assertEquals(3_000L, afterUndo.totalDurationMs)
        assertTrue(afterUndo.canRedo)

        assertTrue(repository.redo(projectId))
        val afterRedo = repository.observeTimelineState(projectId).first()!!
        assertEquals(2, afterRedo.tracks.first { it.type == TrackType.VIDEO }.clips.size)
        assertEquals(7_500L, afterRedo.totalDurationMs)
    }

    @Test
    fun renameDuplicateAndDeleteProject_persistsAcrossQueries() = runTest {
        val originalId = repository.createProject(
            title = "Studio Cut",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            targetFps = FrameRatePreset.FPS_30,
        )
        val initial = repository.observeTimelineState(originalId).first()!!
        val v1Id = initial.tracks.first { it.type == TrackType.VIDEO }.id
        repository.addClipToTrack(originalId, v1Id, "Clip_A", "content://clip/a", 2_000L)

        repository.renameProject(originalId, "Studio Cut Final")
        val duplicateId = repository.duplicateProject(originalId, "Copy")
        assertNotNull(duplicateId)

        val allProjects = repository.observeProjects().first()
        assertEquals(2, allProjects.size)
        val duplicatedState = repository.observeTimelineState(duplicateId!!).first()!!
        assertEquals("Studio Cut Final (Copy)", duplicatedState.project.title)
        assertEquals(2_000L, duplicatedState.totalDurationMs)

        repository.deleteProject(originalId)
        assertNull(repository.observeTimelineState(originalId).first())
        assertEquals(1, repository.observeProjects().first().size)
    }
}
