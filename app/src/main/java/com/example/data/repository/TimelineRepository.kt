package com.example.data.repository

import android.net.Uri
import androidx.room.withTransaction
import com.example.data.local.FrameFlowDatabase
import com.example.data.local.entity.ClipEntity
import com.example.data.local.entity.MediaAssetEntity
import com.example.data.local.entity.ProjectEntity
import com.example.data.local.entity.ProjectSnapshotEntity
import com.example.data.local.entity.ProjectWithTimeline
import com.example.data.local.entity.TrackEntity
import com.example.data.local.entity.TransitionEntity
import com.example.data.local.snapshot.TimelineSnapshotCodec
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.ClipKind
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.ImportBatchResult
import com.example.domain.model.ImportValidationStatus
import com.example.domain.model.MediaAsset
import com.example.domain.model.MediaKind
import com.example.domain.model.MediaProbeOutcome
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.RejectedMediaItem
import com.example.domain.model.ClipMask
import com.example.domain.model.EffectSpecCodec
import com.example.domain.model.KeyframeCodec
import com.example.domain.model.MaskShape
import com.example.domain.model.ShaderPreset
import com.example.domain.model.SpeedCurvePreset
import com.example.domain.model.TextStyleCodec
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineProject
import com.example.domain.model.TimelineState
import com.example.domain.model.TimelineTrack
import com.example.domain.model.TimelineTransition
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType
import com.example.domain.timeline.TimelineCommand
import com.example.domain.timeline.TimelineReducer
import com.example.media.MediaProbe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

data class CommandOutcome(
    val mutated: Boolean,
    val selectedClipId: Long? = null,
)

interface TimelineRepository {
    fun observeProjects(): Flow<List<TimelineProject>>
    fun observeTimelineState(projectId: Long): Flow<TimelineState?>
    fun observeMediaBin(projectId: Long): Flow<List<MediaAsset>>

    suspend fun createProject(
        title: String,
        aspectRatio: AspectRatioPreset,
        targetFps: FrameRatePreset,
    ): Long

    suspend fun renameProject(projectId: Long, newTitle: String)
    suspend fun updateProjectFormat(
        projectId: Long,
        aspectRatio: AspectRatioPreset,
        targetFps: FrameRatePreset,
    )
    suspend fun duplicateProject(projectId: Long, copySuffix: String = "Copy"): Long?
    suspend fun deleteProject(projectId: Long)

    suspend fun dispatchCommand(projectId: Long, command: TimelineCommand): CommandOutcome

    suspend fun addTrack(projectId: Long, type: TrackType)
    suspend fun addClipToTrack(
        projectId: Long,
        trackId: Long,
        displayName: String,
        sourceUri: String,
        durationMs: Long,
    )

    suspend fun importMediaUris(projectId: Long, uris: List<Uri>): ImportBatchResult
    suspend fun addAssetToTimeline(projectId: Long, assetId: Long): CommandOutcome
    suspend fun addImageAssetAsPipOverlay(projectId: Long, assetId: Long, playheadMs: Long): CommandOutcome
    suspend fun removeMediaAsset(assetId: Long)

    suspend fun toggleTrackMute(projectId: Long, trackId: Long)
    suspend fun toggleTrackSolo(projectId: Long, trackId: Long)
    suspend fun toggleTrackLock(projectId: Long, trackId: Long)
    suspend fun insertVoiceoverRecording(
        projectId: Long,
        audioFile: File,
        durationMs: Long,
        playheadMs: Long,
    ): CommandOutcome

    suspend fun updatePlayhead(projectId: Long, playheadMs: Long)
    suspend fun undo(projectId: Long): Boolean
    suspend fun redo(projectId: Long): Boolean
}

class OfflineTimelineRepository(
    private val database: FrameFlowDatabase,
    private val snapshotCodec: TimelineSnapshotCodec = TimelineSnapshotCodec(),
    private val mediaProbe: MediaProbe? = null,
) : TimelineRepository {

    private val projectDao = database.projectDao()
    private val trackDao = database.trackDao()
    private val clipDao = database.clipDao()
    private val transitionDao = database.transitionDao()
    private val snapshotDao = database.projectSnapshotDao()
    private val mediaAssetDao = database.mediaAssetDao()

    override fun observeProjects(): Flow<List<TimelineProject>> =
        projectDao.observeAllProjectsWithTimeline().map { rows ->
            rows.map { it.toDomainProject() }
        }

    override fun observeTimelineState(projectId: Long): Flow<TimelineState?> =
        projectDao.observeProjectWithTimeline(projectId).map { row ->
            row?.toDomainTimelineState()
        }

    override fun observeMediaBin(projectId: Long): Flow<List<MediaAsset>> =
        mediaAssetDao.observeAssetsForProject(projectId).map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun createProject(
        title: String,
        aspectRatio: AspectRatioPreset,
        targetFps: FrameRatePreset,
    ): Long {
        val cleanTitle = title.trim().ifEmpty { "Untitled Sequence" }
        val now = System.currentTimeMillis()

        return database.withTransaction {
            val projectId = projectDao.insertProject(
                ProjectEntity(
                    title = cleanTitle,
                    aspectRatioName = aspectRatio.name,
                    targetFps = targetFps.fps,
                    playheadMs = 0L,
                    createdAtMs = now,
                    updatedAtMs = now,
                    globalEffectsJson = "[]",
                ),
            )

            trackDao.insertTrack(
                TrackEntity(
                    projectId = projectId,
                    type = TrackType.VIDEO,
                    label = "V1",
                    orderIndex = 0,
                ),
            )
            trackDao.insertTrack(
                TrackEntity(
                    projectId = projectId,
                    type = TrackType.AUDIO,
                    label = "A1",
                    orderIndex = 1,
                ),
            )

            recordSnapshotLocked(
                projectId = projectId,
                label = "Project created",
                nowMs = now,
            )
            projectId
        }
    }

    override suspend fun renameProject(projectId: Long, newTitle: String) {
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isEmpty()) return
        projectDao.renameProject(
            projectId = projectId,
            title = cleanTitle,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    override suspend fun updateProjectFormat(
        projectId: Long,
        aspectRatio: AspectRatioPreset,
        targetFps: FrameRatePreset,
    ) {
        val existing = projectDao.getProjectById(projectId) ?: return
        projectDao.updateProject(
            existing.copy(
                aspectRatioName = aspectRatio.name,
                targetFps = targetFps.fps,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun duplicateProject(projectId: Long, copySuffix: String): Long? {
        val now = System.currentTimeMillis()
        return database.withTransaction {
            val source = projectDao.getProjectWithTimeline(projectId) ?: return@withTransaction null
            val duplicateTitle = "${source.project.title} ($copySuffix)"

            val newProjectId = projectDao.insertProject(
                ProjectEntity(
                    title = duplicateTitle,
                    aspectRatioName = source.project.aspectRatioName,
                    targetFps = source.project.targetFps,
                    playheadMs = source.project.playheadMs,
                    createdAtMs = now,
                    updatedAtMs = now,
                ),
            )

            val trackIdMap = mutableMapOf<Long, Long>()
            val clipIdMap = mutableMapOf<Long, Long>()

            source.tracks.sortedBy { it.track.orderIndex }.forEach { trackDetails ->
                val track = trackDetails.track
                val newTrackId = trackDao.insertTrack(
                    TrackEntity(
                        projectId = newProjectId,
                        type = track.type,
                        label = track.label,
                        orderIndex = track.orderIndex,
                        isMuted = track.isMuted,
                        isLocked = track.isLocked,
                        isHidden = track.isHidden,
                        isSolo = track.isSolo,
                    ),
                )
                trackIdMap[track.id] = newTrackId

                trackDetails.clips
                    .sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
                    .forEach { clip ->
                        val newClipId = clipDao.insertClip(
                            ClipEntity(
                                projectId = newProjectId,
                                trackId = newTrackId,
                                sourceUri = clip.sourceUri,
                                displayName = clip.displayName,
                                startTimeMs = clip.startTimeMs,
                                durationMs = clip.durationMs,
                                sourceDurationMs = clip.sourceDurationMs.takeIf { it > 0L }
                                    ?: maxOf(clip.trimEndMs, clip.durationMs),
                                trimStartMs = clip.trimStartMs,
                                trimEndMs = clip.trimEndMs,
                                speed = clip.speed,
                                volume = clip.volume,
                                fadeInMs = clip.fadeInMs,
                                fadeOutMs = clip.fadeOutMs,
                                orderIndex = clip.orderIndex,
                                clipKind = clip.clipKind,
                                overlayText = clip.overlayText,
                                overlayFontFamily = clip.overlayFontFamily,
                                overlayFontSizeSp = clip.overlayFontSizeSp,
                                overlayTextColorArgb = clip.overlayTextColorArgb,
                                overlayBgColorArgb = clip.overlayBgColorArgb,
                                overlayBgPillEnabled = clip.overlayBgPillEnabled,
                                overlayPosX = clip.overlayPosX,
                                overlayPosY = clip.overlayPosY,
                                overlayScale = clip.overlayScale,
                                overlayRotationDeg = clip.overlayRotationDeg,
                                brightness = clip.brightness,
                                contrast = clip.contrast,
                                saturation = clip.saturation,
                                shaderPreset = clip.shaderPreset,
                                shaderIntensity = clip.shaderIntensity,
                                isMuted = clip.isMuted,
                                keepPitch = clip.keepPitch,
                                speedCurvePreset = clip.speedCurvePreset,
                                speedCurvePoints = clip.speedCurvePoints,
                                exposure = clip.exposure,
                                highlights = clip.highlights,
                                shadows = clip.shadows,
                                temperature = clip.temperature,
                                tint = clip.tint,
                                sharpness = clip.sharpness,
                                vignette = clip.vignette,
                                opacity = clip.opacity,
                                blur = clip.blur,
                                keyframesJson = clip.keyframesJson,
                                maskShape = clip.maskShape,
                                maskCenterX = clip.maskCenterX,
                                maskCenterY = clip.maskCenterY,
                                maskWidth = clip.maskWidth,
                                maskHeight = clip.maskHeight,
                                maskRotationDeg = clip.maskRotationDeg,
                                maskFeather = clip.maskFeather,
                                maskCornerRadius = clip.maskCornerRadius,
                                maskInverted = clip.maskInverted,
                                textStyleJson = clip.textStyleJson,
                                effectsJson = clip.effectsJson,
                            ),
                        )
                        clipIdMap[clip.id] = newClipId
                    }
            }

            source.tracks.flatMap { it.transitions }.forEach { transition ->
                val newTrackId = trackIdMap[transition.trackId] ?: return@forEach
                val newFromId = clipIdMap[transition.fromClipId] ?: return@forEach
                val newToId = clipIdMap[transition.toClipId] ?: return@forEach
                transitionDao.insertTransition(
                    TransitionEntity(
                        projectId = newProjectId,
                        trackId = newTrackId,
                        fromClipId = newFromId,
                        toClipId = newToId,
                        type = transition.type,
                        durationMs = transition.durationMs,
                    ),
                )
            }

            mediaAssetDao.getAssetsForProject(projectId).forEach { asset ->
                mediaAssetDao.insertAsset(
                    asset.copy(
                        id = 0L,
                        projectId = newProjectId,
                        importedAtMs = now,
                    ),
                )
            }

            recordSnapshotLocked(
                projectId = newProjectId,
                label = "Duplicated from ${source.project.title}",
                nowMs = now,
            )
            newProjectId
        }
    }

    override suspend fun deleteProject(projectId: Long) {
        projectDao.deleteProjectById(projectId)
    }

    override suspend fun dispatchCommand(
        projectId: Long,
        command: TimelineCommand,
    ): CommandOutcome {
        val now = System.currentTimeMillis()
        return database.withTransaction {
            val current = projectDao.getProjectWithTimeline(projectId)?.toDomainTimelineState()
                ?: return@withTransaction CommandOutcome(mutated = false)

            val result = TimelineReducer.reduce(current, command)
            if (!result.mutated) {
                return@withTransaction CommandOutcome(mutated = false)
            }

            val resolvedSelectedClipId = persistTracksLocked(
                projectId = projectId,
                reducedTracks = result.tracks,
                preferredSelectedClipId = result.preferredSelectedClipId,
            )

            if (result.globalEffects != null) {
                val existingProject = projectDao.getProjectById(projectId)
                if (existingProject != null) {
                    projectDao.updateProject(
                        existingProject.copy(
                            globalEffectsJson = EffectSpecCodec.encodeList(result.globalEffects),
                            updatedAtMs = now,
                        ),
                    )
                }
            } else {
                projectDao.touchUpdatedAt(projectId, now)
            }
            recordSnapshotLocked(projectId, result.actionLabel, now)
            CommandOutcome(mutated = true, selectedClipId = resolvedSelectedClipId)
        }
    }

    override suspend fun addTrack(projectId: Long, type: TrackType) {
        dispatchCommand(projectId, TimelineCommand.AddTrack(type))
    }

    override suspend fun addClipToTrack(
        projectId: Long,
        trackId: Long,
        displayName: String,
        sourceUri: String,
        durationMs: Long,
    ) {
        dispatchCommand(
            projectId,
            TimelineCommand.AppendClip(
                trackId = trackId,
                displayName = displayName,
                sourceUri = sourceUri,
                sourceDurationMs = durationMs,
            ),
        )
    }

    override suspend fun importMediaUris(projectId: Long, uris: List<Uri>): ImportBatchResult {
        val probe = mediaProbe ?: return ImportBatchResult(
            importedCount = 0,
            warningCount = 0,
            rejectedItems = uris.map {
                RejectedMediaItem(it.lastPathSegment ?: "Media", "MediaProbe unavailable")
            },
        )

        var importedCount = 0
        var warningCount = 0
        val rejectedItems = mutableListOf<RejectedMediaItem>()

        for (uri in uris) {
            when (val outcome = probe.probe(uri)) {
                is MediaProbeOutcome.Rejected -> {
                    rejectedItems += RejectedMediaItem(
                        displayName = outcome.displayName,
                        reason = outcome.reason,
                    )
                }

                is MediaProbeOutcome.Success -> {
                    val meta = outcome.metadata
                    val now = System.currentTimeMillis()
                    val existing = mediaAssetDao.getAssetByUriInProject(projectId, meta.uri)
                    mediaAssetDao.insertAsset(
                        MediaAssetEntity(
                            id = existing?.id ?: 0L,
                            projectId = projectId,
                            uri = meta.uri,
                            displayName = meta.displayName,
                            mediaKind = meta.mediaKind,
                            mimeType = meta.mimeType,
                            durationMs = meta.durationMs,
                            width = meta.width,
                            height = meta.height,
                            rotationDegrees = meta.rotationDegrees,
                            frameRate = meta.frameRate,
                            hasAudio = meta.hasAudio,
                            fileSizeBytes = meta.fileSizeBytes,
                            thumbnailPath = meta.thumbnailPath ?: existing?.thumbnailPath,
                            hasPersistedPermission = meta.hasPersistedPermission,
                            validationStatus = meta.validationStatus,
                            validationNote = meta.validationNote,
                            importedAtMs = now,
                        ),
                    )
                    importedCount++
                    if (meta.validationStatus == ImportValidationStatus.WARNING) {
                        warningCount++
                    }
                }
            }
        }

        return ImportBatchResult(
            importedCount = importedCount,
            warningCount = warningCount,
            rejectedItems = rejectedItems,
        )
    }

    override suspend fun addAssetToTimeline(projectId: Long, assetId: Long): CommandOutcome {
        val now = System.currentTimeMillis()
        return database.withTransaction {
            val asset = mediaAssetDao.getAssetById(assetId)
                ?: return@withTransaction CommandOutcome(mutated = false)
            val desiredType = when (asset.mediaKind) {
                MediaKind.AUDIO -> TrackType.AUDIO
                MediaKind.VIDEO, MediaKind.IMAGE -> TrackType.VIDEO
            }

            val existingTracks = trackDao.getTracksForProject(projectId)
            val targetTrackId = existingTracks
                .firstOrNull { it.type == desiredType && !it.isLocked }?.id ?: run {
                val nextOrder = (existingTracks.maxOfOrNull { it.orderIndex } ?: -1) + 1
                val prefix = if (desiredType == TrackType.AUDIO) "A" else "V"
                val typeCount = existingTracks.count { it.type == desiredType } + 1
                trackDao.insertTrack(
                    TrackEntity(
                        projectId = projectId,
                        type = desiredType,
                        label = "$prefix$typeCount",
                        orderIndex = nextOrder,
                    ),
                )
            }

            val state = projectDao.getProjectWithTimeline(projectId)?.toDomainTimelineState()
                ?: return@withTransaction CommandOutcome(mutated = false)
            val result = TimelineReducer.reduce(
                state,
                TimelineCommand.AppendClip(
                    trackId = targetTrackId,
                    displayName = asset.displayName,
                    sourceUri = asset.uri,
                    sourceDurationMs = asset.durationMs.coerceAtLeast(1_000L),
                ),
            )
            if (!result.mutated) return@withTransaction CommandOutcome(mutated = false)

            val selectedId = persistTracksLocked(
                projectId = projectId,
                reducedTracks = result.tracks,
                preferredSelectedClipId = result.preferredSelectedClipId,
            )
            projectDao.touchUpdatedAt(projectId, now)
            recordSnapshotLocked(projectId, result.actionLabel, now)
            CommandOutcome(mutated = true, selectedClipId = selectedId)
        }
    }

    override suspend fun addImageAssetAsPipOverlay(
        projectId: Long,
        assetId: Long,
        playheadMs: Long,
    ): CommandOutcome {
        val now = System.currentTimeMillis()
        return database.withTransaction {
            val asset = mediaAssetDao.getAssetById(assetId)
                ?: return@withTransaction CommandOutcome(mutated = false)
            if (asset.mediaKind != MediaKind.IMAGE) {
                return@withTransaction CommandOutcome(mutated = false)
            }
            val current = projectDao.getProjectWithTimeline(projectId)?.toDomainTimelineState()
                ?: return@withTransaction CommandOutcome(mutated = false)
            val result = TimelineReducer.reduce(
                current,
                TimelineCommand.InsertPipImageOverlay(
                    displayName = asset.displayName,
                    sourceUri = asset.uri,
                    playheadMs = playheadMs,
                    durationMs = TimelineReducer.DEFAULT_OVERLAY_DURATION_MS,
                ),
            )
            if (!result.mutated) return@withTransaction CommandOutcome(mutated = false)

            val selectedId = persistTracksLocked(
                projectId = projectId,
                reducedTracks = result.tracks,
                preferredSelectedClipId = result.preferredSelectedClipId,
            )
            projectDao.touchUpdatedAt(projectId, now)
            recordSnapshotLocked(projectId, result.actionLabel, now)
            CommandOutcome(mutated = true, selectedClipId = selectedId)
        }
    }

    override suspend fun removeMediaAsset(assetId: Long) {
        val asset = mediaAssetDao.getAssetById(assetId) ?: return
        mediaAssetDao.deleteAssetById(assetId)
        asset.thumbnailPath?.let { path ->
            runCatching { File(path).delete() }
        }
    }

    override suspend fun toggleTrackMute(projectId: Long, trackId: Long) {
        dispatchCommand(projectId, TimelineCommand.ToggleTrackMute(trackId))
    }

    override suspend fun toggleTrackSolo(projectId: Long, trackId: Long) {
        dispatchCommand(projectId, TimelineCommand.ToggleTrackSolo(trackId))
    }

    override suspend fun toggleTrackLock(projectId: Long, trackId: Long) {
        dispatchCommand(projectId, TimelineCommand.ToggleTrackLock(trackId))
    }

    override suspend fun insertVoiceoverRecording(
        projectId: Long,
        audioFile: File,
        durationMs: Long,
        playheadMs: Long,
    ): CommandOutcome {
        val fileUri = Uri.fromFile(audioFile)
        val safeDuration = durationMs.coerceAtLeast(TimelineReducer.MIN_CLIP_DURATION_MS)
        val probeMeta = (mediaProbe?.probe(fileUri) as? MediaProbeOutcome.Success)?.metadata
        val resolvedDuration = (probeMeta?.durationMs ?: safeDuration).coerceAtLeast(safeDuration)
        val displayName = audioFile.name
        val now = System.currentTimeMillis()

        return database.withTransaction {
            mediaAssetDao.insertAsset(
                MediaAssetEntity(
                    projectId = projectId,
                    uri = fileUri.toString(),
                    displayName = displayName,
                    mediaKind = MediaKind.AUDIO,
                    mimeType = probeMeta?.mimeType ?: "audio/mp4",
                    durationMs = resolvedDuration,
                    width = 0,
                    height = 0,
                    rotationDegrees = 0,
                    frameRate = null,
                    hasAudio = true,
                    fileSizeBytes = audioFile.length(),
                    thumbnailPath = null,
                    hasPersistedPermission = true,
                    validationStatus = ImportValidationStatus.VALID,
                    validationNote = "Recorded voiceover",
                    importedAtMs = now,
                ),
            )

            val current = projectDao.getProjectWithTimeline(projectId)?.toDomainTimelineState()
                ?: return@withTransaction CommandOutcome(mutated = false)
            val result = TimelineReducer.reduce(
                current,
                TimelineCommand.InsertClipAtPlayhead(
                    targetTrackType = TrackType.AUDIO,
                    displayName = displayName,
                    sourceUri = fileUri.toString(),
                    sourceDurationMs = resolvedDuration,
                    playheadMs = playheadMs,
                ),
            )
            if (!result.mutated) return@withTransaction CommandOutcome(mutated = false)

            val selectedClipId = persistTracksLocked(
                projectId = projectId,
                reducedTracks = result.tracks,
                preferredSelectedClipId = result.preferredSelectedClipId,
            )
            projectDao.touchUpdatedAt(projectId, now)
            recordSnapshotLocked(projectId, result.actionLabel, now)
            CommandOutcome(mutated = true, selectedClipId = selectedClipId)
        }
    }

    override suspend fun updatePlayhead(projectId: Long, playheadMs: Long) {
        projectDao.updatePlayhead(
            projectId = projectId,
            playheadMs = playheadMs.coerceAtLeast(0L),
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    override suspend fun undo(projectId: Long): Boolean = stepSnapshot(projectId, delta = -1)

    override suspend fun redo(projectId: Long): Boolean = stepSnapshot(projectId, delta = +1)

    private suspend fun persistTracksLocked(
        projectId: Long,
        reducedTracks: List<TimelineTrack>,
        preferredSelectedClipId: Long?,
    ): Long? {
        transitionDao.deleteTransitionsForProject(projectId)
        clipDao.deleteClipsForProject(projectId)
        trackDao.deleteTracksForProject(projectId)

        val clipIdMap = mutableMapOf<Long, Long>()

        reducedTracks.sortedBy { it.orderIndex }.forEach { track ->
            val persistedTrackId = trackDao.insertTrack(
                TrackEntity(
                    id = if (track.id > 0L) track.id else 0L,
                    projectId = projectId,
                    type = track.type,
                    label = track.label,
                    orderIndex = track.orderIndex,
                    isMuted = track.isMuted,
                    isLocked = track.isLocked,
                    isHidden = track.isHidden,
                    isSolo = track.isSolo,
                ),
            )

            track.clips.sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex })).forEach { clip ->
                val persistedClipId = clipDao.insertClip(
                    ClipEntity(
                        id = if (clip.id > 0L) clip.id else 0L,
                        projectId = projectId,
                        trackId = persistedTrackId,
                        sourceUri = clip.sourceUri,
                        displayName = clip.displayName,
                        startTimeMs = clip.startTimeMs,
                        durationMs = clip.durationMs,
                        sourceDurationMs = clip.sourceDurationMs,
                        trimStartMs = clip.trimStartMs,
                        trimEndMs = clip.trimEndMs,
                        speed = clip.speed,
                        volume = clip.volume,
                        fadeInMs = clip.fadeInMs,
                        fadeOutMs = clip.fadeOutMs,
                        orderIndex = clip.orderIndex,
                        clipKind = clip.clipKind,
                        overlayText = clip.overlayText,
                        overlayFontFamily = clip.overlayFontFamily,
                        overlayFontSizeSp = clip.overlayFontSizeSp,
                        overlayTextColorArgb = clip.overlayTextColorArgb,
                        overlayBgColorArgb = clip.overlayBgColorArgb,
                        overlayBgPillEnabled = clip.overlayBgPillEnabled,
                        overlayPosX = clip.overlayPosX,
                        overlayPosY = clip.overlayPosY,
                        overlayScale = clip.overlayScale,
                        overlayRotationDeg = clip.overlayRotationDeg,
                        brightness = clip.brightness,
                        contrast = clip.contrast,
                        saturation = clip.saturation,
                        shaderPreset = clip.shaderPreset,
                        shaderIntensity = clip.shaderIntensity,
                        isMuted = clip.isMuted,
                        keepPitch = clip.keepPitch,
                        speedCurvePreset = clip.speedCurvePreset.name,
                        speedCurvePoints = clip.speedCurvePoints,
                        exposure = clip.exposure,
                        highlights = clip.highlights,
                        shadows = clip.shadows,
                        temperature = clip.temperature,
                        tint = clip.tint,
                        sharpness = clip.sharpness,
                        vignette = clip.vignette,
                        opacity = clip.opacity,
                        blur = clip.blur,
                        keyframesJson = clip.keyframes.toJsonString(),
                        maskShape = clip.mask.shape.name,
                        maskCenterX = clip.mask.centerX,
                        maskCenterY = clip.mask.centerY,
                        maskWidth = clip.mask.width,
                        maskHeight = clip.mask.height,
                        maskRotationDeg = clip.mask.rotationDeg,
                        maskFeather = clip.mask.feather,
                        maskCornerRadius = clip.mask.cornerRadius,
                        maskInverted = clip.mask.inverted,
                        textStyleJson = clip.textStyle.toJsonString(),
                        effectsJson = EffectSpecCodec.encodeList(clip.effects),
                    ),
                )
                clipIdMap[clip.id] = persistedClipId
            }

            track.transitions.forEach { transition ->
                val fromId = clipIdMap[transition.fromClipId] ?: return@forEach
                val toId = clipIdMap[transition.toClipId] ?: return@forEach
                transitionDao.insertTransition(
                    TransitionEntity(
                        id = if (transition.id > 0L) transition.id else 0L,
                        projectId = projectId,
                        trackId = persistedTrackId,
                        fromClipId = fromId,
                        toClipId = toId,
                        type = transition.type,
                        durationMs = transition.durationMs,
                    ),
                )
            }
        }

        return preferredSelectedClipId?.let { clipIdMap[it] ?: it.takeIf { id -> id > 0L } }
    }

    private suspend fun stepSnapshot(projectId: Long, delta: Int): Boolean {
        return database.withTransaction {
            val snapshots = snapshotDao.getSnapshotsForProject(projectId)
            if (snapshots.isEmpty()) return@withTransaction false
            val activePos = snapshots.indexOfFirst { it.isActive }.let { if (it >= 0) it else snapshots.lastIndex }
            val targetPos = activePos + delta
            if (targetPos !in snapshots.indices) return@withTransaction false

            val targetSnapshot = snapshots[targetPos]
            val payload = snapshotCodec.decode(targetSnapshot.timelineJson) ?: return@withTransaction false

            restorePayloadLocked(projectId, payload)
            snapshotDao.clearActiveForProject(projectId)
            snapshotDao.markSnapshotActive(targetSnapshot.id)
            true
        }
    }

    private suspend fun restorePayloadLocked(
        projectId: Long,
        payload: com.example.data.local.snapshot.TimelineSnapshotPayload,
    ) {
        val now = System.currentTimeMillis()
        transitionDao.deleteTransitionsForProject(projectId)
        clipDao.deleteClipsForProject(projectId)
        trackDao.deleteTracksForProject(projectId)

        val trackIdMap = mutableMapOf<Long, Long>()
        val clipIdMap = mutableMapOf<Long, Long>()

        payload.tracks.sortedBy { it.orderIndex }.forEach { trackDto ->
            val newTrackId = trackDao.insertTrack(
                TrackEntity(
                    projectId = projectId,
                    type = TrackType.entries.firstOrNull { it.name == trackDto.type } ?: TrackType.VIDEO,
                    label = trackDto.label,
                    orderIndex = trackDto.orderIndex,
                    isMuted = trackDto.isMuted,
                    isLocked = trackDto.isLocked,
                    isHidden = trackDto.isHidden,
                    isSolo = trackDto.isSolo,
                ),
            )
            trackIdMap[trackDto.id] = newTrackId
        }

        payload.clips.sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex })).forEach { clipDto ->
            val newTrackId = trackIdMap[clipDto.trackId] ?: return@forEach
            val fallbackSource = maxOf(clipDto.trimEndMs, clipDto.durationMs)
            val newClipId = clipDao.insertClip(
                ClipEntity(
                    projectId = projectId,
                    trackId = newTrackId,
                    sourceUri = clipDto.sourceUri,
                    displayName = clipDto.displayName,
                    startTimeMs = clipDto.startTimeMs,
                    durationMs = clipDto.durationMs,
                    sourceDurationMs = clipDto.sourceDurationMs.takeIf { it > 0L } ?: fallbackSource,
                    trimStartMs = clipDto.trimStartMs,
                    trimEndMs = clipDto.trimEndMs,
                    speed = clipDto.speed,
                    volume = clipDto.volume,
                    fadeInMs = clipDto.fadeInMs,
                    fadeOutMs = clipDto.fadeOutMs,
                    orderIndex = clipDto.orderIndex,
                    clipKind = ClipKind.entries.firstOrNull { it.name == clipDto.clipKind } ?: ClipKind.MEDIA,
                    overlayText = clipDto.overlayText,
                    overlayFontFamily = OverlayFontFamily.fromNameOrDefault(clipDto.overlayFontFamily),
                    overlayFontSizeSp = clipDto.overlayFontSizeSp,
                    overlayTextColorArgb = clipDto.overlayTextColorArgb,
                    overlayBgColorArgb = clipDto.overlayBgColorArgb,
                    overlayBgPillEnabled = clipDto.overlayBgPillEnabled,
                    overlayPosX = clipDto.overlayPosX,
                    overlayPosY = clipDto.overlayPosY,
                    overlayScale = clipDto.overlayScale,
                    overlayRotationDeg = clipDto.overlayRotationDeg,
                    brightness = clipDto.brightness,
                    contrast = clipDto.contrast,
                    saturation = clipDto.saturation,
                    shaderPreset = ShaderPreset.fromNameOrDefault(clipDto.shaderPreset),
                    shaderIntensity = clipDto.shaderIntensity,
                    isMuted = clipDto.isMuted,
                    keepPitch = clipDto.keepPitch,
                    speedCurvePreset = SpeedCurvePreset.fromNameOrDefault(clipDto.speedCurvePreset).name,
                    speedCurvePoints = clipDto.speedCurvePoints,
                    exposure = clipDto.exposure,
                    highlights = clipDto.highlights,
                    shadows = clipDto.shadows,
                    temperature = clipDto.temperature,
                    tint = clipDto.tint,
                    sharpness = clipDto.sharpness,
                    vignette = clipDto.vignette,
                    opacity = clipDto.opacity,
                    blur = clipDto.blur,
                    keyframesJson = clipDto.keyframesJson,
                    maskShape = clipDto.maskShape,
                    maskCenterX = clipDto.maskCenterX,
                    maskCenterY = clipDto.maskCenterY,
                    maskWidth = clipDto.maskWidth,
                    maskHeight = clipDto.maskHeight,
                    maskRotationDeg = clipDto.maskRotationDeg,
                    maskFeather = clipDto.maskFeather,
                    maskCornerRadius = clipDto.maskCornerRadius,
                    maskInverted = clipDto.maskInverted,
                    textStyleJson = clipDto.textStyleJson,
                    effectsJson = clipDto.effectsJson,
                ),
            )
            clipIdMap[clipDto.id] = newClipId
        }

        payload.transitions.forEach { transitionDto ->
            val newTrackId = trackIdMap[transitionDto.trackId] ?: return@forEach
            val newFromId = clipIdMap[transitionDto.fromClipId] ?: return@forEach
            val newToId = clipIdMap[transitionDto.toClipId] ?: return@forEach
            transitionDao.insertTransition(
                TransitionEntity(
                    projectId = projectId,
                    trackId = newTrackId,
                    fromClipId = newFromId,
                    toClipId = newToId,
                    type = TransitionType.entries.firstOrNull { it.name == transitionDto.type }
                        ?: TransitionType.CUT,
                    durationMs = transitionDto.durationMs,
                ),
            )
        }

        val currentProject = projectDao.getProjectById(projectId) ?: return
        projectDao.updateProject(
            currentProject.copy(
                playheadMs = payload.playheadMs,
                globalEffectsJson = payload.globalEffectsJson,
                updatedAtMs = now,
            ),
        )
    }

    private suspend fun recordSnapshotLocked(
        projectId: Long,
        label: String,
        nowMs: Long,
    ) {
        val project = projectDao.getProjectById(projectId) ?: return
        val tracks = trackDao.getTracksForProject(projectId)
        val clips = clipDao.getClipsForProject(projectId)
        val transitions = transitionDao.getTransitionsForProject(projectId)

        val existingSnapshots = snapshotDao.getSnapshotsForProject(projectId)
        val activeRevision = existingSnapshots.firstOrNull { it.isActive }?.revisionIndex
            ?: existingSnapshots.maxOfOrNull { it.revisionIndex }
            ?: -1

        if (activeRevision >= 0) {
            snapshotDao.deleteSnapshotsAfterRevision(projectId, activeRevision)
        }

        val nextRevision = activeRevision + 1
        snapshotDao.clearActiveForProject(projectId)
        val json = snapshotCodec.encode(project, tracks, clips, transitions)
        snapshotDao.insertSnapshot(
            ProjectSnapshotEntity(
                projectId = projectId,
                revisionIndex = nextRevision,
                label = label,
                timelineJson = json,
                isActive = true,
                createdAtMs = nowMs,
            ),
        )
    }

    private fun ProjectWithTimeline.toDomainProject(): TimelineProject {
        val allClips = tracks.flatMap { it.clips }
        val durationMs = allClips.maxOfOrNull { it.startTimeMs + it.durationMs } ?: 0L
        return TimelineProject(
            id = project.id,
            title = project.title,
            aspectRatio = AspectRatioPreset.fromNameOrDefault(project.aspectRatioName),
            targetFps = FrameRatePreset.fromFpsOrDefault(project.targetFps),
            createdAtMs = project.createdAtMs,
            updatedAtMs = project.updatedAtMs,
            playheadMs = project.playheadMs,
            durationMs = durationMs,
            trackCount = tracks.size,
            clipCount = allClips.size,
        )
    }

    private fun ProjectWithTimeline.toDomainTimelineState(): TimelineState {
        val domainTracks = tracks
            .sortedBy { it.track.orderIndex }
            .map { trackDetails ->
                val entity = trackDetails.track
                val domainClips = trackDetails.clips
                    .sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
                    .map { clip ->
                        val fallbackSource = maxOf(clip.trimEndMs, (clip.durationMs * clip.speed).toLong())
                        TimelineClip(
                            id = clip.id,
                            projectId = clip.projectId,
                            trackId = clip.trackId,
                            sourceUri = clip.sourceUri,
                            displayName = clip.displayName,
                            startTimeMs = clip.startTimeMs,
                            durationMs = clip.durationMs,
                            sourceDurationMs = clip.sourceDurationMs.takeIf { it > 0L } ?: fallbackSource,
                            trimStartMs = clip.trimStartMs,
                            trimEndMs = clip.trimEndMs,
                            speed = clip.speed,
                            volume = clip.volume,
                            orderIndex = clip.orderIndex,
                            fadeInMs = clip.fadeInMs,
                            fadeOutMs = clip.fadeOutMs,
                            clipKind = clip.clipKind,
                            overlayText = clip.overlayText,
                            overlayFontFamily = clip.overlayFontFamily,
                            overlayFontSizeSp = clip.overlayFontSizeSp,
                            overlayTextColorArgb = clip.overlayTextColorArgb,
                            overlayBgColorArgb = clip.overlayBgColorArgb,
                            overlayBgPillEnabled = clip.overlayBgPillEnabled,
                            overlayPosX = clip.overlayPosX,
                            overlayPosY = clip.overlayPosY,
                            overlayScale = clip.overlayScale,
                            overlayRotationDeg = clip.overlayRotationDeg,
                            brightness = clip.brightness,
                            contrast = clip.contrast,
                            saturation = clip.saturation,
                            shaderPreset = clip.shaderPreset,
                            shaderIntensity = clip.shaderIntensity,
                            isMuted = clip.isMuted,
                            keepPitch = clip.keepPitch,
                            speedCurvePreset = SpeedCurvePreset.fromNameOrDefault(clip.speedCurvePreset),
                            speedCurvePoints = clip.speedCurvePoints,
                            exposure = clip.exposure,
                            highlights = clip.highlights,
                            shadows = clip.shadows,
                            temperature = clip.temperature,
                            tint = clip.tint,
                            sharpness = clip.sharpness,
                            vignette = clip.vignette,
                            opacity = clip.opacity,
                            blur = clip.blur,
                            keyframes = KeyframeCodec.decode(clip.keyframesJson),
                            mask = ClipMask(
                                shape = MaskShape.fromNameOrDefault(clip.maskShape),
                                centerX = clip.maskCenterX,
                                centerY = clip.maskCenterY,
                                width = clip.maskWidth,
                                height = clip.maskHeight,
                                rotationDeg = clip.maskRotationDeg,
                                feather = clip.maskFeather,
                                cornerRadius = clip.maskCornerRadius,
                                inverted = clip.maskInverted,
                            ),
                            textStyle = TextStyleCodec.decode(clip.textStyleJson),
                            effects = EffectSpecCodec.decodeList(clip.effectsJson),
                        )
                    }
                val domainTransitions = trackDetails.transitions.map { transition ->
                    TimelineTransition(
                        id = transition.id,
                        projectId = transition.projectId,
                        trackId = transition.trackId,
                        fromClipId = transition.fromClipId,
                        toClipId = transition.toClipId,
                        type = transition.type,
                        durationMs = transition.durationMs,
                    )
                }
                TimelineTrack(
                    id = entity.id,
                    projectId = entity.projectId,
                    type = entity.type,
                    label = entity.label,
                    orderIndex = entity.orderIndex,
                    isMuted = entity.isMuted,
                    isLocked = entity.isLocked,
                    isHidden = entity.isHidden,
                    clips = domainClips,
                    transitions = domainTransitions,
                    isSolo = entity.isSolo,
                )
            }

        val orderedSnapshots = snapshots.sortedBy { it.revisionIndex }
        val activeIndex = orderedSnapshots.indexOfFirst { it.isActive }
            .let { if (it >= 0) it else (orderedSnapshots.lastIndex).coerceAtLeast(0) }

        val domainProject = toDomainProject()
        return TimelineState(
            project = domainProject,
            tracks = domainTracks,
            playheadMs = domainProject.playheadMs,
            totalDurationMs = domainProject.durationMs,
            canUndo = orderedSnapshots.isNotEmpty() && activeIndex > 0,
            canRedo = orderedSnapshots.isNotEmpty() && activeIndex < orderedSnapshots.lastIndex,
            activeSnapshotIndex = activeIndex,
            snapshotCount = orderedSnapshots.size,
            globalEffects = EffectSpecCodec.decodeList(project.globalEffectsJson),
        )
    }

    private fun MediaAssetEntity.toDomain(): MediaAsset = MediaAsset(
        id = id,
        projectId = projectId,
        uri = uri,
        displayName = displayName,
        mediaKind = mediaKind,
        mimeType = mimeType,
        durationMs = durationMs,
        width = width,
        height = height,
        rotationDegrees = rotationDegrees,
        frameRate = frameRate,
        hasAudio = hasAudio,
        fileSizeBytes = fileSizeBytes,
        thumbnailPath = thumbnailPath,
        hasPersistedPermission = hasPersistedPermission,
        validationStatus = validationStatus,
        validationNote = validationNote,
        importedAtMs = importedAtMs,
    )
}
