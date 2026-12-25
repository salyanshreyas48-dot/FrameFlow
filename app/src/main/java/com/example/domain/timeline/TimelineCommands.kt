package com.example.domain.timeline

import com.example.domain.model.ClipKind
import com.example.domain.model.ClipMask
import com.example.domain.model.EasingCurve
import com.example.domain.model.EffectSpec
import com.example.domain.model.KeyframeEvaluator
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.ShaderPreset
import com.example.domain.model.SpeedCurveCodec
import com.example.domain.model.SpeedCurvePreset
import com.example.domain.model.TextStyleSpec
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineState
import com.example.domain.model.TimelineTrack
import com.example.domain.model.TimelineTransition
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType
import kotlin.math.roundToLong

sealed interface TimelineCommand {
    data class AddTrack(val type: TrackType) : TimelineCommand
    data class ToggleTrackMute(val trackId: Long) : TimelineCommand
    data class ToggleTrackSolo(val trackId: Long) : TimelineCommand
    data class ToggleTrackLock(val trackId: Long) : TimelineCommand

    data class AppendClip(
        val trackId: Long,
        val displayName: String,
        val sourceUri: String,
        val sourceDurationMs: Long,
    ) : TimelineCommand

    data class InsertClipAtPlayhead(
        val trackId: Long? = null,
        val targetTrackType: TrackType,
        val displayName: String,
        val sourceUri: String,
        val sourceDurationMs: Long,
        val playheadMs: Long,
    ) : TimelineCommand

    data class InsertTextOverlay(
        val trackId: Long? = null,
        val text: String,
        val fontFamily: OverlayFontFamily = OverlayFontFamily.DISPLAY,
        val fontSizeSp: Float = 28f,
        val textColorArgb: Long = 0xFFF1F5F9L,
        val bgColorArgb: Long = 0xCC0D1219L,
        val bgPillEnabled: Boolean = true,
        val playheadMs: Long,
        val durationMs: Long = 3_000L,
    ) : TimelineCommand

    data class InsertPipImageOverlay(
        val trackId: Long? = null,
        val displayName: String,
        val sourceUri: String,
        val playheadMs: Long,
        val durationMs: Long = 3_000L,
    ) : TimelineCommand

    data class UpdateOverlayStyle(
        val clipId: Long,
        val text: String,
        val fontFamily: OverlayFontFamily,
        val fontSizeSp: Float,
        val textColorArgb: Long,
        val bgColorArgb: Long,
        val bgPillEnabled: Boolean,
    ) : TimelineCommand

    data class UpdateTextClipProStyle(
        val clipId: Long,
        val text: String,
        val fontFamily: OverlayFontFamily,
        val fontSizeSp: Float,
        val textColorArgb: Long,
        val bgColorArgb: Long,
        val bgPillEnabled: Boolean,
        val textStyle: TextStyleSpec,
    ) : TimelineCommand

    data class UpdateOverlayTransform(
        val clipId: Long,
        val posX: Float,
        val posY: Float,
        val scale: Float,
        val rotationDeg: Float,
        val playheadMs: Long? = null,
    ) : TimelineCommand

    data class UpdateOverlayTiming(
        val clipId: Long,
        val newStartTimeMs: Long,
        val newEndTimeMs: Long,
    ) : TimelineCommand

    data class TrimClip(
        val clipId: Long,
        val newTrimStartMs: Long,
        val newTrimEndMs: Long,
    ) : TimelineCommand

    data class SplitClipAtPlayhead(
        val clipId: Long,
        val playheadMs: Long,
    ) : TimelineCommand

    data class DeleteClip(val clipId: Long) : TimelineCommand

    data class ReorderClip(
        val clipId: Long,
        val toIndex: Int,
    ) : TimelineCommand

    data class SetClipSpeed(
        val clipId: Long,
        val speed: Float,
        val keepPitch: Boolean? = null,
        val speedCurvePreset: SpeedCurvePreset? = null,
        val speedCurvePoints: String? = null,
    ) : TimelineCommand

    data class SetClipGain(
        val clipId: Long,
        val gain: Float,
    ) : TimelineCommand

    data class SetClipFades(
        val clipId: Long,
        val fadeInMs: Long,
        val fadeOutMs: Long,
    ) : TimelineCommand

    data class UpdateClipAudio(
        val clipId: Long,
        val volume: Float,
        val fadeInMs: Long,
        val fadeOutMs: Long,
        val isMuted: Boolean,
        val playheadMs: Long? = null,
    ) : TimelineCommand

    data class ApplyAudioToAllClips(
        val volume: Float,
        val fadeInMs: Long,
        val fadeOutMs: Long,
        val isMuted: Boolean,
    ) : TimelineCommand

    data class ExtractAudioFromClip(
        val clipId: Long,
    ) : TimelineCommand

    data class UpdateClipEffects(
        val clipId: Long,
        val brightness: Float,
        val contrast: Float,
        val saturation: Float,
        val shaderPreset: ShaderPreset,
        val shaderIntensity: Float,
    ) : TimelineCommand

    data class UpdateClipColorAdjust(
        val clipId: Long,
        val exposure: Float,
        val brightness: Float,
        val contrast: Float,
        val saturation: Float,
        val highlights: Float,
        val shadows: Float,
        val temperature: Float,
        val tint: Float,
        val sharpness: Float,
        val vignette: Float,
        val shaderPreset: ShaderPreset? = null,
        val shaderIntensity: Float? = null,
    ) : TimelineCommand

    data class UpdateTransition(
        val trackId: Long,
        val fromClipId: Long,
        val toClipId: Long,
        val type: TransitionType,
        val durationMs: Long,
        val applyToAll: Boolean = false,
    ) : TimelineCommand

    data class AddOrUpdateClipEffect(
        val clipId: Long,
        val effect: EffectSpec,
    ) : TimelineCommand

    data class RemoveClipEffect(
        val clipId: Long,
        val effectId: String,
    ) : TimelineCommand

    data class AddOrUpdateGlobalEffect(
        val effect: EffectSpec,
    ) : TimelineCommand

    data class RemoveGlobalEffect(
        val effectId: String,
    ) : TimelineCommand

    data class ToggleKeyframeAtPlayhead(
        val clipId: Long,
        val playheadMs: Long,
    ) : TimelineCommand

    data class UpsertKeyframe(
        val clipId: Long,
        val property: KeyframeProperty,
        val timeOffsetMs: Long,
        val value: Float,
        val easing: EasingCurve? = null,
    ) : TimelineCommand

    data class SetKeyframeEasing(
        val clipId: Long,
        val property: KeyframeProperty,
        val timeOffsetMs: Long,
        val easing: EasingCurve,
    ) : TimelineCommand

    data class RemoveKeyframeAt(
        val clipId: Long,
        val timeOffsetMs: Long,
    ) : TimelineCommand

    data class UpdateClipMask(
        val clipId: Long,
        val mask: ClipMask,
    ) : TimelineCommand
}

data class TimelineReductionResult(
    val tracks: List<TimelineTrack>,
    val actionLabel: String,
    val mutated: Boolean,
    val preferredSelectedClipId: Long? = null,
    val globalEffects: List<EffectSpec>? = null,
)

object TimelineReducer {

    const val MIN_CLIP_DURATION_MS = 250L
    const val DEFAULT_OVERLAY_DURATION_MS = 3_000L
    const val DEFAULT_OVERLAY_SOURCE_DURATION_MS = 60_000L
    val SPEED_PRESETS = listOf(0.5f, 1.0f, 1.5f, 2.0f)
    val GAIN_PRESETS = listOf(0.0f, 0.5f, 1.0f, 1.5f, 2.0f)
    val FADE_PRESETS_MS = listOf(0L, 300L, 500L, 1_000L)
    val TRANSITION_DURATION_PRESETS_MS = listOf(250L, 400L, 750L, 1_000L)
    val OVERLAY_TEXT_COLOR_PRESETS = listOf(
        0xFFF1F5F9L,
        0xFF00E5FFL,
        0xFFFACC15L,
        0xFFFF5A79L,
        0xFF05070AL,
    )
    val OVERLAY_BG_COLOR_PRESETS = listOf(
        0xCC0D1219L,
        0xCC00E5FFL,
        0xCCF1F5F9L,
        0xCCFF5A79L,
        0xCC1E293BL,
    )

    fun reduce(state: TimelineState, command: TimelineCommand): TimelineReductionResult {
        return when (command) {
            is TimelineCommand.AddTrack -> reduceAddTrack(state, command)
            is TimelineCommand.ToggleTrackMute -> reduceToggleMute(state, command)
            is TimelineCommand.ToggleTrackSolo -> reduceToggleSolo(state, command)
            is TimelineCommand.ToggleTrackLock -> reduceToggleLock(state, command)
            is TimelineCommand.AppendClip -> reduceAppendClip(state, command)
            is TimelineCommand.InsertClipAtPlayhead -> reduceInsertClipAtPlayhead(state, command)
            is TimelineCommand.InsertTextOverlay -> reduceInsertTextOverlay(state, command)
            is TimelineCommand.InsertPipImageOverlay -> reduceInsertPipImageOverlay(state, command)
            is TimelineCommand.UpdateOverlayStyle -> reduceUpdateOverlayStyle(state, command)
            is TimelineCommand.UpdateTextClipProStyle -> reduceUpdateTextClipProStyle(state, command)
            is TimelineCommand.UpdateOverlayTransform -> reduceUpdateOverlayTransform(state, command)
            is TimelineCommand.UpdateOverlayTiming -> reduceUpdateOverlayTiming(state, command)
            is TimelineCommand.TrimClip -> reduceTrimClip(state, command)
            is TimelineCommand.SplitClipAtPlayhead -> reduceSplitClip(state, command)
            is TimelineCommand.DeleteClip -> reduceDeleteClip(state, command)
            is TimelineCommand.ReorderClip -> reduceReorderClip(state, command)
            is TimelineCommand.SetClipSpeed -> reduceSetSpeed(state, command)
            is TimelineCommand.SetClipGain -> reduceSetGain(state, command)
            is TimelineCommand.SetClipFades -> reduceSetFades(state, command)
            is TimelineCommand.UpdateClipAudio -> reduceUpdateClipAudio(state, command)
            is TimelineCommand.ApplyAudioToAllClips -> reduceApplyAudioToAll(state, command)
            is TimelineCommand.ExtractAudioFromClip -> reduceExtractAudioFromClip(state, command)
            is TimelineCommand.UpdateClipEffects -> reduceUpdateClipEffects(state, command)
            is TimelineCommand.UpdateClipColorAdjust -> reduceUpdateClipColorAdjust(state, command)
            is TimelineCommand.UpdateTransition -> reduceUpdateTransition(state, command)
            is TimelineCommand.AddOrUpdateClipEffect -> reduceAddOrUpdateClipEffect(state, command)
            is TimelineCommand.RemoveClipEffect -> reduceRemoveClipEffect(state, command)
            is TimelineCommand.AddOrUpdateGlobalEffect -> reduceAddOrUpdateGlobalEffect(state, command)
            is TimelineCommand.RemoveGlobalEffect -> reduceRemoveGlobalEffect(state, command)
            is TimelineCommand.ToggleKeyframeAtPlayhead -> reduceToggleKeyframeAtPlayhead(state, command)
            is TimelineCommand.UpsertKeyframe -> reduceUpsertKeyframe(state, command)
            is TimelineCommand.SetKeyframeEasing -> reduceSetKeyframeEasing(state, command)
            is TimelineCommand.RemoveKeyframeAt -> reduceRemoveKeyframeAt(state, command)
            is TimelineCommand.UpdateClipMask -> reduceUpdateClipMask(state, command)
        }
    }

    private fun reduceAddTrack(
        state: TimelineState,
        command: TimelineCommand.AddTrack,
    ): TimelineReductionResult {
        val newTrack = createNewTrack(state, command.type)
        return TimelineReductionResult(
            tracks = state.tracks + newTrack,
            actionLabel = "Added track ${newTrack.label}",
            mutated = true,
        )
    }

    private fun createNewTrack(state: TimelineState, type: TrackType): TimelineTrack {
        val nextOrder = (state.tracks.maxOfOrNull { it.orderIndex } ?: -1) + 1
        val typeCount = state.tracks.count { it.type == type } + 1
        val prefix = when (type) {
            TrackType.VIDEO -> "V"
            TrackType.AUDIO -> "A"
            TrackType.OVERLAY -> "FX"
        }
        val label = "$prefix$typeCount"
        val tempTrackId = -(nextOrder.toLong() + 1L)
        return TimelineTrack(
            id = tempTrackId,
            projectId = state.project.id,
            type = type,
            label = label,
            orderIndex = nextOrder,
            isMuted = false,
            isLocked = false,
            isHidden = false,
            clips = emptyList(),
            transitions = emptyList(),
            isSolo = false,
        )
    }

    private fun reduceToggleMute(
        state: TimelineState,
        command: TimelineCommand.ToggleTrackMute,
    ): TimelineReductionResult {
        val target = state.tracks.firstOrNull { it.id == command.trackId }
            ?: return noOp(state)
        val updated = state.tracks.map { track ->
            if (track.id == command.trackId) track.copy(isMuted = !track.isMuted) else track
        }
        return TimelineReductionResult(
            tracks = updated,
            actionLabel = "Toggled mute on ${target.label}",
            mutated = true,
        )
    }

    private fun reduceToggleSolo(
        state: TimelineState,
        command: TimelineCommand.ToggleTrackSolo,
    ): TimelineReductionResult {
        val target = state.tracks.firstOrNull { it.id == command.trackId }
            ?: return noOp(state)
        val updated = state.tracks.map { track ->
            if (track.id == command.trackId) track.copy(isSolo = !track.isSolo) else track
        }
        return TimelineReductionResult(
            tracks = updated,
            actionLabel = "Toggled solo on ${target.label}",
            mutated = true,
        )
    }

    private fun reduceToggleLock(
        state: TimelineState,
        command: TimelineCommand.ToggleTrackLock,
    ): TimelineReductionResult {
        val target = state.tracks.firstOrNull { it.id == command.trackId }
            ?: return noOp(state)
        val updated = state.tracks.map { track ->
            if (track.id == command.trackId) track.copy(isLocked = !track.isLocked) else track
        }
        return TimelineReductionResult(
            tracks = updated,
            actionLabel = "Toggled lock on ${target.label}",
            mutated = true,
        )
    }

    private fun reduceAppendClip(
        state: TimelineState,
        command: TimelineCommand.AppendClip,
    ): TimelineReductionResult {
        val track = state.tracks.firstOrNull { it.id == command.trackId }
            ?: return noOp(state)
        if (track.isLocked) return noOp(state)

        val safeSourceDuration = command.sourceDurationMs.coerceAtLeast(MIN_CLIP_DURATION_MS)
        val ordered = track.clips.sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
        val startMs = ordered.lastOrNull()?.endTimeMs ?: 0L
        val nextOrder = ordered.size
        val tempClipId = -(System.nanoTime() and 0x7FFFFFFFL).coerceAtLeast(1L)

        val newClip = TimelineClip(
            id = tempClipId,
            projectId = state.project.id,
            trackId = track.id,
            sourceUri = command.sourceUri,
            displayName = command.displayName,
            startTimeMs = startMs,
            durationMs = safeSourceDuration,
            sourceDurationMs = safeSourceDuration,
            trimStartMs = 0L,
            trimEndMs = safeSourceDuration,
            speed = 1.0f,
            volume = 1.0f,
            orderIndex = nextOrder,
            fadeInMs = 0L,
            fadeOutMs = 0L,
        )

        val updatedClips = ordered + newClip
        val updatedTrack = reflowTrack(track, updatedClips)
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == track.id) updatedTrack else it },
            actionLabel = "Added ${command.displayName}",
            mutated = true,
            preferredSelectedClipId = tempClipId,
        )
    }

    private fun reduceInsertClipAtPlayhead(
        state: TimelineState,
        command: TimelineCommand.InsertClipAtPlayhead,
    ): TimelineReductionResult {
        val safeSourceDuration = command.sourceDurationMs.coerceAtLeast(MIN_CLIP_DURATION_MS)
        val targetStartMs = command.playheadMs.coerceAtLeast(0L)
        val targetEndMs = targetStartMs + safeSourceDuration

        val candidateFromId = command.trackId?.let { id ->
            state.tracks.firstOrNull { it.id == id && it.type == command.targetTrackType && !it.isLocked }
        }
        val candidateOpenTrack = state.tracks
            .filter { it.type == command.targetTrackType && !it.isLocked }
            .firstOrNull { track ->
                track.clips.none { existing ->
                    existing.startTimeMs < targetEndMs && existing.endTimeMs > targetStartMs
                }
            }

        var workingTracks = state.tracks
        val destinationTrack = candidateFromId
            ?: candidateOpenTrack
            ?: createNewTrack(state, command.targetTrackType).also { created ->
                workingTracks = workingTracks + created
            }

        val tempClipId = -(System.nanoTime() and 0x7FFFFFFFL).coerceAtLeast(1L)
        val ordered = destinationTrack.clips.sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
        val resolvedStartMs = if (destinationTrack.type == TrackType.VIDEO) {
            ordered.lastOrNull()?.endTimeMs ?: 0L
        } else {
            targetStartMs
        }

        val newClip = TimelineClip(
            id = tempClipId,
            projectId = state.project.id,
            trackId = destinationTrack.id,
            sourceUri = command.sourceUri,
            displayName = command.displayName,
            startTimeMs = resolvedStartMs,
            durationMs = safeSourceDuration,
            sourceDurationMs = safeSourceDuration,
            trimStartMs = 0L,
            trimEndMs = safeSourceDuration,
            speed = 1.0f,
            volume = 1.0f,
            orderIndex = ordered.size,
            fadeInMs = 0L,
            fadeOutMs = 0L,
        )

        val updatedClips = (ordered + newClip).sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
        val updatedTrack = reflowTrack(destinationTrack, updatedClips)

        return TimelineReductionResult(
            tracks = workingTracks.map { if (it.id == destinationTrack.id) updatedTrack else it },
            actionLabel = "Inserted ${command.displayName}",
            mutated = true,
            preferredSelectedClipId = tempClipId,
        )
    }

    private fun resolveOverlayDestinationTrack(
        state: TimelineState,
        preferredTrackId: Long?,
        targetStartMs: Long,
        targetEndMs: Long,
    ): Pair<List<TimelineTrack>, TimelineTrack> {
        val candidateFromId = preferredTrackId?.let { id ->
            state.tracks.firstOrNull { track ->
                track.id == id &&
                    track.type == TrackType.OVERLAY &&
                    !track.isLocked &&
                    track.clips.none { existing ->
                        existing.startTimeMs < targetEndMs && existing.endTimeMs > targetStartMs
                    }
            }
        }
        val candidateOpenTrack = state.tracks
            .filter { it.type == TrackType.OVERLAY && !it.isLocked }
            .firstOrNull { track ->
                track.clips.none { existing ->
                    existing.startTimeMs < targetEndMs && existing.endTimeMs > targetStartMs
                }
            }

        var workingTracks = state.tracks
        val destinationTrack = candidateFromId
            ?: candidateOpenTrack
            ?: createNewTrack(state, TrackType.OVERLAY).also { created ->
                workingTracks = workingTracks + created
            }
        return workingTracks to destinationTrack
    }

    private fun reduceInsertTextOverlay(
        state: TimelineState,
        command: TimelineCommand.InsertTextOverlay,
    ): TimelineReductionResult {
        val cleanText = command.text.trim().ifEmpty { "Caption" }
        val durationMs = command.durationMs.coerceIn(MIN_CLIP_DURATION_MS, DEFAULT_OVERLAY_SOURCE_DURATION_MS)
        val startMs = command.playheadMs.coerceAtLeast(0L)
        val endMs = startMs + durationMs

        val (workingTracks, destinationTrack) = resolveOverlayDestinationTrack(
            state = state,
            preferredTrackId = command.trackId,
            targetStartMs = startMs,
            targetEndMs = endMs,
        )

        val tempClipId = -(System.nanoTime() and 0x7FFFFFFFL).coerceAtLeast(1L)
        val ordered = destinationTrack.clips.sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
        val displayTitle = cleanText.lineSequence().firstOrNull().orEmpty().take(24).ifEmpty { "Caption" }

        val newClip = TimelineClip(
            id = tempClipId,
            projectId = state.project.id,
            trackId = destinationTrack.id,
            sourceUri = "overlay://text/$tempClipId",
            displayName = displayTitle,
            startTimeMs = startMs,
            durationMs = durationMs,
            sourceDurationMs = DEFAULT_OVERLAY_SOURCE_DURATION_MS,
            trimStartMs = 0L,
            trimEndMs = durationMs,
            speed = 1.0f,
            volume = 0.0f,
            orderIndex = ordered.size,
            fadeInMs = 0L,
            fadeOutMs = 0L,
            clipKind = ClipKind.TEXT_OVERLAY,
            overlayText = cleanText,
            overlayFontFamily = command.fontFamily,
            overlayFontSizeSp = command.fontSizeSp.coerceIn(14f, 64f),
            overlayTextColorArgb = command.textColorArgb,
            overlayBgColorArgb = command.bgColorArgb,
            overlayBgPillEnabled = command.bgPillEnabled,
            overlayPosX = 0.5f,
            overlayPosY = 0.5f,
            overlayScale = 1.0f,
            overlayRotationDeg = 0.0f,
        )

        val updatedClips = (ordered + newClip).sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
        val updatedTrack = reflowTrack(destinationTrack, updatedClips)
        return TimelineReductionResult(
            tracks = workingTracks.map { if (it.id == destinationTrack.id) updatedTrack else it },
            actionLabel = "Added text overlay",
            mutated = true,
            preferredSelectedClipId = tempClipId,
        )
    }

    private fun reduceInsertPipImageOverlay(
        state: TimelineState,
        command: TimelineCommand.InsertPipImageOverlay,
    ): TimelineReductionResult {
        if (command.sourceUri.isBlank()) return noOp(state)
        val durationMs = command.durationMs.coerceIn(MIN_CLIP_DURATION_MS, DEFAULT_OVERLAY_SOURCE_DURATION_MS)
        val startMs = command.playheadMs.coerceAtLeast(0L)
        val endMs = startMs + durationMs

        val (workingTracks, destinationTrack) = resolveOverlayDestinationTrack(
            state = state,
            preferredTrackId = command.trackId,
            targetStartMs = startMs,
            targetEndMs = endMs,
        )

        val tempClipId = -(System.nanoTime() and 0x7FFFFFFFL).coerceAtLeast(1L)
        val ordered = destinationTrack.clips.sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))

        val newClip = TimelineClip(
            id = tempClipId,
            projectId = state.project.id,
            trackId = destinationTrack.id,
            sourceUri = command.sourceUri,
            displayName = command.displayName.ifBlank { "PiP Image" },
            startTimeMs = startMs,
            durationMs = durationMs,
            sourceDurationMs = DEFAULT_OVERLAY_SOURCE_DURATION_MS,
            trimStartMs = 0L,
            trimEndMs = durationMs,
            speed = 1.0f,
            volume = 0.0f,
            orderIndex = ordered.size,
            fadeInMs = 0L,
            fadeOutMs = 0L,
            clipKind = ClipKind.PIP_IMAGE_OVERLAY,
            overlayText = "",
            overlayFontFamily = OverlayFontFamily.DISPLAY,
            overlayFontSizeSp = 28f,
            overlayTextColorArgb = 0xFFF1F5F9L,
            overlayBgColorArgb = 0xCC0D1219L,
            overlayBgPillEnabled = false,
            overlayPosX = 0.5f,
            overlayPosY = 0.5f,
            overlayScale = 1.0f,
            overlayRotationDeg = 0.0f,
        )

        val updatedClips = (ordered + newClip).sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
        val updatedTrack = reflowTrack(destinationTrack, updatedClips)
        return TimelineReductionResult(
            tracks = workingTracks.map { if (it.id == destinationTrack.id) updatedTrack else it },
            actionLabel = "Added PiP ${newClip.displayName}",
            mutated = true,
            preferredSelectedClipId = tempClipId,
        )
    }

    private fun reduceUpdateOverlayStyle(
        state: TimelineState,
        command: TimelineCommand.UpdateOverlayStyle,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        if (targetClip.clipKind != ClipKind.TEXT_OVERLAY) return noOp(state)

        val cleanText = command.text.trim().ifEmpty { "Caption" }
        val safeFontSize = command.fontSizeSp.coerceIn(14f, 64f)
        if (targetClip.overlayText == cleanText &&
            targetClip.overlayFontFamily == command.fontFamily &&
            targetClip.overlayFontSizeSp == safeFontSize &&
            targetClip.overlayTextColorArgb == command.textColorArgb &&
            targetClip.overlayBgColorArgb == command.bgColorArgb &&
            targetClip.overlayBgPillEnabled == command.bgPillEnabled
        ) {
            return noOp(state)
        }

        val updatedDisplayName = cleanText.lineSequence().firstOrNull().orEmpty().take(24).ifEmpty { "Caption" }
        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) {
                    clip.copy(
                        displayName = updatedDisplayName,
                        overlayText = cleanText,
                        overlayFontFamily = command.fontFamily,
                        overlayFontSizeSp = safeFontSize,
                        overlayTextColorArgb = command.textColorArgb,
                        overlayBgColorArgb = command.bgColorArgb,
                        overlayBgPillEnabled = command.bgPillEnabled,
                    )
                } else {
                    clip
                }
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Styled caption $updatedDisplayName",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceUpdateTextClipProStyle(
        state: TimelineState,
        command: TimelineCommand.UpdateTextClipProStyle,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        if (targetClip.clipKind != ClipKind.TEXT_OVERLAY) return noOp(state)

        val cleanText = command.text.trim().ifEmpty { "Caption" }
        val safeFontSize = command.fontSizeSp.coerceIn(14f, 64f)
        val cleanStyle = command.textStyle.copy(
            fontWeight = command.textStyle.fontWeight.coerceIn(300, 900),
            letterSpacingEm = command.textStyle.letterSpacingEm.coerceIn(-0.1f, 0.45f),
            lineHeightMultiplier = command.textStyle.lineHeightMultiplier.coerceIn(0.8f, 2.2f),
            strokeWidthDp = command.textStyle.strokeWidthDp.coerceIn(0.2f, 12f),
            pillOpacity = command.textStyle.pillOpacity.coerceIn(0f, 1f),
            pillCornerRadiusDp = command.textStyle.pillCornerRadiusDp.coerceIn(0f, 48f),
            pillPaddingHDp = command.textStyle.pillPaddingHDp.coerceIn(0f, 48f),
            pillPaddingVDp = command.textStyle.pillPaddingVDp.coerceIn(0f, 36f),
            shadowOffsetXDp = command.textStyle.shadowOffsetXDp.coerceIn(-30f, 30f),
            shadowOffsetYDp = command.textStyle.shadowOffsetYDp.coerceIn(-30f, 30f),
            shadowBlurDp = command.textStyle.shadowBlurDp.coerceIn(0f, 32f),
            shadowOpacity = command.textStyle.shadowOpacity.coerceIn(0f, 1f),
            glowIntensity = command.textStyle.glowIntensity.coerceIn(0f, 1f),
            glowBlurDp = command.textStyle.glowBlurDp.coerceIn(0f, 36f),
            animationInDurationMs = command.textStyle.animationInDurationMs.coerceIn(100L, 4000L),
            animationOutDurationMs = command.textStyle.animationOutDurationMs.coerceIn(100L, 4000L),
            animationLoopDurationMs = command.textStyle.animationLoopDurationMs.coerceIn(250L, 5000L),
        )
        if (targetClip.overlayText == cleanText &&
            targetClip.overlayFontFamily == command.fontFamily &&
            targetClip.overlayFontSizeSp == safeFontSize &&
            targetClip.overlayTextColorArgb == command.textColorArgb &&
            targetClip.overlayBgColorArgb == command.bgColorArgb &&
            targetClip.overlayBgPillEnabled == command.bgPillEnabled &&
            targetClip.textStyle == cleanStyle
        ) {
            return noOp(state)
        }

        val updatedDisplayName = cleanText.lineSequence().firstOrNull().orEmpty().take(24).ifEmpty { "Caption" }
        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) {
                    clip.copy(
                        displayName = updatedDisplayName,
                        overlayText = cleanText,
                        overlayFontFamily = command.fontFamily,
                        overlayFontSizeSp = safeFontSize,
                        overlayTextColorArgb = command.textColorArgb,
                        overlayBgColorArgb = command.bgColorArgb,
                        overlayBgPillEnabled = command.bgPillEnabled,
                        textStyle = cleanStyle,
                    )
                } else {
                    clip
                }
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Styled text $updatedDisplayName",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceUpdateOverlayTransform(
        state: TimelineState,
        command: TimelineCommand.UpdateOverlayTransform,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        if (!targetClip.isVisualOverlay) return noOp(state)

        val clampedX = command.posX.coerceIn(0.02f, 0.98f)
        val clampedY = command.posY.coerceIn(0.02f, 0.98f)
        val clampedScale = command.scale.coerceIn(0.25f, 3.0f)
        val normalizedRotation = normalizeDegrees(command.rotationDeg)
        val shouldAutoKeyframe = command.playheadMs != null && targetClip.keyframes.hasAnyKeyframe
        val offsetMs = command.playheadMs?.let { (it - targetClip.startTimeMs).coerceIn(0L, targetClip.durationMs) } ?: 0L

        if (!shouldAutoKeyframe &&
            targetClip.overlayPosX == clampedX &&
            targetClip.overlayPosY == clampedY &&
            targetClip.overlayScale == clampedScale &&
            targetClip.overlayRotationDeg == normalizedRotation
        ) {
            return noOp(state)
        }

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) {
                    val nextKeyframes = if (shouldAutoKeyframe) {
                        clip.keyframes.copy(
                            positionX = clip.keyframes.positionX.upsert(offsetMs, clampedX),
                            positionY = clip.keyframes.positionY.upsert(offsetMs, clampedY),
                            scale = clip.keyframes.scale.upsert(offsetMs, clampedScale),
                            rotation = clip.keyframes.rotation.upsert(offsetMs, normalizedRotation),
                        )
                    } else {
                        clip.keyframes
                    }
                    clip.copy(
                        overlayPosX = clampedX,
                        overlayPosY = clampedY,
                        overlayScale = clampedScale,
                        overlayRotationDeg = normalizedRotation,
                        keyframes = nextKeyframes,
                    )
                } else {
                    clip
                }
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = if (shouldAutoKeyframe) "Keyframed ${targetClip.displayName}" else "Transformed ${targetClip.displayName}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceUpdateOverlayTiming(
        state: TimelineState,
        command: TimelineCommand.UpdateOverlayTiming,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        if (!targetClip.isVisualOverlay) return noOp(state)

        val safeStart = command.newStartTimeMs.coerceAtLeast(0L)
        val safeEnd = command.newEndTimeMs.coerceAtLeast(safeStart + MIN_CLIP_DURATION_MS)
        val newDuration = (safeEnd - safeStart).coerceIn(MIN_CLIP_DURATION_MS, DEFAULT_OVERLAY_SOURCE_DURATION_MS)

        if (safeStart == targetClip.startTimeMs && newDuration == targetClip.durationMs) {
            return noOp(state)
        }

        val updatedClips = ownerTrack.clips
            .map { clip ->
                if (clip.id == command.clipId) {
                    clip.copy(
                        startTimeMs = safeStart,
                        durationMs = newDuration,
                        sourceDurationMs = maxOf(clip.sourceDurationMs, newDuration, DEFAULT_OVERLAY_SOURCE_DURATION_MS),
                        trimStartMs = 0L,
                        trimEndMs = newDuration,
                    )
                } else {
                    clip
                }
            }
            .sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))

        val reflowedTrack = reflowTrack(ownerTrack, updatedClips)
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) reflowedTrack else it },
            actionLabel = "Retimed ${targetClip.displayName}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun normalizeDegrees(degrees: Float): Float {
        var wrapped = degrees % 360f
        if (wrapped > 180f) wrapped -= 360f
        if (wrapped < -180f) wrapped += 360f
        return wrapped
    }

    private fun reduceTrimClip(
        state: TimelineState,
        command: TimelineCommand.TrimClip,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val maxSource = targetClip.sourceDurationMs.coerceAtLeast(targetClip.trimEndMs)
        val minSourceSpan = (MIN_CLIP_DURATION_MS * targetClip.speed).roundToLong()
            .coerceAtLeast(100L)
            .coerceAtMost(maxSource)

        val clampedStart = command.newTrimStartMs.coerceIn(0L, (maxSource - minSourceSpan).coerceAtLeast(0L))
        val clampedEnd = command.newTrimEndMs.coerceIn(clampedStart + minSourceSpan, maxSource)

        if (clampedStart == targetClip.trimStartMs && clampedEnd == targetClip.trimEndMs) {
            return noOp(state)
        }

        val newTimelineDuration = ((clampedEnd - clampedStart) / targetClip.speed)
            .roundToLong()
            .coerceAtLeast(MIN_CLIP_DURATION_MS)
        val (clampedFadeIn, clampedFadeOut) = clampFades(
            fadeInMs = targetClip.fadeInMs,
            fadeOutMs = targetClip.fadeOutMs,
            durationMs = newTimelineDuration,
        )
        val trimStartDeltaMs = ((clampedStart - targetClip.trimStartMs) / targetClip.speed).roundToLong()
        val adjustedStartTimeMs = if (targetClip.isVisualOverlay) {
            (targetClip.startTimeMs + trimStartDeltaMs).coerceAtLeast(0L)
        } else {
            targetClip.startTimeMs
        }

        val updatedClips = ownerTrack.clips.map { clip ->
            if (clip.id == command.clipId) {
                clip.copy(
                    startTimeMs = adjustedStartTimeMs,
                    trimStartMs = clampedStart,
                    trimEndMs = clampedEnd,
                    durationMs = newTimelineDuration,
                    fadeInMs = clampedFadeIn,
                    fadeOutMs = clampedFadeOut,
                )
            } else {
                clip
            }
        }
        val reflowedTrack = reflowTrack(ownerTrack, updatedClips)
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) reflowedTrack else it },
            actionLabel = "Trimmed ${targetClip.displayName}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceSplitClip(
        state: TimelineState,
        command: TimelineCommand.SplitClipAtPlayhead,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val ordered = ownerTrack.clips.sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
        val targetIndex = ordered.indexOfFirst { it.id == command.clipId }
        if (targetIndex < 0) return noOp(state)

        val clip = ordered[targetIndex]
        val minSplitStart = clip.startTimeMs + MIN_CLIP_DURATION_MS
        val maxSplitEnd = clip.endTimeMs - MIN_CLIP_DURATION_MS
        if (command.playheadMs !in minSplitStart..maxSplitEnd) {
            return noOp(state)
        }

        val leftTimelineMs = command.playheadMs - clip.startTimeMs
        val rightTimelineMs = clip.endTimeMs - command.playheadMs
        val splitSourceDelta = (leftTimelineMs * clip.speed).roundToLong()
        val splitSourcePoint = (clip.trimStartMs + splitSourceDelta)
            .coerceIn(clip.trimStartMs + 100L, clip.trimEndMs - 100L)

        val (leftFadeIn, leftFadeOut) = clampFades(clip.fadeInMs, 0L, leftTimelineMs)
        val (rightFadeIn, rightFadeOut) = clampFades(0L, clip.fadeOutMs, rightTimelineMs)

        val leftClip = clip.copy(
            trimEndMs = splitSourcePoint,
            durationMs = leftTimelineMs,
            fadeInMs = leftFadeIn,
            fadeOutMs = leftFadeOut,
        )
        val rightClipId = -(System.nanoTime() and 0x7FFFFFFFL).coerceAtLeast(2L)
        val rightClip = clip.copy(
            id = rightClipId,
            displayName = "${clip.displayName} (B)",
            startTimeMs = command.playheadMs,
            trimStartMs = splitSourcePoint,
            durationMs = rightTimelineMs,
            fadeInMs = rightFadeIn,
            fadeOutMs = rightFadeOut,
        )

        val updatedClips = buildList {
            ordered.forEachIndexed { idx, item ->
                if (idx == targetIndex) {
                    add(leftClip)
                    add(rightClip)
                } else {
                    add(item)
                }
            }
        }
        val reflowedTrack = reflowTrack(ownerTrack, updatedClips)
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) reflowedTrack else it },
            actionLabel = "Split ${clip.displayName}",
            mutated = true,
            preferredSelectedClipId = rightClipId,
        )
    }

    private fun reduceDeleteClip(
        state: TimelineState,
        command: TimelineCommand.DeleteClip,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val remaining = ownerTrack.clips.filterNot { it.id == command.clipId }
        val reflowedTrack = reflowTrack(ownerTrack, remaining)
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) reflowedTrack else it },
            actionLabel = "Deleted ${targetClip.displayName}",
            mutated = true,
            preferredSelectedClipId = reflowedTrack.clips.firstOrNull()?.id,
        )
    }

    private fun reduceReorderClip(
        state: TimelineState,
        command: TimelineCommand.ReorderClip,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val ordered = ownerTrack.clips
            .sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
            .toMutableList()
        val fromIndex = ordered.indexOfFirst { it.id == command.clipId }
        if (fromIndex < 0) return noOp(state)

        val clampedTo = command.toIndex.coerceIn(0, ordered.lastIndex)
        if (fromIndex == clampedTo) return noOp(state)

        val moved = ordered.removeAt(fromIndex)
        ordered.add(clampedTo, moved)

        // When reordering clips, pack sequentially for the moved neighborhood so orderIndex maps to time.
        var cursorMs = 0L
        val repacked = ordered.mapIndexed { idx, clip ->
            val updated = clip.copy(startTimeMs = cursorMs, orderIndex = idx)
            cursorMs += updated.durationMs
            updated
        }

        val reflowedTrack = reflowTrack(ownerTrack, repacked)
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) reflowedTrack else it },
            actionLabel = "Reordered ${moved.displayName}",
            mutated = true,
            preferredSelectedClipId = moved.id,
        )
    }

    private fun reduceSetSpeed(
        state: TimelineState,
        command: TimelineCommand.SetClipSpeed,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val safeSpeed = command.speed.coerceIn(0.1f, 10.0f)
        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val resolvedKeepPitch = command.keepPitch ?: targetClip.keepPitch
        val resolvedCurvePreset = command.speedCurvePreset ?: targetClip.speedCurvePreset
        val resolvedCurvePoints = command.speedCurvePoints ?: targetClip.speedCurvePoints

        val effectiveAvgSpeed = if (resolvedCurvePreset != SpeedCurvePreset.NONE && resolvedCurvePoints.isNotBlank()) {
            val pts = SpeedCurveCodec.decode(resolvedCurvePoints)
            (pts.map { it.speed }.average().toFloat()).coerceIn(0.2f, 5.0f)
        } else {
            safeSpeed
        }

        if (targetClip.speed == safeSpeed &&
            targetClip.keepPitch == resolvedKeepPitch &&
            targetClip.speedCurvePreset == resolvedCurvePreset &&
            targetClip.speedCurvePoints == resolvedCurvePoints
        ) {
            return noOp(state)
        }

        val sourceSpan = (targetClip.trimEndMs - targetClip.trimStartMs).coerceAtLeast(100L)
        val newTimelineDuration = (sourceSpan / effectiveAvgSpeed)
            .roundToLong()
            .coerceAtLeast(MIN_CLIP_DURATION_MS)
        val (clampedFadeIn, clampedFadeOut) = clampFades(
            fadeInMs = targetClip.fadeInMs,
            fadeOutMs = targetClip.fadeOutMs,
            durationMs = newTimelineDuration,
        )

        val updatedClips = ownerTrack.clips.map { clip ->
            if (clip.id == command.clipId) {
                clip.copy(
                    speed = safeSpeed,
                    keepPitch = resolvedKeepPitch,
                    speedCurvePreset = resolvedCurvePreset,
                    speedCurvePoints = resolvedCurvePoints,
                    durationMs = newTimelineDuration,
                    fadeInMs = clampedFadeIn,
                    fadeOutMs = clampedFadeOut,
                )
            } else {
                clip
            }
        }
        val reflowedTrack = reflowTrack(ownerTrack, updatedClips)
        val label = if (resolvedCurvePreset != SpeedCurvePreset.NONE) {
            "Speed curve ${resolvedCurvePreset.label} on ${targetClip.displayName}"
        } else {
            "Speed ${"%.1f".format(java.util.Locale.US, safeSpeed)}x on ${targetClip.displayName}"
        }
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) reflowedTrack else it },
            actionLabel = label,
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceSetGain(
        state: TimelineState,
        command: TimelineCommand.SetClipGain,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val clampedGain = command.gain.coerceIn(0.0f, 2.0f)
        if (targetClip.volume == clampedGain) return noOp(state)

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) clip.copy(volume = clampedGain) else clip
            },
        )
        val pct = (clampedGain * 100f).roundToIntCompat()
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Gain $pct% on ${targetClip.displayName}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceSetFades(
        state: TimelineState,
        command: TimelineCommand.SetClipFades,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val (clampedIn, clampedOut) = clampFades(
            fadeInMs = command.fadeInMs,
            fadeOutMs = command.fadeOutMs,
            durationMs = targetClip.durationMs,
        )
        if (clampedIn == targetClip.fadeInMs && clampedOut == targetClip.fadeOutMs) {
            return noOp(state)
        }

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) {
                    clip.copy(fadeInMs = clampedIn, fadeOutMs = clampedOut)
                } else {
                    clip
                }
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Fades ${clampedIn}ms/${clampedOut}ms on ${targetClip.displayName}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceUpdateClipEffects(
        state: TimelineState,
        command: TimelineCommand.UpdateClipEffects,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val clampedBrightness = command.brightness.coerceIn(-0.6f, 0.6f)
        val clampedContrast = command.contrast.coerceIn(-0.6f, 0.6f)
        val clampedSaturation = command.saturation.coerceIn(-100f, 100f)
        val clampedIntensity = command.shaderIntensity.coerceIn(0.0f, 1.0f)

        if (targetClip.brightness == clampedBrightness &&
            targetClip.contrast == clampedContrast &&
            targetClip.saturation == clampedSaturation &&
            targetClip.shaderPreset == command.shaderPreset &&
            targetClip.shaderIntensity == clampedIntensity
        ) {
            return noOp(state)
        }

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) {
                    clip.copy(
                        brightness = clampedBrightness,
                        contrast = clampedContrast,
                        saturation = clampedSaturation,
                        shaderPreset = command.shaderPreset,
                        shaderIntensity = clampedIntensity,
                    )
                } else {
                    clip
                }
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Updated FX on ${targetClip.displayName}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceUpdateClipAudio(
        state: TimelineState,
        command: TimelineCommand.UpdateClipAudio,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val clampedVolume = command.volume.coerceIn(0f, 2f)
        val (clampedIn, clampedOut) = clampFades(
            fadeInMs = command.fadeInMs.coerceIn(0L, 5_000L),
            fadeOutMs = command.fadeOutMs.coerceIn(0L, 5_000L),
            durationMs = targetClip.durationMs,
        )

        val shouldAutoKeyframeVol = command.playheadMs != null && targetClip.keyframes.volume.isNotEmpty
        val offsetMs = command.playheadMs?.let { (it - targetClip.startTimeMs).coerceIn(0L, targetClip.durationMs) } ?: 0L

        if (!shouldAutoKeyframeVol &&
            targetClip.volume == clampedVolume &&
            targetClip.fadeInMs == clampedIn &&
            targetClip.fadeOutMs == clampedOut &&
            targetClip.isMuted == command.isMuted
        ) {
            return noOp(state)
        }

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) {
                    val nextKeyframes = if (shouldAutoKeyframeVol) {
                        val effectiveVol = if (command.isMuted) 0f else clampedVolume
                        clip.keyframes.copy(volume = clip.keyframes.volume.upsert(offsetMs, effectiveVol))
                    } else {
                        clip.keyframes
                    }
                    clip.copy(
                        volume = clampedVolume,
                        fadeInMs = clampedIn,
                        fadeOutMs = clampedOut,
                        isMuted = command.isMuted,
                        keyframes = nextKeyframes,
                    )
                } else {
                    clip
                }
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Updated audio on ${targetClip.displayName}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceApplyAudioToAll(
        state: TimelineState,
        command: TimelineCommand.ApplyAudioToAllClips,
    ): TimelineReductionResult {
        val clampedVolume = command.volume.coerceIn(0f, 2f)
        var anyChanged = false

        val updatedTracks = state.tracks.map { track ->
            if (track.isLocked) return@map track
            val updatedClips = track.clips.map { clip ->
                if (clip.isVisualOverlay) return@map clip
                val (clampedIn, clampedOut) = clampFades(
                    fadeInMs = command.fadeInMs.coerceIn(0L, 5_000L),
                    fadeOutMs = command.fadeOutMs.coerceIn(0L, 5_000L),
                    durationMs = clip.durationMs,
                )
                if (clip.volume != clampedVolume ||
                    clip.fadeInMs != clampedIn ||
                    clip.fadeOutMs != clampedOut ||
                    clip.isMuted != command.isMuted
                ) {
                    anyChanged = true
                    clip.copy(
                        volume = clampedVolume,
                        fadeInMs = clampedIn,
                        fadeOutMs = clampedOut,
                        isMuted = command.isMuted,
                    )
                } else {
                    clip
                }
            }
            track.copy(clips = updatedClips)
        }

        if (!anyChanged) return noOp(state)
        return TimelineReductionResult(
            tracks = updatedTracks,
            actionLabel = "Applied audio settings to all clips",
            mutated = true,
        )
    }

    private fun reduceExtractAudioFromClip(
        state: TimelineState,
        command: TimelineCommand.ExtractAudioFromClip,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked || ownerTrack.type != TrackType.VIDEO) return noOp(state)

        val sourceClip = ownerTrack.clips.first { it.id == command.clipId }
        if (sourceClip.clipKind != ClipKind.MEDIA) return noOp(state)

        val targetStartMs = sourceClip.startTimeMs
        val targetEndMs = sourceClip.endTimeMs
        val openAudioTrack = state.tracks
            .filter { it.type == TrackType.AUDIO && !it.isLocked }
            .firstOrNull { track ->
                track.clips.none { existing ->
                    existing.startTimeMs < targetEndMs && existing.endTimeMs > targetStartMs
                }
            }

        var workingTracks = state.tracks
        val destinationTrack = openAudioTrack ?: createNewTrack(state, TrackType.AUDIO).also { created ->
            workingTracks = workingTracks + created
        }

        val extractedClipId = -(System.nanoTime() and 0x7FFFFFFFL).coerceAtLeast(3L)
        val extractedAudioClip = sourceClip.copy(
            id = extractedClipId,
            trackId = destinationTrack.id,
            displayName = "${sourceClip.displayName} Audio",
            isMuted = false,
            volume = sourceClip.volume.coerceIn(0f, 2f),
            fadeInMs = sourceClip.fadeInMs,
            fadeOutMs = sourceClip.fadeOutMs,
            brightness = 0f,
            contrast = 0f,
            saturation = 0f,
            shaderPreset = ShaderPreset.NONE,
            exposure = 0f,
            highlights = 0f,
            shadows = 0f,
            temperature = 0f,
            tint = 0f,
            sharpness = 0f,
            vignette = 0f,
            orderIndex = destinationTrack.clips.size,
        )

        val updatedOwnerTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == sourceClip.id) clip.copy(isMuted = true) else clip
            },
        )
        val updatedAudioClips = (destinationTrack.clips + extractedAudioClip)
            .sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
        val updatedAudioTrack = reflowTrack(destinationTrack, updatedAudioClips)

        val nextTracks = workingTracks.map { track ->
            when (track.id) {
                ownerTrack.id -> updatedOwnerTrack
                destinationTrack.id -> updatedAudioTrack
                else -> track
            }
        }
        return TimelineReductionResult(
            tracks = nextTracks,
            actionLabel = "Extracted audio from ${sourceClip.displayName}",
            mutated = true,
            preferredSelectedClipId = extractedClipId,
        )
    }

    private fun reduceUpdateClipColorAdjust(
        state: TimelineState,
        command: TimelineCommand.UpdateClipColorAdjust,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val clampedExposure = command.exposure.coerceIn(-100f, 100f)
        val clampedBrightness = command.brightness.coerceIn(-0.6f, 0.6f)
        val clampedContrast = command.contrast.coerceIn(-0.6f, 0.6f)
        val clampedSaturation = command.saturation.coerceIn(-100f, 100f)
        val clampedHighlights = command.highlights.coerceIn(-100f, 100f)
        val clampedShadows = command.shadows.coerceIn(-100f, 100f)
        val clampedTemp = command.temperature.coerceIn(-100f, 100f)
        val clampedTint = command.tint.coerceIn(-100f, 100f)
        val clampedSharpness = command.sharpness.coerceIn(-100f, 100f)
        val clampedVignette = command.vignette.coerceIn(-100f, 100f)
        val resolvedPreset = command.shaderPreset ?: targetClip.shaderPreset
        val resolvedIntensity = (command.shaderIntensity ?: targetClip.shaderIntensity).coerceIn(0f, 1f)

        if (targetClip.exposure == clampedExposure &&
            targetClip.brightness == clampedBrightness &&
            targetClip.contrast == clampedContrast &&
            targetClip.saturation == clampedSaturation &&
            targetClip.highlights == clampedHighlights &&
            targetClip.shadows == clampedShadows &&
            targetClip.temperature == clampedTemp &&
            targetClip.tint == clampedTint &&
            targetClip.sharpness == clampedSharpness &&
            targetClip.vignette == clampedVignette &&
            targetClip.shaderPreset == resolvedPreset &&
            targetClip.shaderIntensity == resolvedIntensity
        ) {
            return noOp(state)
        }

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) {
                    clip.copy(
                        exposure = clampedExposure,
                        brightness = clampedBrightness,
                        contrast = clampedContrast,
                        saturation = clampedSaturation,
                        highlights = clampedHighlights,
                        shadows = clampedShadows,
                        temperature = clampedTemp,
                        tint = clampedTint,
                        sharpness = clampedSharpness,
                        vignette = clampedVignette,
                        shaderPreset = resolvedPreset,
                        shaderIntensity = resolvedIntensity,
                    )
                } else {
                    clip
                }
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Adjusted color on ${targetClip.displayName}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceUpdateTransition(
        state: TimelineState,
        command: TimelineCommand.UpdateTransition,
    ): TimelineReductionResult {
        val targetTrack = state.tracks.firstOrNull { it.id == command.trackId } ?: return noOp(state)
        if (targetTrack.isLocked) return noOp(state)

        val orderedClips = targetTrack.clips.sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))
        val pairs = orderedClips.zipWithNext()
        if (pairs.isEmpty()) return noOp(state)

        val safeDuration = if (command.type == TransitionType.CUT) {
            0L
        } else {
            command.durationMs.coerceIn(100L, 2_000L)
        }

        if (command.applyToAll) {
            val existingByPair = targetTrack.transitions.associateBy { it.fromClipId to it.toClipId }
            val nextTransitions = pairs.map { (a, b) ->
                val existing = existingByPair[a.id to b.id]
                TimelineTransition(
                    id = existing?.id ?: 0L,
                    projectId = targetTrack.projectId,
                    trackId = targetTrack.id,
                    fromClipId = a.id,
                    toClipId = b.id,
                    type = command.type,
                    durationMs = safeDuration,
                )
            }
            if (nextTransitions == targetTrack.transitions) return noOp(state)
            val updatedTrack = targetTrack.copy(transitions = nextTransitions)
            return TimelineReductionResult(
                tracks = state.tracks.map { if (it.id == targetTrack.id) updatedTrack else it },
                actionLabel = "Applied ${command.type.label} to all seams",
                mutated = true,
            )
        }

        val pairExists = pairs.any { (a, b) ->
            a.id == command.fromClipId && b.id == command.toClipId
        }
        if (!pairExists) return noOp(state)

        val existing = targetTrack.transitions.firstOrNull {
            it.fromClipId == command.fromClipId && it.toClipId == command.toClipId
        }
        if (existing != null && existing.type == command.type && existing.durationMs == safeDuration) {
            return noOp(state)
        }

        val newTransition = TimelineTransition(
            id = existing?.id ?: 0L,
            projectId = targetTrack.projectId,
            trackId = targetTrack.id,
            fromClipId = command.fromClipId,
            toClipId = command.toClipId,
            type = command.type,
            durationMs = safeDuration,
        )

        val updatedTransitions = targetTrack.transitions
            .filterNot { it.fromClipId == command.fromClipId && it.toClipId == command.toClipId } + newTransition

        val updatedTrack = targetTrack.copy(transitions = updatedTransitions)
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == targetTrack.id) updatedTrack else it },
            actionLabel = "Transition ${command.type.label}",
            mutated = true,
        )
    }

    private fun reduceAddOrUpdateClipEffect(
        state: TimelineState,
        command: TimelineCommand.AddOrUpdateClipEffect,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val cleanStart = command.effect.startTimeMs.coerceIn(0L, targetClip.durationMs)
        val cleanEnd = command.effect.endTimeMs.coerceIn(cleanStart, targetClip.durationMs.coerceAtLeast(cleanStart))
        val cleanEffect = command.effect.copy(
            startTimeMs = cleanStart,
            endTimeMs = if (cleanEnd <= cleanStart) targetClip.durationMs else cleanEnd,
            intensity = command.effect.intensity.coerceIn(0f, 1f),
            speed = command.effect.speed.coerceIn(0f, 1f),
            param = command.effect.param.coerceIn(0f, 1f),
            isGlobal = false,
        )
        val nextEffects = targetClip.effects
            .filterNot { it.id == cleanEffect.id } + cleanEffect
        if (nextEffects == targetClip.effects) return noOp(state)

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == targetClip.id) clip.copy(effects = nextEffects) else clip
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Applied ${cleanEffect.type.label} FX",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceRemoveClipEffect(
        state: TimelineState,
        command: TimelineCommand.RemoveClipEffect,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val nextEffects = targetClip.effects.filterNot { it.id == command.effectId }
        if (nextEffects.size == targetClip.effects.size) return noOp(state)

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == targetClip.id) clip.copy(effects = nextEffects) else clip
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Removed clip FX",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceAddOrUpdateGlobalEffect(
        state: TimelineState,
        command: TimelineCommand.AddOrUpdateGlobalEffect,
    ): TimelineReductionResult {
        val maxDuration = state.totalDurationMs.coerceAtLeast(3_000L)
        val cleanStart = command.effect.startTimeMs.coerceIn(0L, maxDuration)
        val cleanEnd = command.effect.endTimeMs.coerceAtLeast(cleanStart + MIN_CLIP_DURATION_MS)
        val cleanEffect = command.effect.copy(
            startTimeMs = cleanStart,
            endTimeMs = cleanEnd,
            intensity = command.effect.intensity.coerceIn(0f, 1f),
            speed = command.effect.speed.coerceIn(0f, 1f),
            param = command.effect.param.coerceIn(0f, 1f),
            isGlobal = true,
        )
        val nextGlobals = (state.globalEffects.filterNot { it.id == cleanEffect.id } + cleanEffect)
            .sortedBy { it.startTimeMs }
        if (nextGlobals == state.globalEffects) return noOp(state)

        return TimelineReductionResult(
            tracks = state.tracks,
            actionLabel = "Global ${cleanEffect.type.label} FX",
            mutated = true,
            globalEffects = nextGlobals,
        )
    }

    private fun reduceRemoveGlobalEffect(
        state: TimelineState,
        command: TimelineCommand.RemoveGlobalEffect,
    ): TimelineReductionResult {
        val nextGlobals = state.globalEffects.filterNot { it.id == command.effectId }
        if (nextGlobals.size == state.globalEffects.size) return noOp(state)
        return TimelineReductionResult(
            tracks = state.tracks,
            actionLabel = "Removed global FX",
            mutated = true,
            globalEffects = nextGlobals,
        )
    }

    private fun reduceToggleKeyframeAtPlayhead(
        state: TimelineState,
        command: TimelineCommand.ToggleKeyframeAtPlayhead,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val offsetMs = (command.playheadMs - targetClip.startTimeMs).coerceIn(0L, targetClip.durationMs)
        val hasExisting = targetClip.keyframes.hasKeyframeNear(offsetMs)

        val nextKeyframes = if (hasExisting) {
            targetClip.keyframes.removeAllNear(offsetMs)
        } else {
            val eval = KeyframeEvaluator.evaluateClipState(targetClip, offsetMs)
            targetClip.keyframes.copy(
                positionX = targetClip.keyframes.positionX.upsert(offsetMs, eval.positionX),
                positionY = targetClip.keyframes.positionY.upsert(offsetMs, eval.positionY),
                scale = targetClip.keyframes.scale.upsert(offsetMs, eval.scale),
                rotation = targetClip.keyframes.rotation.upsert(offsetMs, eval.rotationDeg),
                opacity = targetClip.keyframes.opacity.upsert(offsetMs, eval.opacity),
                volume = targetClip.keyframes.volume.upsert(offsetMs, eval.volume),
                blur = targetClip.keyframes.blur.upsert(offsetMs, eval.blur),
            )
        }

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) clip.copy(keyframes = nextKeyframes) else clip
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = if (hasExisting) "Removed keyframe" else "Added keyframe",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceUpsertKeyframe(
        state: TimelineState,
        command: TimelineCommand.UpsertKeyframe,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val offsetMs = command.timeOffsetMs.coerceIn(0L, targetClip.durationMs)
        val updatedTrackData = targetClip.keyframes
            .trackFor(command.property)
            .upsert(offsetMs, command.value, command.easing)
        val nextKeyframes = targetClip.keyframes.withTrack(command.property, updatedTrackData)

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) clip.copy(keyframes = nextKeyframes) else clip
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Keyframe ${command.property.shortLabel}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceSetKeyframeEasing(
        state: TimelineState,
        command: TimelineCommand.SetKeyframeEasing,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val currentTrack = targetClip.keyframes.trackFor(command.property)
        if (currentTrack.isEmpty) return noOp(state)
        val offsetMs = command.timeOffsetMs.coerceIn(0L, targetClip.durationMs)
        val nextTrackData = currentTrack.updateEasingNear(offsetMs, command.easing)
        val nextKeyframes = targetClip.keyframes.withTrack(command.property, nextTrackData)

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) clip.copy(keyframes = nextKeyframes) else clip
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Easing ${command.easing.type.label}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceRemoveKeyframeAt(
        state: TimelineState,
        command: TimelineCommand.RemoveKeyframeAt,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val offsetMs = command.timeOffsetMs.coerceIn(0L, targetClip.durationMs)
        if (!targetClip.keyframes.hasKeyframeNear(offsetMs)) return noOp(state)

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) {
                    clip.copy(keyframes = clip.keyframes.removeAllNear(offsetMs))
                } else {
                    clip
                }
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Removed keyframe",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun reduceUpdateClipMask(
        state: TimelineState,
        command: TimelineCommand.UpdateClipMask,
    ): TimelineReductionResult {
        val ownerTrack = state.tracks.firstOrNull { track ->
            track.clips.any { it.id == command.clipId }
        } ?: return noOp(state)
        if (ownerTrack.isLocked) return noOp(state)

        val targetClip = ownerTrack.clips.first { it.id == command.clipId }
        val cleanMask = command.mask.copy(
            centerX = command.mask.centerX.coerceIn(0.02f, 0.98f),
            centerY = command.mask.centerY.coerceIn(0.02f, 0.98f),
            width = command.mask.width.coerceIn(0.06f, 2.0f),
            height = command.mask.height.coerceIn(0.06f, 2.0f),
            rotationDeg = normalizeDegrees(command.mask.rotationDeg),
            feather = command.mask.feather.coerceIn(0.0f, 1.0f),
            cornerRadius = command.mask.cornerRadius.coerceIn(0.0f, 1.0f),
        )
        if (targetClip.mask == cleanMask) return noOp(state)

        val updatedTrack = ownerTrack.copy(
            clips = ownerTrack.clips.map { clip ->
                if (clip.id == command.clipId) clip.copy(mask = cleanMask) else clip
            },
        )
        return TimelineReductionResult(
            tracks = state.tracks.map { if (it.id == ownerTrack.id) updatedTrack else it },
            actionLabel = "Mask ${cleanMask.shape.label}",
            mutated = true,
            preferredSelectedClipId = targetClip.id,
        )
    }

    private fun clampFades(
        fadeInMs: Long,
        fadeOutMs: Long,
        durationMs: Long,
    ): Pair<Long, Long> {
        val safeDuration = durationMs.coerceAtLeast(0L)
        val safeIn = fadeInMs.coerceIn(0L, safeDuration)
        val safeOut = fadeOutMs.coerceIn(0L, (safeDuration - safeIn).coerceAtLeast(0L))
        return safeIn to safeOut
    }

    private fun reflowTrack(
        track: TimelineTrack,
        orderedInput: List<TimelineClip>,
    ): TimelineTrack {
        val preserveGaps = track.type != TrackType.VIDEO
        var cursorMs = 0L
        val reflowedClips = orderedInput.mapIndexed { idx, clip ->
            val nextStart = if (preserveGaps) {
                maxOf(cursorMs, clip.startTimeMs.coerceAtLeast(0L))
            } else {
                cursorMs
            }
            val updated = clip.copy(
                startTimeMs = nextStart,
                orderIndex = idx,
            )
            cursorMs = updated.startTimeMs + updated.durationMs
            updated
        }

        val existingTransitionByPair = track.transitions.associateBy { it.fromClipId to it.toClipId }
        val rebuiltTransitions = if (track.type == TrackType.VIDEO && reflowedClips.size >= 2) {
            reflowedClips.zipWithNext().map { (fromClip, toClip) ->
                existingTransitionByPair[fromClip.id to toClip.id]
                    ?: TimelineTransition(
                        id = 0L,
                        projectId = track.projectId,
                        trackId = track.id,
                        fromClipId = fromClip.id,
                        toClipId = toClip.id,
                        type = TransitionType.CROSS_DISSOLVE,
                        durationMs = 400L,
                    )
            }
        } else {
            emptyList()
        }

        return track.copy(
            clips = reflowedClips,
            transitions = rebuiltTransitions,
        )
    }

    private fun Float.roundToIntCompat(): Int = kotlin.math.round(this).toInt()

    private fun noOp(state: TimelineState): TimelineReductionResult =
        TimelineReductionResult(
            tracks = state.tracks,
            actionLabel = "",
            mutated = false,
        )
}
