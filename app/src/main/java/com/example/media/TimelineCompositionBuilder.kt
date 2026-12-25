package com.example.media

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.SpeedParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.example.domain.model.ClipKind
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.MediaAsset
import com.example.domain.model.MediaKind
import com.example.domain.model.SpeedCurveCodec
import com.example.domain.model.SpeedCurvePoint
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineState
import com.example.domain.model.TimelineTransition
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType

enum class CompositionVideoMode {
    NONE,
    AUDIO_ONLY,
    SINGLE_VIDEO,
    MULTI_VIDEO,
}

data class BuiltCompositionResult(
    val composition: Composition?,
    val totalDurationMs: Long,
    val playableClipCount: Int,
    val sequenceCount: Int,
    val videoSequenceCount: Int,
    val audioSequenceCount: Int,
    val videoMode: CompositionVideoMode,
    val usesMultipleVideoSequences: Boolean,
    val hasPlayableMedia: Boolean,
    val gapCount: Int = 0,
    val overlayCount: Int = 0,
    val effectCount: Int = 0,
    val activeTransitionCount: Int = 0,
)

@OptIn(UnstableApi::class)
object TimelineCompositionBuilder {

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp")

    fun buildExportComposition(
        context: Context,
        timeline: TimelineState,
        mediaAssets: List<MediaAsset>,
        forceSingleVideoSequence: Boolean = false,
        exportResolution: ExportResolutionPreset? = null,
        exportFps: FrameRatePreset? = null,
        customShaderHookId: String? = null,
    ): BuiltCompositionResult = build(
        timeline = timeline,
        mediaAssets = mediaAssets,
        forceSingleVideoSequence = forceSingleVideoSequence,
        context = context,
        exportMode = true,
        exportResolution = exportResolution,
        exportFps = exportFps,
        customShaderHookId = customShaderHookId,
    )

    fun build(
        timeline: TimelineState,
        mediaAssets: List<MediaAsset>,
        forceSingleVideoSequence: Boolean = false,
        context: Context? = null,
        exportMode: Boolean = false,
        exportResolution: ExportResolutionPreset? = null,
        exportFps: FrameRatePreset? = null,
        customShaderHookId: String? = null,
        bypassColorAdjustments: Boolean = false,
    ): BuiltCompositionResult {
        val assetByUri = mediaAssets.associateBy { it.uri }
        val sequences = mutableListOf<EditedMediaItemSequence>()
        val visualOverlayClips = mutableListOf<TimelineClip>()
        var playableClipCount = 0
        var videoSequenceCount = 0
        var audioSequenceCount = 0
        var gapCount = 0
        var effectCount = 0
        var activeTransitionCount = 0

        val anySoloTrack = timeline.tracks.any { it.isSolo }
        val anyVideoSolo = timeline.tracks.any {
            it.isSolo && (it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY)
        }
        val targetFps = exportFps?.fps ?: timeline.project.targetFps.fps

        timeline.tracks
            .sortedBy { it.orderIndex }
            .forEach { track ->
                val orderedClips = track.clips
                    .sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex }))

                val isAudioActive = !track.isMuted && (!anySoloTrack || track.isSolo)
                val isVideoActive = !track.isHidden && (!anyVideoSolo || track.isSolo)

                if (track.type == TrackType.OVERLAY && isVideoActive) {
                    orderedClips
                        .filter { clip ->
                            clip.clipKind == ClipKind.TEXT_OVERLAY ||
                                (clip.clipKind == ClipKind.PIP_IMAGE_OVERLAY && isPlayableLocalUri(clip.sourceUri))
                        }
                        .forEach { clip ->
                            visualOverlayClips += clip
                        }
                }

                val playableClips = orderedClips.filter { clip ->
                    clip.clipKind == ClipKind.MEDIA && isPlayableLocalUri(clip.sourceUri)
                }

                if (playableClips.isEmpty()) return@forEach

                val incomingByClipId = track.transitions.associateBy { it.toClipId }
                val outgoingByClipId = track.transitions.associateBy { it.fromClipId }

                when (track.type) {
                    TrackType.VIDEO, TrackType.OVERLAY -> {
                        if (!isVideoActive) return@forEach
                        if (forceSingleVideoSequence && videoSequenceCount >= 1) return@forEach

                        val trackTypes = if (isAudioActive) {
                            setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
                        } else {
                            setOf(C.TRACK_TYPE_VIDEO)
                        }
                        val hasActiveTransitions = track.type == TrackType.VIDEO &&
                            !forceSingleVideoSequence &&
                            playableClips.size >= 2 &&
                            track.transitions.any { it.type != TransitionType.CUT && it.durationMs > 0L }

                        activeTransitionCount += track.transitions.count {
                            it.type != TransitionType.CUT && it.durationMs > 0L
                        }

                        if (hasActiveTransitions) {
                            val trackTypes = if (isAudioActive) {
                                setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
                            } else {
                                setOf(C.TRACK_TYPE_VIDEO)
                            }
                            val overlapBefore = LongArray(playableClips.size)
                            val overlapAfter = LongArray(playableClips.size)
                            val placedStartMs = LongArray(playableClips.size)

                            for (i in 1 until playableClips.size) {
                                val prev = playableClips[i - 1]
                                val curr = playableClips[i]
                                val seam = incomingByClipId[curr.id]?.takeIf {
                                    it.fromClipId == prev.id && it.type != TransitionType.CUT && it.durationMs > 0L
                                }
                                val maxSafeOverlap = minOf(
                                    prev.durationMs / 2L,
                                    curr.durationMs / 2L,
                                ).coerceAtLeast(0L)
                                val overlap = if (seam != null) seam.durationMs.coerceIn(0L, maxSafeOverlap) else 0L
                                overlapBefore[i] = overlap
                                overlapAfter[i - 1] = overlap
                                placedStartMs[i] = (placedStartMs[i - 1] + prev.durationMs - overlap).coerceAtLeast(0L)
                            }

                            val laneA = EditedMediaItemSequence.Builder(trackTypes)
                            val laneB = EditedMediaItemSequence.Builder(trackTypes)
                            var cursorA = 0L
                            var cursorB = 0L
                            var laneAHasItems = false
                            var laneBHasItems = false

                            playableClips.forEachIndexed { index, clip ->
                                val isImage = isImageClip(clip, assetByUri[clip.sourceUri])
                                val incoming = incomingByClipId[clip.id]?.takeIf {
                                    it.type != TransitionType.CUT && overlapBefore[index] > 0L
                                }
                                val outgoing = outgoingByClipId[clip.id]?.takeIf {
                                    it.type != TransitionType.CUT && overlapAfter[index] > 0L
                                }

                                val clipVideoEffects = buildClipVideoEffects(
                                    clip = clip,
                                    incoming = incoming,
                                    outgoing = outgoing,
                                    customShaderHookId = customShaderHookId,
                                    bypassColorAdjustments = bypassColorAdjustments,
                                    frameAspect = timeline.project.aspectRatio.aspectFloat,
                                    skipLegacyTransition = true,
                                ).toMutableList()

                                if (!bypassColorAdjustments) {
                                    if (outgoing != null) {
                                        clipVideoEffects += TransitionShaderGlEffect(
                                            transitionType = outgoing.type,
                                            clipDurationMs = clip.durationMs,
                                            windowDurationMs = overlapAfter[index],
                                            isOutgoing = true,
                                        )
                                    }
                                    if (incoming != null) {
                                        clipVideoEffects += TransitionShaderGlEffect(
                                            transitionType = incoming.type,
                                            clipDurationMs = clip.durationMs,
                                            windowDurationMs = overlapBefore[index],
                                            isOutgoing = false,
                                        )
                                    }
                                }
                                effectCount += clipVideoEffects.size

                                val editedItem = buildVideoOrImageItem(
                                    clip = clip,
                                    isImage = isImage,
                                    targetFps = targetFps,
                                    removeAudio = !isAudioActive || clip.isMuted,
                                    videoEffects = clipVideoEffects,
                                )

                                if (index % 2 == 0) {
                                    val gapMs = (placedStartMs[index] - cursorA).coerceAtLeast(0L)
                                    if (gapMs > 0L) {
                                        laneA.addGap(gapMs * 1_000L)
                                        gapCount++
                                    }
                                    laneA.addItem(editedItem)
                                    cursorA = placedStartMs[index] + clip.durationMs
                                    laneAHasItems = true
                                } else {
                                    val gapMs = (placedStartMs[index] - cursorB).coerceAtLeast(0L)
                                    if (gapMs > 0L) {
                                        laneB.addGap(gapMs * 1_000L)
                                        gapCount++
                                    }
                                    laneB.addItem(editedItem)
                                    cursorB = placedStartMs[index] + clip.durationMs
                                    laneBHasItems = true
                                }
                                playableClipCount++
                            }

                            if (laneAHasItems) {
                                sequences += laneA.build()
                                videoSequenceCount++
                            }
                            if (laneBHasItems) {
                                sequences += laneB.build()
                                videoSequenceCount++
                            }
                            return@forEach
                        }

                        val seqBuilder = EditedMediaItemSequence.Builder(trackTypes)
                        var cursorMs = 0L

                        playableClips.forEach { clip ->
                            if (track.type == TrackType.OVERLAY) {
                                val gapMs = (clip.startTimeMs - cursorMs).coerceAtLeast(0L)
                                if (gapMs > 0L) {
                                    seqBuilder.addGap(gapMs * 1_000L)
                                    gapCount++
                                }
                            }
                            val isImage = isImageClip(clip, assetByUri[clip.sourceUri])
                            val incoming = incomingByClipId[clip.id]
                            val outgoing = outgoingByClipId[clip.id]
                            val clipVideoEffects = buildClipVideoEffects(
                                clip = clip,
                                incoming = incoming,
                                outgoing = outgoing,
                                customShaderHookId = customShaderHookId,
                                bypassColorAdjustments = bypassColorAdjustments,
                                frameAspect = timeline.project.aspectRatio.aspectFloat,
                            )
                            effectCount += clipVideoEffects.size

                            seqBuilder.addItem(
                                buildVideoOrImageItem(
                                    clip = clip,
                                    isImage = isImage,
                                    targetFps = targetFps,
                                    removeAudio = !isAudioActive || clip.isMuted,
                                    videoEffects = clipVideoEffects,
                                ),
                            )
                            cursorMs = clip.startTimeMs + clip.durationMs
                            playableClipCount++
                        }

                        sequences += seqBuilder.build()
                        videoSequenceCount++
                    }

                    TrackType.AUDIO -> {
                        if (!isAudioActive) return@forEach

                        val seqBuilder = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
                        var cursorMs = 0L

                        playableClips.forEach { clip ->
                            val gapMs = (clip.startTimeMs - cursorMs).coerceAtLeast(0L)
                            if (gapMs > 0L) {
                                seqBuilder.addGap(gapMs * 1_000L)
                                gapCount++
                            }
                            seqBuilder.addItem(buildAudioItem(clip))
                            cursorMs = clip.startTimeMs + clip.durationMs
                            playableClipCount++
                        }

                        sequences += seqBuilder.build()
                        audioSequenceCount++
                    }
                }
            }

        val composition = if (sequences.isNotEmpty()) {
            val compBuilder = Composition.Builder(sequences)
            if (videoSequenceCount > 0) {
                val videoEffects = mutableListOf<Effect>()
                val aspect = timeline.project.aspectRatio
                val presentation = if (exportResolution != null) {
                    val (targetW, targetH) = exportResolution.dimensionsFor(aspect)
                    Presentation.createForWidthAndHeight(
                        targetW,
                        targetH,
                        Presentation.LAYOUT_SCALE_TO_FIT,
                    )
                } else if (exportMode) {
                    Presentation.createForWidthAndHeight(
                        aspect.widthPx,
                        aspect.heightPx,
                        Presentation.LAYOUT_SCALE_TO_FIT,
                    )
                } else {
                    Presentation.createForAspectRatio(
                        aspect.aspectFloat,
                        Presentation.LAYOUT_SCALE_TO_FIT,
                    )
                }
                videoEffects += presentation

                if (!bypassColorAdjustments && timeline.globalEffects.isNotEmpty()) {
                    timeline.globalEffects.forEach { spec ->
                        if (spec.intensity > 0.001f || spec.intensityKeyframes.isNotEmpty) {
                            videoEffects += EffectSpecGlEffect(
                                effect = spec,
                                clipStartTimeMs = 0L,
                                isGlobal = true,
                            )
                            effectCount++
                        }
                    }
                }

                if (visualOverlayClips.isNotEmpty() && context != null) {
                    val textureOverlays: List<TextureOverlay> = visualOverlayClips.map { clip ->
                        TimelineBitmapOverlay(context.applicationContext, clip)
                    }
                    videoEffects += OverlayEffect(textureOverlays)
                }

                compBuilder.setEffects(Effects(emptyList(), videoEffects))
                if (effectCount > 0 || activeTransitionCount > 0 || exportMode || visualOverlayClips.isNotEmpty()) {
                    compBuilder.setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                }
            }
            compBuilder.build()
        } else {
            null
        }

        val videoMode = when {
            composition == null -> CompositionVideoMode.NONE
            videoSequenceCount == 0 && audioSequenceCount > 0 -> CompositionVideoMode.AUDIO_ONLY
            videoSequenceCount == 1 -> CompositionVideoMode.SINGLE_VIDEO
            videoSequenceCount > 1 -> CompositionVideoMode.MULTI_VIDEO
            else -> CompositionVideoMode.NONE
        }

        return BuiltCompositionResult(
            composition = composition,
            totalDurationMs = timeline.totalDurationMs,
            playableClipCount = playableClipCount,
            sequenceCount = sequences.size,
            videoSequenceCount = videoSequenceCount,
            audioSequenceCount = audioSequenceCount,
            videoMode = videoMode,
            usesMultipleVideoSequences = videoSequenceCount > 1,
            hasPlayableMedia = composition != null,
            gapCount = gapCount,
            overlayCount = visualOverlayClips.size,
            effectCount = effectCount,
            activeTransitionCount = activeTransitionCount,
        )
    }

    fun isPlayableLocalUri(uriString: String): Boolean {
        if (uriString.isBlank()) return false
        if (uriString.startsWith("content://frameflow/local/")) return false
        return uriString.startsWith("content://") || uriString.startsWith("file://")
    }

    private fun buildClipVideoEffects(
        clip: TimelineClip,
        incoming: TimelineTransition?,
        outgoing: TimelineTransition?,
        customShaderHookId: String?,
        bypassColorAdjustments: Boolean = false,
        frameAspect: Float = 1.0f,
        skipLegacyTransition: Boolean = false,
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        if (!bypassColorAdjustments) {
            if (clip.brightness != 0.0f) {
                effects += Brightness(clip.brightness.coerceIn(-0.6f, 0.6f))
            }
            if (clip.contrast != 0.0f) {
                effects += Contrast(clip.contrast.coerceIn(-0.6f, 0.6f))
            }
            if (clip.saturation != 0.0f) {
                effects += HslAdjustment.Builder()
                    .adjustSaturation(clip.saturation.coerceIn(-100f, 100f))
                    .build()
            }
            if (clip.temperature != 0.0f || clip.tint != 0.0f) {
                val warmShift = (clip.temperature / 100f) * 0.14f
                val tintShift = (clip.tint / 100f) * 0.10f
                effects += RgbAdjustment.Builder()
                    .setRedScale((1.0f + warmShift + tintShift * 0.4f).coerceIn(0.6f, 1.5f))
                    .setGreenScale((1.0f - tintShift).coerceIn(0.6f, 1.5f))
                    .setBlueScale((1.0f - warmShift + tintShift * 0.4f).coerceIn(0.6f, 1.5f))
                    .build()
            }
        }

        val hasIncoming = !skipLegacyTransition &&
            incoming != null && incoming.type != TransitionType.CUT && incoming.durationMs > 0L
        val hasOutgoing = !skipLegacyTransition &&
            outgoing != null && outgoing.type != TransitionType.CUT && outgoing.durationMs > 0L
        val shaderParams = CustomShaderParams(
            shaderPreset = if (bypassColorAdjustments) com.example.domain.model.ShaderPreset.NONE else clip.shaderPreset,
            shaderIntensity = clip.shaderIntensity,
            brightness = if (bypassColorAdjustments) 0f else clip.brightness,
            contrast = if (bypassColorAdjustments) 0f else clip.contrast,
            saturation = if (bypassColorAdjustments) 0f else clip.saturation,
            exposure = if (bypassColorAdjustments) 0f else clip.exposure,
            highlights = if (bypassColorAdjustments) 0f else clip.highlights,
            shadows = if (bypassColorAdjustments) 0f else clip.shadows,
            temperature = if (bypassColorAdjustments) 0f else clip.temperature * 0.35f,
            tint = if (bypassColorAdjustments) 0f else clip.tint * 0.35f,
            sharpness = if (bypassColorAdjustments) 0f else clip.sharpness,
            vignette = if (bypassColorAdjustments) 0f else clip.vignette,
            transitionInType = if (hasIncoming) incoming!!.type else TransitionType.CUT,
            transitionInDurationMs = if (hasIncoming) incoming!!.durationMs else 0L,
            transitionOutType = if (hasOutgoing) outgoing!!.type else TransitionType.CUT,
            transitionOutDurationMs = if (hasOutgoing) outgoing!!.durationMs else 0L,
            clipDurationMs = clip.durationMs,
            customHookId = if (bypassColorAdjustments) null else customShaderHookId,
            mask = clip.mask,
            keyframes = clip.keyframes,
            baseOpacity = clip.opacity,
            baseBlur = clip.blur,
            basePosX = clip.overlayPosX,
            basePosY = clip.overlayPosY,
            baseScale = clip.overlayScale,
            baseRotationDeg = clip.overlayRotationDeg,
            frameAspect = frameAspect,
        )
        val hook = if (bypassColorAdjustments) null else ShaderHookRegistry.resolveHook(customShaderHookId)
        if (shaderParams.hasAnyWork || hook != null) {
            effects += FrameFlowClipShaderEffect(params = shaderParams, customHook = hook)
        }

        if (!bypassColorAdjustments && clip.effects.isNotEmpty()) {
            clip.effects.forEach { spec ->
                if (spec.intensity > 0.001f || spec.intensityKeyframes.isNotEmpty) {
                    effects += EffectSpecGlEffect(
                        effect = spec,
                        clipStartTimeMs = clip.startTimeMs,
                        isGlobal = false,
                    )
                }
            }
        }
        return effects
    }

    private fun isImageClip(clip: TimelineClip, asset: MediaAsset?): Boolean {
        if (asset != null) return asset.mediaKind == MediaKind.IMAGE
        val ext = clip.displayName.substringAfterLast('.', "").lowercase()
        return ext in IMAGE_EXTENSIONS
    }

    private fun buildVideoOrImageItem(
        clip: TimelineClip,
        isImage: Boolean,
        targetFps: Int,
        removeAudio: Boolean,
        videoEffects: List<Effect>,
    ): EditedMediaItem {
        if (isImage) {
            val mediaItem = MediaItem.Builder()
                .setUri(clip.sourceUri)
                .setImageDurationMs(clip.durationMs.coerceAtLeast(250L))
                .build()
            val imgBuilder = EditedMediaItem.Builder(mediaItem)
                .setFrameRate(targetFps)
                .setDurationUs(clip.durationMs.coerceAtLeast(250L) * 1_000L)
                .setRemoveAudio(true)
            if (videoEffects.isNotEmpty()) {
                imgBuilder.setEffects(Effects(emptyList(), videoEffects))
            }
            return imgBuilder.build()
        }

        val sourceDurationMs = clip.sourceDurationMs.coerceAtLeast(clip.trimEndMs).coerceAtLeast(250L)
        val trimEndClamped = clip.trimEndMs.coerceIn(clip.trimStartMs + 100L, sourceDurationMs)

        val mediaItem = MediaItem.Builder()
            .setUri(clip.sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                    .setEndPositionMs(trimEndClamped)
                    .build(),
            )
            .build()

        val builder = EditedMediaItem.Builder(mediaItem)
            .setDurationUs(sourceDurationMs * 1_000L)
            .setRemoveAudio(removeAudio)

        if (clip.hasActiveSpeedCurve) {
            val points = SpeedCurveCodec.decode(clip.speedCurvePoints)
            builder.setSpeed(
                SpeedParameters(
                    curveSpeedProvider(points, (trimEndClamped - clip.trimStartMs).coerceAtLeast(250L)),
                    /* shouldMaintainPitch = */ clip.keepPitch,
                ),
            )
        } else if (clip.speed != 1.0f) {
            builder.setSpeed(
                SpeedParameters(
                    constantSpeedProvider(clip.speed.coerceIn(0.1f, 10.0f)),
                    /* shouldMaintainPitch = */ clip.keepPitch,
                ),
            )
        }

        val audioProcessors = if (!removeAudio) buildAudioProcessorsIfNeeded(clip) else emptyList()
        if (audioProcessors.isNotEmpty() || videoEffects.isNotEmpty()) {
            builder.setEffects(Effects(audioProcessors, videoEffects))
        }
        return builder.build()
    }

    private fun buildAudioItem(clip: TimelineClip): EditedMediaItem {
        val sourceDurationMs = clip.sourceDurationMs.coerceAtLeast(clip.trimEndMs).coerceAtLeast(250L)
        val trimEndClamped = clip.trimEndMs.coerceIn(clip.trimStartMs + 100L, sourceDurationMs)

        val mediaItem = MediaItem.Builder()
            .setUri(clip.sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                    .setEndPositionMs(trimEndClamped)
                    .build(),
            )
            .build()

        val builder = EditedMediaItem.Builder(mediaItem)
            .setDurationUs(sourceDurationMs * 1_000L)
            .setRemoveVideo(true)

        if (clip.hasActiveSpeedCurve) {
            val points = SpeedCurveCodec.decode(clip.speedCurvePoints)
            builder.setSpeed(
                SpeedParameters(
                    curveSpeedProvider(points, (trimEndClamped - clip.trimStartMs).coerceAtLeast(250L)),
                    /* shouldMaintainPitch = */ clip.keepPitch,
                ),
            )
        } else if (clip.speed != 1.0f) {
            builder.setSpeed(
                SpeedParameters(
                    constantSpeedProvider(clip.speed.coerceIn(0.1f, 10.0f)),
                    /* shouldMaintainPitch = */ clip.keepPitch,
                ),
            )
        }

        buildAudioEffectsIfNeeded(clip)?.let { effects ->
            builder.setEffects(effects)
        }
        return builder.build()
    }

    private fun buildAudioProcessorsIfNeeded(clip: TimelineClip): List<AudioProcessor> {
        val effectiveGain = clip.effectiveVolume
        val hasVolumeKeyframes = clip.keyframes.volume.isNotEmpty
        val needsAudioProcessing = effectiveGain != 1.0f ||
            clip.fadeInMs > 0L ||
            clip.fadeOutMs > 0L ||
            hasVolumeKeyframes
        if (!needsAudioProcessing) return emptyList()
        val processor: AudioProcessor = ClipGainAndFadeAudioProcessor(
            gain = effectiveGain,
            fadeInMs = clip.fadeInMs,
            fadeOutMs = clip.fadeOutMs,
            totalDurationMs = clip.durationMs,
            volumeKeyframeTrack = if (hasVolumeKeyframes) clip.keyframes.volume else null,
        )
        return listOf(processor)
    }

    private fun buildAudioEffectsIfNeeded(clip: TimelineClip): Effects? {
        val processors = buildAudioProcessorsIfNeeded(clip)
        if (processors.isEmpty()) return null
        return Effects(processors, emptyList())
    }

    private fun constantSpeedProvider(speed: Float): SpeedProvider = object : SpeedProvider {
        override fun getSpeed(timeUs: Long): Float = speed
        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
    }

    private fun curveSpeedProvider(
        points: List<SpeedCurvePoint>,
        spanMs: Long,
    ): SpeedProvider {
        val sorted = points.sortedBy { it.x }
        val spanUs = (spanMs * 1_000L).coerceAtLeast(1_000L)
        val stepUs = (spanUs / 20L).coerceAtLeast(50_000L)
        return object : SpeedProvider {
            override fun getSpeed(timeUs: Long): Float {
                val t = (timeUs.toFloat() / spanUs.toFloat()).coerceIn(0f, 1f)
                for (i in 0 until sorted.lastIndex) {
                    val a = sorted[i]
                    val b = sorted[i + 1]
                    if (t in a.x..b.x) {
                        val localT = if (b.x > a.x) (t - a.x) / (b.x - a.x) else 0f
                        // Smoothstep easing approximates cubic bezier curve
                        val eased = localT * localT * (3f - 2f * localT)
                        return (a.speed + (b.speed - a.speed) * eased).coerceIn(0.2f, 5.0f)
                    }
                }
                return sorted.lastOrNull()?.speed?.coerceIn(0.2f, 5.0f) ?: 1.0f
            }

            override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
                val next = timeUs + stepUs
                return if (next >= spanUs) C.TIME_UNSET else next
            }
        }
    }
}
