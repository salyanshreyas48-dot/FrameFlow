package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.entity.ClipEntity
import com.example.data.local.entity.MediaAssetEntity
import com.example.data.local.entity.ProjectEntity
import com.example.data.local.entity.ProjectSnapshotEntity
import com.example.data.local.entity.ProjectWithTimeline
import com.example.data.local.entity.TrackEntity
import com.example.data.local.entity.TransitionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Transaction
    @Query("SELECT * FROM projects ORDER BY updated_at_ms DESC")
    fun observeAllProjectsWithTimeline(): Flow<List<ProjectWithTimeline>>

    @Transaction
    @Query("SELECT * FROM projects WHERE id = :projectId")
    fun observeProjectWithTimeline(projectId: Long): Flow<ProjectWithTimeline?>

    @Transaction
    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getProjectWithTimeline(projectId: Long): ProjectWithTimeline?

    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getProjectById(projectId: Long): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity): Long

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Query("UPDATE projects SET title = :title, updated_at_ms = :updatedAtMs WHERE id = :projectId")
    suspend fun renameProject(projectId: Long, title: String, updatedAtMs: Long)

    @Query("UPDATE projects SET playhead_ms = :playheadMs, updated_at_ms = :updatedAtMs WHERE id = :projectId")
    suspend fun updatePlayhead(projectId: Long, playheadMs: Long, updatedAtMs: Long)

    @Query("UPDATE projects SET updated_at_ms = :updatedAtMs WHERE id = :projectId")
    suspend fun touchUpdatedAt(projectId: Long, updatedAtMs: Long)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: Long)
}

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks WHERE project_id = :projectId ORDER BY order_index ASC")
    fun observeTracksForProject(projectId: Long): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE project_id = :projectId ORDER BY order_index ASC")
    suspend fun getTracksForProject(projectId: Long): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<TrackEntity>): List<Long>

    @Update
    suspend fun updateTrack(track: TrackEntity)

    @Query("DELETE FROM tracks WHERE project_id = :projectId")
    suspend fun deleteTracksForProject(projectId: Long)

    @Query("DELETE FROM tracks WHERE id = :trackId")
    suspend fun deleteTrackById(trackId: Long)
}

@Dao
interface ClipDao {
    @Query("SELECT * FROM clips WHERE project_id = :projectId ORDER BY start_time_ms ASC, order_index ASC")
    fun observeClipsForProject(projectId: Long): Flow<List<ClipEntity>>

    @Query("SELECT * FROM clips WHERE track_id = :trackId ORDER BY start_time_ms ASC, order_index ASC")
    suspend fun getClipsForTrack(trackId: Long): List<ClipEntity>

    @Query("SELECT * FROM clips WHERE project_id = :projectId ORDER BY start_time_ms ASC, order_index ASC")
    suspend fun getClipsForProject(projectId: Long): List<ClipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClip(clip: ClipEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClips(clips: List<ClipEntity>): List<Long>

    @Update
    suspend fun updateClip(clip: ClipEntity)

    @Query("DELETE FROM clips WHERE project_id = :projectId")
    suspend fun deleteClipsForProject(projectId: Long)

    @Query("DELETE FROM clips WHERE id = :clipId")
    suspend fun deleteClipById(clipId: Long)
}

@Dao
interface TransitionDao {
    @Query("SELECT * FROM transitions WHERE project_id = :projectId")
    fun observeTransitionsForProject(projectId: Long): Flow<List<TransitionEntity>>

    @Query("SELECT * FROM transitions WHERE project_id = :projectId")
    suspend fun getTransitionsForProject(projectId: Long): List<TransitionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransition(transition: TransitionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransitions(transitions: List<TransitionEntity>): List<Long>

    @Update
    suspend fun updateTransition(transition: TransitionEntity)

    @Query("DELETE FROM transitions WHERE project_id = :projectId")
    suspend fun deleteTransitionsForProject(projectId: Long)

    @Query("DELETE FROM transitions WHERE id = :transitionId")
    suspend fun deleteTransitionById(transitionId: Long)
}

@Dao
interface ProjectSnapshotDao {
    @Query("SELECT * FROM project_snapshots WHERE project_id = :projectId ORDER BY revision_index ASC")
    fun observeSnapshotsForProject(projectId: Long): Flow<List<ProjectSnapshotEntity>>

    @Query("SELECT * FROM project_snapshots WHERE project_id = :projectId ORDER BY revision_index ASC")
    suspend fun getSnapshotsForProject(projectId: Long): List<ProjectSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: ProjectSnapshotEntity): Long

    @Query("UPDATE project_snapshots SET is_active = 0 WHERE project_id = :projectId")
    suspend fun clearActiveForProject(projectId: Long)

    @Query("UPDATE project_snapshots SET is_active = 1 WHERE id = :snapshotId")
    suspend fun markSnapshotActive(snapshotId: Long)

    @Query("DELETE FROM project_snapshots WHERE project_id = :projectId AND revision_index > :maxRevisionIndex")
    suspend fun deleteSnapshotsAfterRevision(projectId: Long, maxRevisionIndex: Int)

    @Query("DELETE FROM project_snapshots WHERE project_id = :projectId")
    suspend fun deleteSnapshotsForProject(projectId: Long)
}

@Dao
interface MediaAssetDao {
    @Query("SELECT * FROM media_assets WHERE project_id = :projectId ORDER BY imported_at_ms DESC")
    fun observeAssetsForProject(projectId: Long): Flow<List<MediaAssetEntity>>

    @Query("SELECT * FROM media_assets WHERE project_id = :projectId ORDER BY imported_at_ms DESC")
    suspend fun getAssetsForProject(projectId: Long): List<MediaAssetEntity>

    @Query("SELECT * FROM media_assets WHERE id = :assetId")
    suspend fun getAssetById(assetId: Long): MediaAssetEntity?

    @Query("SELECT * FROM media_assets WHERE project_id = :projectId AND uri = :uri LIMIT 1")
    suspend fun getAssetByUriInProject(projectId: Long, uri: String): MediaAssetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAsset(asset: MediaAssetEntity): Long

    @Query("DELETE FROM media_assets WHERE id = :assetId")
    suspend fun deleteAssetById(assetId: Long)
}

