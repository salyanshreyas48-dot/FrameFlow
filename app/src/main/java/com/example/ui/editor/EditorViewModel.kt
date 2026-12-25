package com.example.ui.editor

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.example.data.repository.TimelineRepository
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.ClipKind
import com.example.domain.model.ClipMask
import com.example.domain.model.EasingCurve
import com.example.domain.model.EffectSpec
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.ImportBatchResult
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.MediaAsset
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.ShaderPreset
import com.example.domain.model.SpeedCurveCodec
import com.example.domain.model.SpeedCurvePreset
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineState
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType
import com.example.domain.timeline.TimelineCommand
import com.example.media.CompositionPreviewController
import com.example.media.CompositionVideoMode
import com.example.media.DeviceExportCapabilities
import com.example.media.ExportCoordinator
import com.example.media.ExportJobState
import com.example.media.ExportCodecPreset
import com.example.media.ExportQualityPreset
import com.example.media.ExportRequest
import com.example.media.ExportResolutionPreset
import com.example.media.TimelineCompositionBuilder
import com.example.media.VoiceoverRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface EditorUiState {
    data object Loading : EditorUiState
    data class Ready(
        val timeline: TimelineState,
        val mediaBin: List<MediaAsset>,
        val isImportingMedia: Boolean,
        val lastImportResult: ImportBatchResult?,
        val selectedClipId: Long?,
        val zoomScale: Float,
        val snapEnabled: Boolean,
        val playheadMs: Long,
        val isPlaying: Boolean,
        val player: Player?,
        val hasPlayableComposition: Boolean,
        val compositionVideoMode: CompositionVideoMode,
        val previewError: String?,
        val isRecordingVoiceover: Boolean,
        val recordingDurationMs: Long,
        val recordingAmplitude: Float,
        val voiceoverError: String?,
        val exportCapabilities: DeviceExportCapabilities,
        val exportState: ExportJobState,
        val isComparingOriginal: Boolean = false,
    ) : EditorUiState

    data object NotFound : EditorUiState
}

class EditorViewModel(
    private val projectId: Long,
    private val repository: TimelineRepository,
    appContext: Context,
    private val exportCoordinator: ExportCoordinator = ExportCoordinator(appContext.applicationContext),
) : ViewModel() {

    private val appContext = appContext.applicationContext

    private val previewController = CompositionPreviewController(
        context = this.appContext,
        scope = viewModelScope,
    )

    private val voiceoverRecorder = VoiceoverRecorder(
        context = this.appContext,
        scope = viewModelScope,
    )

    private val isImporting = MutableStateFlow(false)
    private val lastImportResult = MutableStateFlow<ImportBatchResult?>(null)
    private val selectedClipId = MutableStateFlow<Long?>(null)
    private val zoomScale = MutableStateFlow(1.0f)
    private val snapEnabled = MutableStateFlow(true)
    private val hasPlayableComposition = MutableStateFlow(false)
    private val uiVoiceoverNotice = MutableStateFlow<String?>(null)
    private val draftClipOverride = MutableStateFlow<TimelineClip?>(null)
    private val bypassColorAdjustments = MutableStateFlow(false)

    private val effectiveTimelineFlow = combine(
        repository.observeTimelineState(projectId),
        draftClipOverride,
    ) { timeline, draft ->
        if (timeline == null || draft == null) timeline else applyDraftClip(timeline, draft)
    }.distinctUntilChanged()

    init {
        viewModelScope.launch {
            combine(
                effectiveTimelineFlow,
                repository.observeMediaBin(projectId),
                bypassColorAdjustments,
            ) { timeline, bin, bypass ->
                Triple(timeline, bin, bypass)
            }
                .distinctUntilChanged()
                .collect { (timeline, bin, bypass) ->
                    if (timeline != null) {
                        val validClipIds = timeline.tracks.flatMap { it.clips }.map { it.id }.toSet()
                        if (selectedClipId.value !in validClipIds) {
                            selectedClipId.value = null
                        }
                        val built = TimelineCompositionBuilder.build(
                            timeline = timeline,
                            mediaAssets = bin,
                            context = appContext,
                            bypassColorAdjustments = bypass,
                        )
                        hasPlayableComposition.value = built.hasPlayableMedia
                        previewController.updateComposition(
                            built = built,
                            fallbackBuilder = {
                                TimelineCompositionBuilder.build(
                                    timeline = timeline,
                                    mediaAssets = bin,
                                    forceSingleVideoSequence = true,
                                    context = appContext,
                                    bypassColorAdjustments = bypass,
                                )
                            },
                        )
                    }
                }
        }
    }

    private fun applyDraftClip(timeline: TimelineState, draft: TimelineClip): TimelineState {
        var found = false
        val updatedTracks = timeline.tracks.map { track ->
            if (track.clips.none { it.id == draft.id }) return@map track
            found = true
            val preserveGaps = track.type != TrackType.VIDEO
            var cursorMs = 0L
            val nextClips = track.clips
                .sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
                .map { clip ->
                    val candidate = if (clip.id == draft.id) draft else clip
                    val nextStart = if (preserveGaps) {
                        maxOf(cursorMs, candidate.startTimeMs.coerceAtLeast(0L))
                    } else {
                        cursorMs
                    }
                    val positioned = candidate.copy(startTimeMs = nextStart)
                    cursorMs = positioned.startTimeMs + positioned.durationMs
                    positioned
                }
            track.copy(clips = nextClips)
        }
        if (!found) return timeline
        val totalDuration = updatedTracks
            .flatMap { it.clips }
            .maxOfOrNull { it.endTimeMs } ?: 0L
        return timeline.copy(
            tracks = updatedTracks,
            totalDurationMs = totalDuration,
        )
    }

    private val editorControlsFlow = combine(
        selectedClipId,
        zoomScale,
        snapEnabled,
        hasPlayableComposition,
    ) { selected, zoom, snap, hasPlayable ->
        ControlsSnapshot(selected, zoom, snap, hasPlayable)
    }

    private val playbackFlow = combine(
        previewController.positionMs,
        previewController.isPlaying,
        previewController.player,
        previewController.playerError,
        previewController.videoMode,
    ) { posMs, playing, player, error, videoMode ->
        PlaybackSnapshot(posMs, playing, player, error, videoMode)
    }

    private val voiceoverFlow = combine(
        voiceoverRecorder.isRecording,
        voiceoverRecorder.elapsedMs,
        voiceoverRecorder.amplitude,
        voiceoverRecorder.errorMessage,
        uiVoiceoverNotice,
    ) { recording, elapsed, amp, recorderErr, uiNotice ->
        VoiceoverSnapshot(recording, elapsed, amp, recorderErr ?: uiNotice)
    }

    private val importFlow = combine(isImporting, lastImportResult) { importing, batch ->
        importing to batch
    }

    private val exportFlow = combine(
        exportCoordinator.capabilities,
        exportCoordinator.exportState,
    ) { capabilities, jobState ->
        capabilities to jobState
    }

    private val controlsAndPlaybackFlow = combine(
        editorControlsFlow,
        playbackFlow,
    ) { controls, playback ->
        controls to playback
    }

    private val extraStatusFlow = combine(
        voiceoverFlow,
        exportFlow,
        bypassColorAdjustments,
    ) { voiceover, export, comparing ->
        Triple(voiceover, export, comparing)
    }

    val uiState: StateFlow<EditorUiState> = combine(
        effectiveTimelineFlow,
        repository.observeMediaBin(projectId),
        importFlow,
        controlsAndPlaybackFlow,
        extraStatusFlow,
    ) { timeline, mediaBin, (importing, batchResult), (controls, playback), (voiceover, export, comparing) ->
        if (timeline == null) {
            EditorUiState.NotFound
        } else {
            val (capabilities, exportJobState) = export
            EditorUiState.Ready(
                timeline = timeline,
                mediaBin = mediaBin,
                isImportingMedia = importing,
                lastImportResult = batchResult,
                selectedClipId = controls.selectedClipId,
                zoomScale = controls.zoomScale,
                snapEnabled = controls.snapEnabled,
                playheadMs = playback.positionMs,
                isPlaying = playback.isPlaying,
                player = playback.player,
                hasPlayableComposition = controls.hasPlayableComposition,
                compositionVideoMode = playback.videoMode,
                previewError = playback.error,
                isRecordingVoiceover = voiceover.isRecording,
                recordingDurationMs = voiceover.durationMs,
                recordingAmplitude = voiceover.amplitude,
                voiceoverError = voiceover.error,
                exportCapabilities = capabilities,
                exportState = exportJobState,
                isComparingOriginal = comparing,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = EditorUiState.Loading,
    )

    fun togglePlayPause() {
        previewController.togglePlayPause()
    }

    fun pausePlaybackAndDetachSurface() {
        previewController.pause()
        previewController.clearSurfaceSafely()
        if (voiceoverRecorder.isRecording.value) {
            voiceoverRecorder.cancelRecording()
        }
    }

    fun stepFrame(deltaFrames: Int) {
        val fps = (uiState.value as? EditorUiState.Ready)?.timeline?.project?.targetFps?.fps ?: 30
        previewController.stepFrame(deltaFrames, fps)
        viewModelScope.launch {
            repository.updatePlayhead(projectId, previewController.positionMs.value)
        }
    }

    fun scrubPlayhead(positionMs: Long) {
        previewController.pause()
        previewController.seekTo(positionMs)
    }

    fun commitPlayhead(positionMs: Long) {
        previewController.seekTo(positionMs)
        viewModelScope.launch {
            repository.updatePlayhead(projectId, positionMs)
        }
    }

    fun selectClip(clipId: Long?) {
        selectedClipId.value = clipId
    }

    fun setZoomScale(newZoom: Float) {
        zoomScale.value = newZoom.coerceIn(
            TimelineConstants.MIN_ZOOM_SCALE,
            TimelineConstants.MAX_ZOOM_SCALE,
        )
    }

    fun toggleSnapEnabled() {
        snapEnabled.value = !snapEnabled.value
    }

    fun trimClip(clipId: Long, newTrimStartMs: Long, newTrimEndMs: Long) {
        dispatch(TimelineCommand.TrimClip(clipId, newTrimStartMs, newTrimEndMs))
    }

    fun splitClipAtPlayhead(clipId: Long) {
        val playhead = previewController.positionMs.value
        dispatch(TimelineCommand.SplitClipAtPlayhead(clipId, playhead))
    }

    fun deleteClip(clipId: Long) {
        dispatch(TimelineCommand.DeleteClip(clipId))
    }

    fun duplicateClip(clip: TimelineClip, trackId: Long) {
        val copyName = if (clip.displayName.endsWith("Copy")) clip.displayName else "${clip.displayName} Copy"
        val playhead = previewController.positionMs.value
        when (clip.clipKind) {
            ClipKind.MEDIA -> {
                dispatch(
                    TimelineCommand.AppendClip(
                        trackId = trackId,
                        displayName = copyName,
                        sourceUri = clip.sourceUri,
                        sourceDurationMs = clip.sourceDurationMs.coerceAtLeast(clip.durationMs),
                    ),
                )
            }

            ClipKind.TEXT_OVERLAY -> {
                dispatch(
                    TimelineCommand.InsertTextOverlay(
                        trackId = trackId,
                        text = clip.overlayText.ifBlank { "Caption" },
                        fontFamily = clip.overlayFontFamily,
                        fontSizeSp = clip.overlayFontSizeSp,
                        textColorArgb = clip.overlayTextColorArgb,
                        bgColorArgb = clip.overlayBgColorArgb,
                        bgPillEnabled = clip.overlayBgPillEnabled,
                        playheadMs = clip.endTimeMs.coerceAtLeast(playhead),
                        durationMs = clip.durationMs,
                    ),
                )
            }

            ClipKind.PIP_IMAGE_OVERLAY -> {
                dispatch(
                    TimelineCommand.InsertPipImageOverlay(
                        trackId = trackId,
                        displayName = copyName,
                        sourceUri = clip.sourceUri,
                        playheadMs = clip.endTimeMs.coerceAtLeast(playhead),
                        durationMs = clip.durationMs,
                    ),
                )
            }
        }
    }

    fun renameProject(newTitle: String) {
        viewModelScope.launch {
            repository.renameProject(projectId, newTitle)
        }
    }

    fun updateProjectFormat(aspectRatio: AspectRatioPreset, targetFps: FrameRatePreset) {
        viewModelScope.launch {
            repository.updateProjectFormat(projectId, aspectRatio, targetFps)
        }
    }

    fun reorderClip(clipId: Long, toIndex: Int) {
        dispatch(TimelineCommand.ReorderClip(clipId, toIndex))
    }

    fun setClipSpeed(clipId: Long, speed: Float) {
        dispatch(TimelineCommand.SetClipSpeed(clipId, speed))
    }

    fun setClipGain(clipId: Long, gain: Float) {
        dispatch(TimelineCommand.SetClipGain(clipId, gain))
    }

    fun setClipFades(clipId: Long, fadeInMs: Long, fadeOutMs: Long) {
        dispatch(TimelineCommand.SetClipFades(clipId, fadeInMs, fadeOutMs))
    }

    fun setDraftClipOverride(clip: TimelineClip?) {
        draftClipOverride.value = clip
    }

    fun setBypassColorAdjustments(bypass: Boolean) {
        bypassColorAdjustments.value = bypass
    }

    fun clearDraftAndBypass() {
        draftClipOverride.value = null
        bypassColorAdjustments.value = false
    }

    fun commitSpeedDraft(clip: TimelineClip) {
        draftClipOverride.value = null
        dispatch(
            TimelineCommand.SetClipSpeed(
                clipId = clip.id,
                speed = clip.speed,
                keepPitch = clip.keepPitch,
                speedCurvePreset = clip.speedCurvePreset,
                speedCurvePoints = clip.speedCurvePoints,
            ),
        )
    }

    fun commitAudioDraft(clip: TimelineClip) {
        draftClipOverride.value = null
        dispatch(
            TimelineCommand.UpdateClipAudio(
                clipId = clip.id,
                volume = clip.volume,
                fadeInMs = clip.fadeInMs,
                fadeOutMs = clip.fadeOutMs,
                isMuted = clip.isMuted,
                playheadMs = previewController.positionMs.value,
            ),
        )
    }

    fun applyAudioDraftToAll(clip: TimelineClip) {
        draftClipOverride.value = null
        dispatch(
            TimelineCommand.ApplyAudioToAllClips(
                volume = clip.volume,
                fadeInMs = clip.fadeInMs,
                fadeOutMs = clip.fadeOutMs,
                isMuted = clip.isMuted,
            ),
        )
    }

    fun extractAudioFromClip(clipId: Long) {
        draftClipOverride.value = null
        dispatch(TimelineCommand.ExtractAudioFromClip(clipId))
    }

    fun commitColorAdjustDraft(clip: TimelineClip) {
        draftClipOverride.value = null
        bypassColorAdjustments.value = false
        dispatch(
            TimelineCommand.UpdateClipColorAdjust(
                clipId = clip.id,
                exposure = clip.exposure,
                brightness = clip.brightness,
                contrast = clip.contrast,
                saturation = clip.saturation,
                highlights = clip.highlights,
                shadows = clip.shadows,
                temperature = clip.temperature,
                tint = clip.tint,
                sharpness = clip.sharpness,
                vignette = clip.vignette,
                shaderPreset = clip.shaderPreset,
                shaderIntensity = clip.shaderIntensity,
            ),
        )
    }

    fun toggleKeyframeAtPlayhead(clipId: Long) {
        dispatch(
            TimelineCommand.ToggleKeyframeAtPlayhead(
                clipId = clipId,
                playheadMs = previewController.positionMs.value,
            ),
        )
    }

    fun upsertKeyframe(
        clipId: Long,
        property: KeyframeProperty,
        timeOffsetMs: Long,
        value: Float,
        easing: EasingCurve? = null,
    ) {
        dispatch(
            TimelineCommand.UpsertKeyframe(
                clipId = clipId,
                property = property,
                timeOffsetMs = timeOffsetMs,
                value = value,
                easing = easing,
            ),
        )
    }

    fun setKeyframeEasing(
        clipId: Long,
        property: KeyframeProperty,
        timeOffsetMs: Long,
        easing: EasingCurve,
    ) {
        draftClipOverride.value = null
        dispatch(
            TimelineCommand.SetKeyframeEasing(
                clipId = clipId,
                property = property,
                timeOffsetMs = timeOffsetMs,
                easing = easing,
            ),
        )
    }

    fun removeKeyframeAt(clipId: Long, timeOffsetMs: Long) {
        dispatch(
            TimelineCommand.RemoveKeyframeAt(
                clipId = clipId,
                timeOffsetMs = timeOffsetMs,
            ),
        )
    }

    fun commitMaskDraft(clipId: Long, mask: ClipMask) {
        draftClipOverride.value = null
        dispatch(
            TimelineCommand.UpdateClipMask(
                clipId = clipId,
                mask = mask,
            ),
        )
    }

    fun updateClipEffects(
        clipId: Long,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        shaderPreset: ShaderPreset,
        shaderIntensity: Float,
    ) {
        dispatch(
            TimelineCommand.UpdateClipEffects(
                clipId = clipId,
                brightness = brightness,
                contrast = contrast,
                saturation = saturation,
                shaderPreset = shaderPreset,
                shaderIntensity = shaderIntensity,
            ),
        )
    }

    fun updateTransition(
        trackId: Long,
        fromClipId: Long,
        toClipId: Long,
        type: TransitionType,
        durationMs: Long,
        applyToAll: Boolean = false,
    ) {
        dispatch(
            TimelineCommand.UpdateTransition(
                trackId = trackId,
                fromClipId = fromClipId,
                toClipId = toClipId,
                type = type,
                durationMs = durationMs,
                applyToAll = applyToAll,
            ),
        )
    }

    fun commitClipEffect(clipId: Long, effect: EffectSpec) {
        dispatch(TimelineCommand.AddOrUpdateClipEffect(clipId = clipId, effect = effect))
    }

    fun removeClipEffect(clipId: Long, effectId: String) {
        dispatch(TimelineCommand.RemoveClipEffect(clipId = clipId, effectId = effectId))
    }

    fun commitGlobalEffect(effect: EffectSpec) {
        dispatch(TimelineCommand.AddOrUpdateGlobalEffect(effect = effect))
    }

    fun removeGlobalEffect(effectId: String) {
        dispatch(TimelineCommand.RemoveGlobalEffect(effectId = effectId))
    }

    fun previewTransitionLoop(seamTimeMs: Long, durationMs: Long) {
        val current = (uiState.value as? EditorUiState.Ready)?.timeline ?: return
        val maxMs = current.totalDurationMs.coerceAtLeast(1_000L)
        val halfSpan = durationMs.coerceIn(300L, 2_000L)
        val startMs = (seamTimeMs - halfSpan).coerceIn(0L, maxMs)
        previewController.seekTo(startMs)
        previewController.play()
    }

    fun startExport(
        resolution: ExportResolutionPreset,
        fps: FrameRatePreset,
        quality: ExportQualityPreset,
        codec: ExportCodecPreset = ExportCodecPreset.H264_AVC,
    ) {
        val current = (uiState.value as? EditorUiState.Ready)?.timeline ?: return
        previewController.pause()
        exportCoordinator.startExport(
            ExportRequest(
                projectId = current.project.id,
                projectTitle = current.project.title,
                aspectRatio = current.project.aspectRatio,
                resolution = resolution,
                fps = fps,
                quality = quality,
                codec = codec,
            ),
        )
    }

    fun cancelExport() {
        exportCoordinator.cancelExport()
    }

    fun dismissExportResult() {
        exportCoordinator.dismissState()
    }

    fun commitTextStyleDraft(clip: TimelineClip) {
        draftClipOverride.value = null
        dispatch(
            TimelineCommand.UpdateTextClipProStyle(
                clipId = clip.id,
                text = clip.overlayText,
                fontFamily = clip.overlayFontFamily,
                fontSizeSp = clip.overlayFontSizeSp,
                textColorArgb = clip.overlayTextColorArgb,
                bgColorArgb = clip.overlayBgColorArgb,
                bgPillEnabled = clip.overlayBgPillEnabled,
                textStyle = clip.textStyle,
            ),
        )
    }

    fun insertTextOverlay(text: String) {
        val playhead = previewController.positionMs.value
        dispatch(
            TimelineCommand.InsertTextOverlay(
                text = text,
                playheadMs = playhead,
            ),
        )
    }

    fun insertPipImageOverlay(uri: Uri) {
        val playhead = previewController.positionMs.value
        viewModelScope.launch {
            isImporting.value = true
            try {
                lastImportResult.value = repository.importMediaUris(projectId, listOf(uri))
            } finally {
                isImporting.value = false
            }
            val displayName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "PiP Photo" } ?: "PiP Photo"
            val outcome = repository.dispatchCommand(
                projectId,
                TimelineCommand.InsertPipImageOverlay(
                    displayName = displayName,
                    sourceUri = uri.toString(),
                    playheadMs = playhead,
                ),
            )
            if (outcome.mutated && outcome.selectedClipId != null) {
                selectedClipId.value = outcome.selectedClipId
            }
        }
    }

    fun addImageAssetAsPipOverlay(assetId: Long) {
        val playhead = previewController.positionMs.value
        viewModelScope.launch {
            val outcome = repository.addImageAssetAsPipOverlay(projectId, assetId, playhead)
            if (outcome.mutated && outcome.selectedClipId != null) {
                selectedClipId.value = outcome.selectedClipId
            }
        }
    }

    fun updateOverlayStyle(
        clipId: Long,
        text: String,
        fontFamily: OverlayFontFamily,
        fontSizeSp: Float,
        textColorArgb: Long,
        bgColorArgb: Long,
        bgPillEnabled: Boolean,
    ) {
        dispatch(
            TimelineCommand.UpdateOverlayStyle(
                clipId = clipId,
                text = text,
                fontFamily = fontFamily,
                fontSizeSp = fontSizeSp,
                textColorArgb = textColorArgb,
                bgColorArgb = bgColorArgb,
                bgPillEnabled = bgPillEnabled,
            ),
        )
    }

    fun updateOverlayTransform(
        clipId: Long,
        posX: Float,
        posY: Float,
        scale: Float,
        rotationDeg: Float,
    ) {
        dispatch(
            TimelineCommand.UpdateOverlayTransform(
                clipId = clipId,
                posX = posX,
                posY = posY,
                scale = scale,
                rotationDeg = rotationDeg,
                playheadMs = previewController.positionMs.value,
            ),
        )
    }

    fun updateOverlayTiming(
        clipId: Long,
        newStartTimeMs: Long,
        newEndTimeMs: Long,
    ) {
        dispatch(
            TimelineCommand.UpdateOverlayTiming(
                clipId = clipId,
                newStartTimeMs = newStartTimeMs,
                newEndTimeMs = newEndTimeMs,
            ),
        )
    }

    fun startVoiceoverRecording() {
        uiVoiceoverNotice.value = null
        previewController.pause()
        voiceoverRecorder.startRecording(previewController.positionMs.value)
    }

    fun stopAndInsertVoiceover() {
        val recorded = voiceoverRecorder.stopRecording() ?: return
        viewModelScope.launch {
            val outcome = repository.insertVoiceoverRecording(
                projectId = projectId,
                audioFile = recorded.file,
                durationMs = recorded.durationMs,
                playheadMs = recorded.anchorPlayheadMs,
            )
            if (outcome.mutated && outcome.selectedClipId != null) {
                selectedClipId.value = outcome.selectedClipId
            }
        }
    }

    fun cancelVoiceoverRecording() {
        voiceoverRecorder.cancelRecording()
    }

    fun reportVoiceoverPermissionDenied() {
        uiVoiceoverNotice.value = "Microphone permission is required to record voiceovers."
    }

    fun dismissVoiceoverError() {
        voiceoverRecorder.clearError()
        uiVoiceoverNotice.value = null
    }

    fun importMediaUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isImporting.value = true
            try {
                lastImportResult.value = repository.importMediaUris(projectId, uris)
            } finally {
                isImporting.value = false
            }
        }
    }

    fun dismissImportResult() {
        lastImportResult.value = null
    }

    fun addAssetToTimeline(assetId: Long) {
        viewModelScope.launch {
            val outcome = repository.addAssetToTimeline(projectId, assetId)
            if (outcome.selectedClipId != null) {
                selectedClipId.value = outcome.selectedClipId
            }
        }
    }

    fun removeMediaAsset(assetId: Long) {
        viewModelScope.launch {
            repository.removeMediaAsset(assetId)
        }
    }

    fun addTrack(type: TrackType) {
        dispatch(TimelineCommand.AddTrack(type))
    }

    fun addClipToTrack(
        trackId: Long,
        displayName: String,
        sourceUri: String,
        durationMs: Long,
    ) {
        dispatch(
            TimelineCommand.AppendClip(
                trackId = trackId,
                displayName = displayName,
                sourceUri = sourceUri,
                sourceDurationMs = durationMs,
            ),
        )
    }

    fun toggleTrackMute(trackId: Long) {
        dispatch(TimelineCommand.ToggleTrackMute(trackId))
    }

    fun toggleTrackSolo(trackId: Long) {
        dispatch(TimelineCommand.ToggleTrackSolo(trackId))
    }

    fun toggleTrackLock(trackId: Long) {
        dispatch(TimelineCommand.ToggleTrackLock(trackId))
    }

    fun undo() {
        viewModelScope.launch {
            repository.undo(projectId)
        }
    }

    fun redo() {
        viewModelScope.launch {
            repository.redo(projectId)
        }
    }

    private fun dispatch(command: TimelineCommand) {
        viewModelScope.launch {
            val outcome = repository.dispatchCommand(projectId, command)
            if (outcome.mutated && outcome.selectedClipId != null) {
                selectedClipId.value = outcome.selectedClipId
            }
        }
    }

    override fun onCleared() {
        voiceoverRecorder.release()
        previewController.release()
        super.onCleared()
    }

    private data class ControlsSnapshot(
        val selectedClipId: Long?,
        val zoomScale: Float,
        val snapEnabled: Boolean,
        val hasPlayableComposition: Boolean,
    )

    private data class PlaybackSnapshot(
        val positionMs: Long,
        val isPlaying: Boolean,
        val player: Player?,
        val error: String?,
        val videoMode: CompositionVideoMode,
    )

    private data class VoiceoverSnapshot(
        val isRecording: Boolean,
        val durationMs: Long,
        val amplitude: Float,
        val error: String?,
    )

    class Factory(
        private val projectId: Long,
        private val repository: TimelineRepository,
        private val appContext: Context,
        private val exportCoordinator: ExportCoordinator? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EditorViewModel(
                projectId = projectId,
                repository = repository,
                appContext = appContext,
                exportCoordinator = exportCoordinator ?: ExportCoordinator(appContext.applicationContext),
            ) as T
        }
    }
}
