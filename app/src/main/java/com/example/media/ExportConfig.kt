package com.example.media

import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.FrameRatePreset
import kotlin.math.roundToInt

enum class ExportResolutionPreset(
    val shortSidePx: Int,
    val label: String,
    val badge: String,
) {
    RES_720P(720, "720p HD", "HD"),
    RES_1080P(1080, "1080p Full HD", "FHD"),
    RES_4K(2160, "4K Ultra HD", "4K"),
    ;

    fun dimensionsFor(aspectRatio: AspectRatioPreset): Pair<Int, Int> {
        val ratio = aspectRatio.aspectFloat
        val (rawWidth, rawHeight) = if (aspectRatio.widthPx <= aspectRatio.heightPx) {
            val width = shortSidePx
            val height = (width / ratio).roundToInt()
            width to height
        } else {
            val height = shortSidePx
            val width = (height * ratio).roundToInt()
            width to height
        }
        return roundToEven(rawWidth) to roundToEven(rawHeight)
    }

    private fun roundToEven(value: Int): Int {
        val clamped = value.coerceAtLeast(16)
        return if (clamped % 2 == 0) clamped else clamped + 1
    }
}

enum class ExportQualityPreset(
    val label: String,
    val bitrateMultiplier: Float,
    val summary: String,
) {
    COMPACT("Compact", 0.55f, "Smaller file size"),
    STANDARD("Balanced", 1.0f, "Recommended clarity"),
    HIGH("Master", 1.65f, "High-bitrate master"),
}

enum class ExportCodecPreset(
    val label: String,
    val mimeType: String,
) {
    H264_AVC("H.264 (AVC)", androidx.media3.common.MimeTypes.VIDEO_H264),
    H265_HEVC("H.265 (HEVC)", android.media.MediaFormat.MIMETYPE_VIDEO_HEVC),
}

data class ExportRequest(
    val projectId: Long,
    val projectTitle: String,
    val aspectRatio: AspectRatioPreset,
    val resolution: ExportResolutionPreset,
    val fps: FrameRatePreset,
    val quality: ExportQualityPreset,
    val codec: ExportCodecPreset = ExportCodecPreset.H264_AVC,
) {
    val dimensions: Pair<Int, Int>
        get() = resolution.dimensionsFor(aspectRatio)

    val targetBitrateBps: Int
        get() = computeBitrateBps(resolution, fps, quality)
}

sealed interface ExportJobState {
    data object Idle : ExportJobState

    data class Running(
        val projectId: Long,
        val projectTitle: String,
        val progressPercent: Int,
        val statusMessage: String,
        val fallbackNote: String? = null,
    ) : ExportJobState

    data class Completed(
        val projectId: Long,
        val projectTitle: String,
        val outputUri: String,
        val displayName: String,
        val fileSizeBytes: Long,
        val usedCodecFallback: Boolean,
        val widthPx: Int,
        val heightPx: Int,
        val fps: Int,
    ) : ExportJobState

    data class Failed(
        val projectId: Long,
        val reason: String,
    ) : ExportJobState

    data class Cancelled(
        val projectId: Long,
    ) : ExportJobState
}

fun computeBitrateBps(
    resolution: ExportResolutionPreset,
    fps: FrameRatePreset,
    quality: ExportQualityPreset,
): Int {
    val base30FpsBps = when (resolution) {
        ExportResolutionPreset.RES_720P -> 5_000_000f
        ExportResolutionPreset.RES_1080P -> 10_000_000f
        ExportResolutionPreset.RES_4K -> 32_000_000f
    }
    val fpsScale = when (fps) {
        FrameRatePreset.FPS_24 -> 0.85f
        FrameRatePreset.FPS_30 -> 1.0f
        FrameRatePreset.FPS_60 -> 1.45f
    }
    return (base30FpsBps * fpsScale * quality.bitrateMultiplier).roundToInt()
}
