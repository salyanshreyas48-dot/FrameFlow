package com.example.data.local.snapshot

import com.example.data.local.entity.ClipEntity
import com.example.data.local.entity.ProjectEntity
import com.example.data.local.entity.TrackEntity
import com.example.data.local.entity.TransitionEntity
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi

@JsonClass(generateAdapter = true)
data class TrackSnapshotDto(
    val id: Long,
    val type: String,
    val label: String,
    val orderIndex: Int,
    val isMuted: Boolean,
    val isLocked: Boolean,
    val isHidden: Boolean,
    val isSolo: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class ClipSnapshotDto(
    val id: Long,
    val trackId: Long,
    val sourceUri: String,
    val displayName: String,
    val startTimeMs: Long,
    val durationMs: Long,
    val sourceDurationMs: Long = 0L,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val speed: Float,
    val volume: Float,
    val orderIndex: Int,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val clipKind: String = "MEDIA",
    val overlayText: String = "",
    val overlayFontFamily: String = "DISPLAY",
    val overlayFontSizeSp: Float = 28f,
    val overlayTextColorArgb: Long = 0xFFF1F5F9L,
    val overlayBgColorArgb: Long = 0xCC0D1219L,
    val overlayBgPillEnabled: Boolean = true,
    val overlayPosX: Float = 0.5f,
    val overlayPosY: Float = 0.5f,
    val overlayScale: Float = 1.0f,
    val overlayRotationDeg: Float = 0.0f,
    val brightness: Float = 0.0f,
    val contrast: Float = 0.0f,
    val saturation: Float = 0.0f,
    val shaderPreset: String = "NONE",
    val shaderIntensity: Float = 0.75f,
    val isMuted: Boolean = false,
    val keepPitch: Boolean = true,
    val speedCurvePreset: String = "NONE",
    val speedCurvePoints: String = "",
    val exposure: Float = 0.0f,
    val highlights: Float = 0.0f,
    val shadows: Float = 0.0f,
    val temperature: Float = 0.0f,
    val tint: Float = 0.0f,
    val sharpness: Float = 0.0f,
    val vignette: Float = 0.0f,
    val opacity: Float = 1.0f,
    val blur: Float = 0.0f,
    val keyframesJson: String = "",
    val maskShape: String = "NONE",
    val maskCenterX: Float = 0.5f,
    val maskCenterY: Float = 0.5f,
    val maskWidth: Float = 0.56f,
    val maskHeight: Float = 0.56f,
    val maskRotationDeg: Float = 0.0f,
    val maskFeather: Float = 0.08f,
    val maskCornerRadius: Float = 0.16f,
    val maskInverted: Boolean = false,
    val textStyleJson: String = "",
    val effectsJson: String = "",
)

@JsonClass(generateAdapter = true)
data class TransitionSnapshotDto(
    val id: Long,
    val trackId: Long,
    val fromClipId: Long,
    val toClipId: Long,
    val type: String,
    val durationMs: Long,
)

@JsonClass(generateAdapter = true)
data class TimelineSnapshotPayload(
    val title: String,
    val aspectRatioName: String,
    val targetFps: Int,
    val playheadMs: Long,
    val tracks: List<TrackSnapshotDto>,
    val clips: List<ClipSnapshotDto>,
    val transitions: List<TransitionSnapshotDto>,
    val globalEffectsJson: String = "",
)

class TimelineSnapshotCodec(
    moshi: Moshi = Moshi.Builder().build(),
) {
    private val adapter = moshi.adapter(TimelineSnapshotPayload::class.java)

    fun encode(
        project: ProjectEntity,
        tracks: List<TrackEntity>,
        clips: List<ClipEntity>,
        transitions: List<TransitionEntity>,
    ): String {
        val payload = TimelineSnapshotPayload(
            title = project.title,
            aspectRatioName = project.aspectRatioName,
            targetFps = project.targetFps,
            playheadMs = project.playheadMs,
            globalEffectsJson = project.globalEffectsJson,
            tracks = tracks.sortedBy { it.orderIndex }.map { track ->
                TrackSnapshotDto(
                    id = track.id,
                    type = track.type.name,
                    label = track.label,
                    orderIndex = track.orderIndex,
                    isMuted = track.isMuted,
                    isLocked = track.isLocked,
                    isHidden = track.isHidden,
                    isSolo = track.isSolo,
                )
            },
            clips = clips.sortedWith(compareBy({ it.startTimeMs }, { it.orderIndex })).map { clip ->
                ClipSnapshotDto(
                    id = clip.id,
                    trackId = clip.trackId,
                    sourceUri = clip.sourceUri,
                    displayName = clip.displayName,
                    startTimeMs = clip.startTimeMs,
                    durationMs = clip.durationMs,
                    sourceDurationMs = clip.sourceDurationMs,
                    trimStartMs = clip.trimStartMs,
                    trimEndMs = clip.trimEndMs,
                    speed = clip.speed,
                    volume = clip.volume,
                    orderIndex = clip.orderIndex,
                    fadeInMs = clip.fadeInMs,
                    fadeOutMs = clip.fadeOutMs,
                    clipKind = clip.clipKind.name,
                    overlayText = clip.overlayText,
                    overlayFontFamily = clip.overlayFontFamily.name,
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
                    shaderPreset = clip.shaderPreset.name,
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
                )
            },
            transitions = transitions.map { transition ->
                TransitionSnapshotDto(
                    id = transition.id,
                    trackId = transition.trackId,
                    fromClipId = transition.fromClipId,
                    toClipId = transition.toClipId,
                    type = transition.type.name,
                    durationMs = transition.durationMs,
                )
            },
        )
        return adapter.toJson(payload)
    }

    fun decode(json: String): TimelineSnapshotPayload? =
        runCatching { adapter.fromJson(json) }.getOrNull()
}
