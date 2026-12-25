package com.example.ui.editor

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.ClipMask
import com.example.domain.model.EasingCurve
import com.example.domain.model.EffectSpec
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.ShaderPreset
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineState
import com.example.domain.model.TimelineTransition
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType
import com.example.domain.timeline.TimelineReducer
import com.example.media.CompositionVideoMode
import com.example.media.ExportCodecPreset
import com.example.media.ExportQualityPreset
import com.example.media.ExportResolutionPreset
import com.example.ui.components.StudioActionPill
import com.example.ui.components.StudioSelectChip
import com.example.ui.projects.RenameProjectDialog
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.StudioTextStyles
import com.example.ui.util.formatPreciseTimecode

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onNavigateBack)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val colors = FrameFlowThemeTokens.colors

    val recordAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startVoiceoverRecording()
        } else {
            viewModel.reportVoiceoverPermissionDenied()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.pausePlaybackAndDetachSurface()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.pausePlaybackAndDetachSurface()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.trueBlack),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (val state = uiState) {
            EditorUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = colors.cyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            EditorUiState.NotFound -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Sequence not found",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    StudioActionPill(onClick = onNavigateBack) {
                        Text(stringResource(R.string.action_back))
                    }
                }
            }

            is EditorUiState.Ready -> {
                EditorWorkspaceContent(
                    state = state,
                    onBack = {
                        viewModel.pausePlaybackAndDetachSurface()
                        onNavigateBack()
                    },
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                    onRenameProject = viewModel::renameProject,
                    onUpdateFormat = viewModel::updateProjectFormat,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onScrubPlayhead = viewModel::scrubPlayhead,
                    onCommitPlayhead = viewModel::commitPlayhead,
                    onToggleSnap = viewModel::toggleSnapEnabled,
                    onZoomChange = viewModel::setZoomScale,
                    onSelectClip = viewModel::selectClip,
                    onTrimClip = viewModel::trimClip,
                    onSplitClip = viewModel::splitClipAtPlayhead,
                    onDuplicateClip = viewModel::duplicateClip,
                    onDeleteClip = viewModel::deleteClip,
                    onReorderClip = viewModel::reorderClip,
                    onSetClipSpeed = viewModel::setClipSpeed,
                    onSetClipGain = viewModel::setClipGain,
                    onSetClipFades = viewModel::setClipFades,
                    onUpdateClipEffects = viewModel::updateClipEffects,
                    onDraftClipChange = viewModel::setDraftClipOverride,
                    onBypassColorChange = viewModel::setBypassColorAdjustments,
                    onClearDraftAndBypass = viewModel::clearDraftAndBypass,
                    onCommitSpeedDraft = viewModel::commitSpeedDraft,
                    onCommitAudioDraft = viewModel::commitAudioDraft,
                    onApplyAudioToAll = viewModel::applyAudioDraftToAll,
                    onExtractAudio = viewModel::extractAudioFromClip,
                    onCommitColorAdjustDraft = viewModel::commitColorAdjustDraft,
                    onToggleKeyframeAtPlayhead = viewModel::toggleKeyframeAtPlayhead,
                    onSetKeyframeEasing = viewModel::setKeyframeEasing,
                    onCommitMaskDraft = viewModel::commitMaskDraft,
                    onUpdateTransition = viewModel::updateTransition,
                    onCommitClipEffect = viewModel::commitClipEffect,
                    onRemoveClipEffect = viewModel::removeClipEffect,
                    onCommitGlobalEffect = viewModel::commitGlobalEffect,
                    onRemoveGlobalEffect = viewModel::removeGlobalEffect,
                    onPreviewTransitionLoop = viewModel::previewTransitionLoop,
                    onInsertTextOverlay = viewModel::insertTextOverlay,
                    onInsertPipImage = viewModel::insertPipImageOverlay,
                    onAddImageAssetAsPip = viewModel::addImageAssetAsPipOverlay,
                    onUpdateOverlayStyle = viewModel::updateOverlayStyle,
                    onCommitTextStyleDraft = viewModel::commitTextStyleDraft,
                    onUpdateOverlayTransform = viewModel::updateOverlayTransform,
                    onUpdateOverlayTiming = viewModel::updateOverlayTiming,
                    onAddTrack = viewModel::addTrack,
                    onAddClip = viewModel::addClipToTrack,
                    onToggleMute = viewModel::toggleTrackMute,
                    onToggleSolo = viewModel::toggleTrackSolo,
                    onToggleLock = viewModel::toggleTrackLock,
                    onStartVoiceover = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            viewModel.startVoiceoverRecording()
                        } else {
                            recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onStopVoiceover = viewModel::stopAndInsertVoiceover,
                    onCancelVoiceover = viewModel::cancelVoiceoverRecording,
                    onDismissVoiceoverError = viewModel::dismissVoiceoverError,
                    onImportUris = viewModel::importMediaUris,
                    onAddAssetToTimeline = viewModel::addAssetToTimeline,
                    onRemoveMediaAsset = viewModel::removeMediaAsset,
                    onDismissImportResult = viewModel::dismissImportResult,
                    onStartExport = viewModel::startExport,
                    onCancelExport = viewModel::cancelExport,
                    onDismissExportResult = viewModel::dismissExportResult,
                )
            }
        }
    }
}

@Composable
private fun EditorWorkspaceContent(
    state: EditorUiState.Ready,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRenameProject: (String) -> Unit,
    onUpdateFormat: (AspectRatioPreset, FrameRatePreset) -> Unit,
    onTogglePlayPause: () -> Unit,
    onScrubPlayhead: (Long) -> Unit,
    onCommitPlayhead: (Long) -> Unit,
    onToggleSnap: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onSelectClip: (Long?) -> Unit,
    onTrimClip: (clipId: Long, newTrimStartMs: Long, newTrimEndMs: Long) -> Unit,
    onSplitClip: (Long) -> Unit,
    onDuplicateClip: (TimelineClip, Long) -> Unit,
    onDeleteClip: (Long) -> Unit,
    onReorderClip: (clipId: Long, toIndex: Int) -> Unit,
    onSetClipSpeed: (clipId: Long, speed: Float) -> Unit,
    onSetClipGain: (clipId: Long, gain: Float) -> Unit,
    onSetClipFades: (clipId: Long, fadeInMs: Long, fadeOutMs: Long) -> Unit,
    onUpdateClipEffects: (
        clipId: Long,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        shaderPreset: ShaderPreset,
        shaderIntensity: Float,
    ) -> Unit,
    onDraftClipChange: (TimelineClip?) -> Unit,
    onBypassColorChange: (Boolean) -> Unit,
    onClearDraftAndBypass: () -> Unit,
    onCommitSpeedDraft: (TimelineClip) -> Unit,
    onCommitAudioDraft: (TimelineClip) -> Unit,
    onApplyAudioToAll: (TimelineClip) -> Unit,
    onExtractAudio: (Long) -> Unit,
    onCommitColorAdjustDraft: (TimelineClip) -> Unit,
    onToggleKeyframeAtPlayhead: (Long) -> Unit,
    onSetKeyframeEasing: (clipId: Long, property: KeyframeProperty, timeOffsetMs: Long, easing: EasingCurve) -> Unit,
    onCommitMaskDraft: (clipId: Long, mask: ClipMask) -> Unit,
    onUpdateTransition: (
        trackId: Long,
        fromClipId: Long,
        toClipId: Long,
        type: TransitionType,
        durationMs: Long,
        applyToAll: Boolean,
    ) -> Unit,
    onCommitClipEffect: (clipId: Long, effect: EffectSpec) -> Unit,
    onRemoveClipEffect: (clipId: Long, effectId: String) -> Unit,
    onCommitGlobalEffect: (effect: EffectSpec) -> Unit,
    onRemoveGlobalEffect: (effectId: String) -> Unit,
    onPreviewTransitionLoop: (seamTimeMs: Long, durationMs: Long) -> Unit,
    onInsertTextOverlay: (text: String) -> Unit,
    onInsertPipImage: (Uri) -> Unit,
    onAddImageAssetAsPip: (Long) -> Unit,
    onUpdateOverlayStyle: (
        clipId: Long,
        text: String,
        fontFamily: OverlayFontFamily,
        fontSizeSp: Float,
        textColorArgb: Long,
        bgColorArgb: Long,
        bgPillEnabled: Boolean,
    ) -> Unit,
    onCommitTextStyleDraft: (TimelineClip) -> Unit,
    onUpdateOverlayTransform: (clipId: Long, posX: Float, posY: Float, scale: Float, rotationDeg: Float) -> Unit,
    onUpdateOverlayTiming: (clipId: Long, newStartTimeMs: Long, newEndTimeMs: Long) -> Unit,
    onAddTrack: (TrackType) -> Unit,
    onAddClip: (trackId: Long, displayName: String, sourceUri: String, durationMs: Long) -> Unit,
    onToggleMute: (Long) -> Unit,
    onToggleSolo: (Long) -> Unit,
    onToggleLock: (Long) -> Unit,
    onStartVoiceover: () -> Unit,
    onStopVoiceover: () -> Unit,
    onCancelVoiceover: () -> Unit,
    onDismissVoiceoverError: () -> Unit,
    onImportUris: (List<Uri>) -> Unit,
    onAddAssetToTimeline: (Long) -> Unit,
    onRemoveMediaAsset: (Long) -> Unit,
    onDismissImportResult: () -> Unit,
    onStartExport: (ExportResolutionPreset, FrameRatePreset, ExportQualityPreset, ExportCodecPreset) -> Unit,
    onCancelExport: () -> Unit,
    onDismissExportResult: () -> Unit,
) {
    val context = LocalContext.current
    val colors = FrameFlowThemeTokens.colors

    var activeTray by remember { mutableStateOf(EditorToolTray.NONE) }
    var showMediaBin by remember { mutableStateOf(false) }
    var showTextOverlayDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showFullscreenPreview by remember { mutableStateOf(false) }
    var editingTextClip by remember { mutableStateOf<TimelineClip?>(null) }
    var inlineEditingTextClip by remember { mutableStateOf<TimelineClip?>(null) }
    var editingTransition by remember { mutableStateOf<TimelineTransition?>(null) }
    var editingEffectId by remember { mutableStateOf<String?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    data class ExportParamBundle(
        val res: ExportResolutionPreset,
        val fps: FrameRatePreset,
        val quality: ExportQualityPreset,
        val codec: ExportCodecPreset,
    )
    var pendingExportParams by remember { mutableStateOf<ExportParamBundle?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        pendingExportParams?.let { params ->
            pendingExportParams = null
            onStartExport(params.res, params.fps, params.quality, params.codec)
        }
    }

    val pipImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onInsertPipImage(uri)
        }
    }

    val timeline = state.timeline
    val firstVideoTrack = timeline.tracks.firstOrNull { it.type == TrackType.VIDEO }
        ?: timeline.tracks.firstOrNull()

    val selectedTrack = timeline.tracks.firstOrNull { track ->
        track.clips.any { it.id == state.selectedClipId }
    }
    val selectedClip = selectedTrack?.clips?.firstOrNull { it.id == state.selectedClipId }
    val selectedClipOrderIndex = selectedTrack?.clips?.indexOfFirst { it.id == state.selectedClipId } ?: -1

    val activePlayheadClip = remember(timeline.tracks, state.playheadMs) {
        timeline.tracks
            .firstOrNull { it.type == TrackType.VIDEO }
            ?.clips
            ?.firstOrNull { state.playheadMs in it.startTimeMs..it.endTimeMs }
    }

    val adjacentTransition = remember(selectedTrack?.transitions, selectedClip?.id) {
        val id = selectedClip?.id ?: return@remember null
        selectedTrack?.transitions?.firstOrNull { it.fromClipId == id || it.toClipId == id }
    }

    // Collapse clip-specific trays and discard unconfirmed drafts when clip selection clears
    LaunchedEffect(state.selectedClipId) {
        if (state.selectedClipId == null &&
            activeTray != EditorToolTray.AUDIO &&
            activeTray != EditorToolTray.CANVAS &&
            activeTray != EditorToolTray.EFFECTS &&
            activeTray != EditorToolTray.TRANSITIONS
        ) {
            activeTray = EditorToolTray.NONE
            onClearDraftAndBypass()
        }
    }

    LaunchedEffect(activeTray) {
        val isDraftSheet = activeTray == EditorToolTray.SPEED ||
            activeTray == EditorToolTray.VOLUME ||
            activeTray == EditorToolTray.ADJUST ||
            activeTray == EditorToolTray.MASK ||
            activeTray == EditorToolTray.GRAPHS ||
            activeTray == EditorToolTray.TEXT_STYLE
        if (!isDraftSheet) {
            onClearDraftAndBypass()
        }
        if (activeTray != EditorToolTray.TRANSITIONS) {
            editingTransition = null
        }
        if (activeTray != EditorToolTray.EFFECTS) {
            editingEffectId = null
        }
    }

    // Edge-to-edge True Black #000000 flagship vertical NLE layout
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.trueBlack)
            .widthIn(max = 1024.dp),
    ) {
        // 1. Slim Top Bar (48.dp) with status bar inset bleed
        StudioEditorTopBar(
            timeline = timeline,
            exportState = state.exportState,
            onBack = onBack,
            onUndo = onUndo,
            onRedo = onRedo,
            onOpenRenameProject = { showRenameDialog = true },
            onUpdateFormat = onUpdateFormat,
            onOpenExport = { showExportSheet = true },
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars),
        )

        // Subtle voiceover error banner only when active
        state.voiceoverError?.let { errorMsg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = errorMsg,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onDismissVoiceoverError) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // 2. Preview Canvas (Flexible ~52% height proportion)
        val hasKeyframeAtPlayhead = selectedClip != null &&
            selectedClip.keyframes.hasKeyframeNear(
                (state.playheadMs - selectedClip.startTimeMs).coerceAtLeast(0L),
            )
        StudioPreviewCanvasStage(
            timeline = timeline,
            player = state.player,
            hasPlayableComposition = state.hasPlayableComposition,
            videoMode = state.compositionVideoMode,
            playheadMs = state.playheadMs,
            selectedClip = selectedClip,
            selectedClipId = state.selectedClipId,
            activeClip = activePlayheadClip,
            activeTray = activeTray,
            isSelectedTrackLocked = selectedTrack?.isLocked == true,
            hasKeyframeAtPlayhead = hasKeyframeAtPlayhead,
            previewError = state.previewError,
            isComparingOriginal = state.isComparingOriginal,
            onSelectClip = onSelectClip,
            onClearSelection = { onSelectClip(null) },
            onUpdateOverlayTransform = onUpdateOverlayTransform,
            onToggleKeyframe = {
                selectedClip?.let { onToggleKeyframeAtPlayhead(it.id) }
            },
            onToggleGraphs = {
                activeTray = if (activeTray == EditorToolTray.GRAPHS) {
                    EditorToolTray.NONE
                } else {
                    EditorToolTray.GRAPHS
                }
            },
            onMaskLiveChange = { nextMask ->
                selectedClip?.let { onDraftClipChange(it.copy(mask = nextMask)) }
            },
            inlineEditingTextClip = inlineEditingTextClip,
            onDoubleTapText = { clip ->
                if (selectedTrack?.isLocked != true) {
                    inlineEditingTextClip = clip
                }
            },
            onConfirmInlineText = { newText ->
                inlineEditingTextClip?.let { target ->
                    onCommitTextStyleDraft(target.copy(overlayText = newText))
                }
                inlineEditingTextClip = null
            },
            onDismissInlineText = { inlineEditingTextClip = null },
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (activeTray == EditorToolTray.TEXT_STYLE) 0.48f else 0.52f),
        )

        // 3. Transport Control Strip (44.dp)
        StudioTransportStrip(
            playheadMs = state.playheadMs,
            totalDurationMs = timeline.totalDurationMs,
            isPlaying = state.isPlaying,
            snapEnabled = state.snapEnabled,
            onTogglePlayPause = onTogglePlayPause,
            onOpenFullscreen = { showFullscreenPreview = true },
            onToggleSnap = onToggleSnap,
        )

        // 4. Timeline Viewport (~34% height proportion, ~38% when Text Styling half-sheet is active)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (activeTray == EditorToolTray.TEXT_STYLE) 0.38f else 0.34f)
                .background(colors.trueBlack)
                .testTag("timeline_viewport_container"),
        ) {
            ZoomableTimelinePanel(
                timeline = timeline,
                playheadMs = state.playheadMs,
                selectedClipId = state.selectedClipId,
                zoomScale = state.zoomScale,
                snapEnabled = state.snapEnabled,
                isPlaying = state.isPlaying,
                onZoomChange = onZoomChange,
                onScrubPlayhead = onScrubPlayhead,
                onScrubFinished = onCommitPlayhead,
                onSelectClip = onSelectClip,
                onTrimClip = onTrimClip,
                onSelectTransition = { transition ->
                    editingTransition = transition
                    activeTray = EditorToolTray.TRANSITIONS
                },
                onSelectGlobalEffect = { effect ->
                    onCommitPlayhead(effect.startTimeMs)
                    editingEffectId = effect.id
                    activeTray = EditorToolTray.EFFECTS
                },
                onToggleTrackMute = onToggleMute,
                onToggleTrackSolo = onToggleSolo,
                onToggleTrackLock = onToggleLock,
                modifier = Modifier.fillMaxSize(),
            )

            // Inline Obsidian parameter tray anchored right above the 64.dp action rail
            EditorToolInspectorTray(
                activeTray = activeTray,
                timeline = timeline,
                selectedClip = selectedClip,
                isSelectedTrackLocked = selectedTrack?.isLocked == true,
                selectedClipOrderIndex = selectedClipOrderIndex,
                selectedTrackClipCount = selectedTrack?.clips?.size ?: 0,
                adjacentTransition = adjacentTransition,
                hasVideoTrack = firstVideoTrack != null,
                onDismiss = { activeTray = EditorToolTray.NONE },
                onUpdateFormat = onUpdateFormat,
                onStartVoiceover = {
                    activeTray = EditorToolTray.NONE
                    onStartVoiceover()
                },
                onAddTrack = onAddTrack,
                onAddSampleClip = {
                    firstVideoTrack?.let { track ->
                        val idx = track.clips.size + 1
                        onAddClip(
                            track.id,
                            "Shot_$idx.mp4",
                            "content://frameflow/local/shot_$idx",
                            3_500L,
                        )
                    }
                },
                onSetClipSpeed = onSetClipSpeed,
                onSetClipGain = onSetClipGain,
                onSetClipFades = onSetClipFades,
                onReorderClip = onReorderClip,
                onUpdateClipEffects = onUpdateClipEffects,
                onEditOverlayText = { clip ->
                    editingTextClip = clip
                    showTextOverlayDialog = true
                },
                onUpdateOverlayStyle = onUpdateOverlayStyle,
                onResetOverlayTransform = { clipId ->
                    onUpdateOverlayTransform(clipId, 0.5f, 0.5f, 1.0f, 0.0f)
                },
                onUpdateOverlayTiming = onUpdateOverlayTiming,
                onEditTransition = { transition ->
                    editingTransition = transition
                    activeTray = EditorToolTray.TRANSITIONS
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            // Flagship contextual bottom sheets occupying only the bottom ~35% timeline area
            // so the live video preview remains 100% visible above them.
            val activeSheetClip = selectedClip
            val activeSeamTransition = editingTransition
            val isGlobalCapableSheet = activeTray == EditorToolTray.EFFECTS ||
                (activeTray == EditorToolTray.TRANSITIONS && activeSeamTransition != null)
            val isSheetVisible = isGlobalCapableSheet || (
                activeSheetClip != null && (
                    activeTray == EditorToolTray.SPEED ||
                        activeTray == EditorToolTray.VOLUME ||
                        activeTray == EditorToolTray.ADJUST ||
                        activeTray == EditorToolTray.MASK ||
                        activeTray == EditorToolTray.GRAPHS ||
                        activeTray == EditorToolTray.TEXT_STYLE
                    )
                )

            androidx.compose.animation.AnimatedVisibility(
                visible = isSheetVisible,
                enter = slideInVertically(animationSpec = tween(220), initialOffsetY = { it }) +
                    fadeIn(animationSpec = tween(180)),
                exit = slideOutVertically(animationSpec = tween(180), targetOffsetY = { it }) +
                    fadeOut(animationSpec = tween(140)),
                modifier = Modifier.fillMaxSize(),
            ) {
                val sheetEnabled = selectedTrack?.isLocked != true
                when (activeTray) {
                    EditorToolTray.EFFECTS -> {
                        EffectsSheet(
                            selectedClip = activeSheetClip,
                            globalEffects = timeline.globalEffects,
                            playheadMs = state.playheadMs,
                            totalDurationMs = timeline.totalDurationMs,
                            enabled = sheetEnabled || activeSheetClip == null,
                            initialEffectId = editingEffectId,
                            onApplyEffect = { isGlobal, spec ->
                                if (isGlobal) {
                                    onCommitGlobalEffect(spec)
                                } else if (activeSheetClip != null) {
                                    onCommitClipEffect(activeSheetClip.id, spec)
                                }
                            },
                            onRemoveEffect = { isGlobal, effectId ->
                                if (isGlobal) {
                                    onRemoveGlobalEffect(effectId)
                                } else if (activeSheetClip != null) {
                                    onRemoveClipEffect(activeSheetClip.id, effectId)
                                }
                            },
                            onDismiss = {
                                editingEffectId = null
                                activeTray = EditorToolTray.NONE
                            },
                        )
                    }

                    EditorToolTray.TRANSITIONS -> {
                        if (activeSeamTransition != null) {
                            val ownerTrack = timeline.tracks.firstOrNull { it.id == activeSeamTransition.trackId }
                            val fromClip = ownerTrack?.clips?.firstOrNull { it.id == activeSeamTransition.fromClipId }
                            val seamTimeMs = fromClip?.endTimeMs ?: state.playheadMs
                            val seamCount = ownerTrack?.clips?.size?.minus(1)?.coerceAtLeast(1) ?: 1
                            TransitionsSheet(
                                transition = activeSeamTransition,
                                seamTimeMs = seamTimeMs,
                                seamCount = seamCount,
                                enabled = ownerTrack?.isLocked != true,
                                onApplyTransition = { type, durationMs, applyToAll ->
                                    onUpdateTransition(
                                        activeSeamTransition.trackId,
                                        activeSeamTransition.fromClipId,
                                        activeSeamTransition.toClipId,
                                        type,
                                        durationMs,
                                        applyToAll,
                                    )
                                },
                                onPreviewSeamLoop = onPreviewTransitionLoop,
                                onDismiss = {
                                    editingTransition = null
                                    activeTray = EditorToolTray.NONE
                                },
                            )
                        }
                    }

                    EditorToolTray.SPEED -> {
                        if (activeSheetClip != null) {
                            SpeedSheet(
                                clip = activeSheetClip,
                                enabled = sheetEnabled,
                                onDraftChange = onDraftClipChange,
                                onConfirm = { updated ->
                                    onCommitSpeedDraft(updated)
                                    activeTray = EditorToolTray.NONE
                                },
                            )
                        }
                    }

                    EditorToolTray.VOLUME -> {
                        if (activeSheetClip != null) {
                            AudioSheet(
                                clip = activeSheetClip,
                                ownerTrackType = selectedTrack?.type,
                                enabled = sheetEnabled,
                                onDraftChange = onDraftClipChange,
                                onConfirm = { updated ->
                                    onCommitAudioDraft(updated)
                                    activeTray = EditorToolTray.NONE
                                },
                                onApplyToAll = { updated ->
                                    onApplyAudioToAll(updated)
                                    activeTray = EditorToolTray.NONE
                                },
                                onExtractAudio = { clipId ->
                                    onExtractAudio(clipId)
                                    activeTray = EditorToolTray.NONE
                                },
                            )
                        }
                    }

                    EditorToolTray.ADJUST -> {
                        if (activeSheetClip != null) {
                            ColorAdjustSheet(
                                clip = activeSheetClip,
                                enabled = sheetEnabled,
                                isComparing = state.isComparingOriginal,
                                onDraftChange = onDraftClipChange,
                                onCompareChange = onBypassColorChange,
                                onConfirm = { updated ->
                                    onCommitColorAdjustDraft(updated)
                                    activeTray = EditorToolTray.NONE
                                },
                            )
                        }
                    }

                    EditorToolTray.MASK -> {
                        if (activeSheetClip != null) {
                            MaskSheet(
                                clip = activeSheetClip,
                                enabled = sheetEnabled,
                                onDraftChange = onDraftClipChange,
                                onConfirm = { mask ->
                                    onCommitMaskDraft(activeSheetClip.id, mask)
                                    activeTray = EditorToolTray.NONE
                                },
                            )
                        }
                    }

                    EditorToolTray.GRAPHS -> {
                        if (activeSheetClip != null) {
                            KeyframeGraphSheet(
                                clip = activeSheetClip,
                                playheadMs = state.playheadMs,
                                enabled = sheetEnabled,
                                onDraftChange = onDraftClipChange,
                                onConfirm = { prop, offsetMs, easing ->
                                    onSetKeyframeEasing(activeSheetClip.id, prop, offsetMs, easing)
                                    activeTray = EditorToolTray.NONE
                                },
                            )
                        }
                    }

                    EditorToolTray.TEXT_STYLE -> {
                        if (activeSheetClip != null) {
                            TextStyleSheet(
                                clip = activeSheetClip,
                                enabled = sheetEnabled,
                                onDraftChange = onDraftClipChange,
                                onConfirm = { updated ->
                                    onCommitTextStyleDraft(updated)
                                    activeTray = EditorToolTray.NONE
                                },
                            )
                        }
                    }

                    EditorToolTray.NONE -> Unit
                    else -> Unit
                }
            }
        }

        // 5. Contextual Bottom Action Rail (64.dp) with animated Default <-> Selected switch
        EditorContextualActionRail(
            selectedClip = selectedClip,
            isSelectedTrackLocked = selectedTrack?.isLocked == true,
            playheadMs = state.playheadMs,
            activeTray = activeTray,
            isRecordingVoiceover = state.isRecordingVoiceover,
            recordingDurationMs = state.recordingDurationMs,
            recordingAmplitude = state.recordingAmplitude,
            onOpenMediaBin = {
                activeTray = EditorToolTray.NONE
                showMediaBin = true
            },
            onOpenAddText = {
                activeTray = EditorToolTray.NONE
                editingTextClip = null
                showTextOverlayDialog = true
            },
            onPickPipOverlay = {
                activeTray = EditorToolTray.NONE
                pipImagePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onToggleTray = { tray ->
                activeTray = if (activeTray == tray) EditorToolTray.NONE else tray
            },
            onSelectAndOpenTray = { tray ->
                val targetClip = selectedClip
                    ?: activePlayheadClip
                    ?: firstVideoTrack?.clips?.firstOrNull()
                if (targetClip != null) {
                    onSelectClip(targetClip.id)
                }
                activeTray = if (activeTray == tray) EditorToolTray.NONE else tray
            },
            onDeselectClip = {
                activeTray = EditorToolTray.NONE
                onSelectClip(null)
            },
            onSplitClip = onSplitClip,
            onDuplicateClip = { clip ->
                val trackId = selectedTrack?.id ?: firstVideoTrack?.id
                if (trackId != null) {
                    onDuplicateClip(clip, trackId)
                }
            },
            onDeleteClip = { clipId ->
                activeTray = EditorToolTray.NONE
                onDeleteClip(clipId)
            },
            onStopVoiceover = onStopVoiceover,
            onCancelVoiceover = onCancelVoiceover,
        )
    }

    // Fullscreen Preview Modal
    FullscreenPreviewOverlay(
        visible = showFullscreenPreview,
        timeline = timeline,
        player = state.player,
        hasPlayableComposition = state.hasPlayableComposition,
        videoMode = state.compositionVideoMode,
        playheadMs = state.playheadMs,
        totalDurationMs = timeline.totalDurationMs,
        isPlaying = state.isPlaying,
        selectedClipId = state.selectedClipId,
        onSelectClip = onSelectClip,
        onUpdateOverlayTransform = onUpdateOverlayTransform,
        onTogglePlayPause = onTogglePlayPause,
        onDismiss = { showFullscreenPreview = false },
    )

    if (showMediaBin) {
        MediaBinBottomSheet(
            assets = state.mediaBin,
            isImporting = state.isImportingMedia,
            lastImportResult = state.lastImportResult,
            onImportUris = onImportUris,
            onAddAssetToTimeline = { asset ->
                onAddAssetToTimeline(asset.id)
                showMediaBin = false
            },
            onAddAssetAsPipOverlay = { asset ->
                onAddImageAssetAsPip(asset.id)
                showMediaBin = false
            },
            onRemoveAsset = { asset -> onRemoveMediaAsset(asset.id) },
            onDismissImportSummary = onDismissImportResult,
            onDismiss = { showMediaBin = false },
        )
    }

    if (showRenameDialog) {
        RenameProjectDialog(
            project = timeline.project,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newTitle ->
                onRenameProject(newTitle)
                showRenameDialog = false
            },
        )
    }

    if (showTextOverlayDialog) {
        OverlayTextEditorDialog(
            initialText = editingTextClip?.overlayText ?: "Caption",
            isEditingExisting = editingTextClip != null,
            onConfirm = { newText ->
                val target = editingTextClip
                if (target != null) {
                    onUpdateOverlayStyle(
                        target.id,
                        newText,
                        target.overlayFontFamily,
                        target.overlayFontSizeSp,
                        target.overlayTextColorArgb,
                        target.overlayBgColorArgb,
                        target.overlayBgPillEnabled,
                    )
                } else {
                    onInsertTextOverlay(newText)
                }
                showTextOverlayDialog = false
                editingTextClip = null
            },
            onDismiss = {
                showTextOverlayDialog = false
                editingTextClip = null
            },
        )
    }

    // Transitions now dock directly in the Obsidian bottom half-sheet so live preview remains visible above.

    if (showExportSheet) {
        ExportSheet(
            timeline = timeline,
            hasPlayableComposition = state.hasPlayableComposition,
            capabilities = state.exportCapabilities,
            exportState = state.exportState,
            onStartExport = { res, fps, quality, codec ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val hasPostNotif = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasPostNotif) {
                        pendingExportParams = ExportParamBundle(res, fps, quality, codec)
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onStartExport(res, fps, quality, codec)
                    }
                } else {
                    onStartExport(res, fps, quality, codec)
                }
            },
            onCancelExport = onCancelExport,
            onDismissResult = onDismissExportResult,
            onDismissSheet = { showExportSheet = false },
        )
    }
}

/**
 * Centered aspect-ratio locked preview stage on true OLED black with subtle 1.dp outer frame,
 * rounded 8.dp corners, and direct gesture overlay with cyan center snap guides.
 */
@OptIn(UnstableApi::class)
@Composable
private fun StudioPreviewCanvasStage(
    timeline: TimelineState,
    player: Player?,
    hasPlayableComposition: Boolean,
    videoMode: CompositionVideoMode,
    playheadMs: Long,
    selectedClip: TimelineClip?,
    selectedClipId: Long?,
    activeClip: TimelineClip?,
    activeTray: EditorToolTray,
    isSelectedTrackLocked: Boolean,
    hasKeyframeAtPlayhead: Boolean,
    previewError: String?,
    isComparingOriginal: Boolean = false,
    onSelectClip: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onUpdateOverlayTransform: (clipId: Long, posX: Float, posY: Float, scale: Float, rotationDeg: Float) -> Unit,
    onToggleKeyframe: () -> Unit,
    onToggleGraphs: () -> Unit,
    onMaskLiveChange: (ClipMask) -> Unit,
    inlineEditingTextClip: TimelineClip? = null,
    onDoubleTapText: (TimelineClip) -> Unit = {},
    onConfirmInlineText: (String) -> Unit = {},
    onDismissInlineText: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val showVideoSurface = player != null &&
        hasPlayableComposition &&
        videoMode != CompositionVideoMode.AUDIO_ONLY

    BoxWithConstraints(
        modifier = modifier
            .background(colors.trueBlack)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClearSelection() })
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val targetRatio = timeline.project.aspectRatio.aspectFloat.coerceAtLeast(0.2f)
        val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else targetRatio
        val frameShape = RoundedCornerShape(8.dp)

        val frameModifier = if (targetRatio > containerRatio) {
            Modifier
                .fillMaxWidth()
                .aspectRatio(targetRatio)
        } else {
            Modifier
                .height(maxHeight)
                .aspectRatio(targetRatio)
        }

        Box(
            modifier = frameModifier
                .clip(frameShape)
                .background(colors.obsidian)
                .border(width = 1.dp, color = colors.hairlineStrong, shape = frameShape)
                .testTag("preview_canvas_frame"),
            contentAlignment = Alignment.Center,
        ) {
            when {
                showVideoSurface -> {
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { ctx ->
                            android.view.SurfaceView(ctx).apply {
                                holder.addCallback(object : android.view.SurfaceHolder.Callback {
                                    override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                                        player?.setVideoSurface(holder.surface)
                                    }
                                    override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {
                                        player?.setVideoSurface(holder.surface)
                                    }
                                    override fun surfaceDestroyed(holder: android.view.SurfaceHolder) {
                                        player?.setVideoSurface(null)
                                    }
                                })
                            }
                        },
                        update = { view ->
                            player?.setVideoSurface(view.holder.surface)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("composition_player_surface"),
                    )
                }

                videoMode == CompositionVideoMode.AUDIO_ONLY && hasPlayableComposition -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .padding(14.dp)
                            .testTag("audio_only_stage"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = stringResource(R.string.editor_audio_only_stage),
                            tint = colors.audioAccent,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = stringResource(R.string.editor_audio_only_stage),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = formatPreciseTimecode(playheadMs),
                            style = StudioTextStyles.BadgeMetric,
                            color = colors.audioAccent,
                        )
                    }
                }

                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Videocam,
                            contentDescription = null,
                            tint = colors.textTertiary,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = activeClip?.displayName ?: timeline.project.aspectRatio.ratioLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formatPreciseTimecode(playheadMs),
                            style = StudioTextStyles.BadgeMetric,
                            color = colors.cyan,
                        )
                    }
                }
            }

            OverlayPreviewLayer(
                timeline = timeline,
                playheadMs = playheadMs,
                selectedClipId = selectedClipId,
                renderNativeOverlaysOnVideo = showVideoSurface,
                forceComposePreviewClipId = if (activeTray == EditorToolTray.TEXT_STYLE) selectedClipId else null,
                onSelectClip = onSelectClip,
                onDoubleTapText = onDoubleTapText,
                onCommitTransform = onUpdateOverlayTransform,
                modifier = Modifier.fillMaxSize(),
            )

            inlineEditingTextClip?.let { editing ->
                InlineTextOverlayEditor(
                    initialText = editing.overlayText.ifBlank { "Caption" },
                    onConfirm = onConfirmInlineText,
                    onDismiss = onDismissInlineText,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (activeTray == EditorToolTray.MASK && selectedClip != null && selectedClip.mask.isActive && !isSelectedTrackLocked) {
                MaskPreviewHandlesLayer(
                    mask = selectedClip.mask,
                    onMaskChange = onMaskLiveChange,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (isComparingOriginal) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.glassScrim)
                        .border(0.75.dp, colors.cyan, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("preview_original_badge"),
                ) {
                    Text(
                        text = stringResource(R.string.adjust_original_badge),
                        style = StudioTextStyles.BadgeMetric,
                        color = colors.cyan,
                    )
                }
            }
        }

        // Compact floating Keyframe toggle (◇+ / ◆-) + Graphs pill anchored at bottom-right of preview stage
        if (selectedClip != null) {
            val graphsActive = activeTray == EditorToolTray.GRAPHS
            val kfCd = stringResource(
                if (hasKeyframeAtPlayhead) R.string.cd_remove_keyframe else R.string.cd_add_keyframe,
            )
            val graphsCd = stringResource(R.string.cd_open_graphs)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .graphicsLayer { alpha = if (isSelectedTrackLocked) 0.35f else 1f }
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (graphsActive) colors.cyan.copy(alpha = 0.16f) else colors.glassScrim)
                        .border(
                            width = 0.75.dp,
                            color = if (graphsActive) colors.cyan else colors.glassBorder,
                            shape = RoundedCornerShape(999.dp),
                        )
                        .clickable(
                            enabled = !isSelectedTrackLocked,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = colors.cyan.copy(alpha = 0.25f)),
                            role = Role.Button,
                            onClick = onToggleGraphs,
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .semantics { contentDescription = graphsCd }
                        .testTag("open_graphs_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ShowChart,
                            contentDescription = null,
                            tint = if (graphsActive) colors.cyan else colors.textPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.action_graphs),
                            style = StudioTextStyles.BadgeMetric,
                            color = if (graphsActive) colors.cyan else colors.textPrimary,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .graphicsLayer { alpha = if (isSelectedTrackLocked) 0.35f else 1f }
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (hasKeyframeAtPlayhead) colors.cyan.copy(alpha = 0.20f) else colors.glassScrim)
                        .border(
                            width = if (hasKeyframeAtPlayhead) 1.dp else 0.75.dp,
                            color = if (hasKeyframeAtPlayhead) colors.cyan else colors.glassBorder,
                            shape = RoundedCornerShape(999.dp),
                        )
                        .clickable(
                            enabled = !isSelectedTrackLocked,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = colors.cyan.copy(alpha = 0.28f)),
                            role = Role.Button,
                            onClick = onToggleKeyframe,
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .semantics { contentDescription = kfCd }
                        .testTag("toggle_keyframe_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .graphicsLayer { rotationZ = 45f }
                                .then(
                                    if (hasKeyframeAtPlayhead) {
                                        Modifier.background(colors.cyan)
                                    } else {
                                        Modifier.border(1.3.dp, colors.textPrimary)
                                    },
                                ),
                        )
                        Icon(
                            imageVector = if (hasKeyframeAtPlayhead) Icons.Rounded.Remove else Icons.Rounded.Add,
                            contentDescription = null,
                            tint = if (hasKeyframeAtPlayhead) colors.cyan else colors.textPrimary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }

        if (previewError != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = previewError,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun OverlayTextEditorDialog(
    initialText: String,
    isEditingExisting: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    var textValue by remember(initialText) { mutableStateOf(initialText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.obsidian,
        title = {
            Text(
                text = stringResource(
                    if (isEditingExisting) R.string.overlay_edit_text_title else R.string.overlay_add_text_title,
                ),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
        },
        text = {
            OutlinedTextField(
                value = textValue,
                onValueChange = { textValue = it },
                placeholder = { Text(stringResource(R.string.overlay_text_hint)) },
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.cyan,
                    unfocusedBorderColor = colors.hairlineStrong,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.cyan,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("overlay_text_input"),
            )
        },
        confirmButton = {
            StudioActionPill(
                onClick = { onConfirm(textValue.trim().ifEmpty { "Caption" }) },
                minHeight = 38.dp,
                modifier = Modifier.testTag("confirm_overlay_text_button"),
            ) {
                Text(
                    text = stringResource(if (isEditingExisting) R.string.action_save else R.string.action_add_to_timeline),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun TransitionPickerDialog(
    transition: TimelineTransition,
    onApply: (TransitionType, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    var selectedType by remember(transition) { mutableStateOf(transition.type) }
    var selectedDurationMs by remember(transition) {
        mutableLongStateOf(
            if (transition.durationMs > 0L) transition.durationMs else 400L,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.obsidian,
        modifier = Modifier.testTag("transition_picker_dialog"),
        title = {
            Text(
                text = stringResource(R.string.transition_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TransitionType.entries.forEach { type ->
                        StudioSelectChip(
                            label = type.label,
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            modifier = Modifier.testTag("transition_type_${type.name}"),
                        )
                    }
                }

                if (selectedType != TransitionType.CUT) {
                    Text(
                        text = stringResource(R.string.transition_duration_label),
                        style = StudioTextStyles.SectionHeader,
                        color = colors.textSecondary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TimelineReducer.TRANSITION_DURATION_PRESETS_MS.forEach { durationMs ->
                            StudioSelectChip(
                                label = "${durationMs / 1000f}s",
                                selected = selectedDurationMs == durationMs,
                                onClick = { selectedDurationMs = durationMs },
                                modifier = Modifier.testTag("transition_duration_$durationMs"),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            StudioActionPill(
                onClick = {
                    val effectiveDuration = if (selectedType == TransitionType.CUT) 0L else selectedDurationMs
                    onApply(selectedType, effectiveDuration)
                },
                minHeight = 38.dp,
                modifier = Modifier.testTag("confirm_transition_button"),
            ) {
                Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelMedium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
            }
        },
    )
}
