package com.example.media

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.FrameRatePreset

data class VideoEncoderProfile(
    val codecName: String,
    val mimeType: String,
    val isHardwareAccelerated: Boolean,
    val maxWidth: Int,
    val maxHeight: Int,
    val supports1080p: Boolean,
    val supports4k: Boolean,
    val supports60FpsAt1080p: Boolean,
    val supports60FpsAt4k: Boolean,
)

data class DeviceExportCapabilities(
    val supports720p: Boolean,
    val supports1080p: Boolean,
    val supports4k: Boolean,
    val supports60FpsAt720p: Boolean,
    val supports60FpsAt1080p: Boolean,
    val supports60FpsAt4k: Boolean,
    val maxRecommendedResolution: ExportResolutionPreset,
    val preferredEncoderName: String?,
) {
    fun isResolutionSupported(preset: ExportResolutionPreset): Boolean = when (preset) {
        ExportResolutionPreset.RES_720P -> supports720p
        ExportResolutionPreset.RES_1080P -> supports1080p
        ExportResolutionPreset.RES_4K -> supports4k
    }

    fun isFpsSupported(
        fps: FrameRatePreset,
        resolution: ExportResolutionPreset,
    ): Boolean {
        if (fps != FrameRatePreset.FPS_60) return true
        return when (resolution) {
            ExportResolutionPreset.RES_720P -> supports60FpsAt720p
            ExportResolutionPreset.RES_1080P -> supports60FpsAt1080p
            ExportResolutionPreset.RES_4K -> supports60FpsAt4k
        }
    }

    fun isSupported(request: ExportRequest): Boolean =
        isResolutionSupported(request.resolution) && isFpsSupported(request.fps, request.resolution)

    fun summaryLabel(): String {
        val maxRes = maxRecommendedResolution.badge
        val fpsBadge = if (supports60FpsAt1080p || supports60FpsAt720p) "60fps" else "30fps"
        return "Device max: $maxRes · Up to $fpsBadge"
    }

    companion object {
        private val SUPPORTED_MIME_TYPES = listOf(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            MediaFormat.MIMETYPE_VIDEO_HEVC,
        )

        fun conservativeBaseline(): DeviceExportCapabilities = DeviceExportCapabilities(
            supports720p = true,
            supports1080p = true,
            supports4k = false,
            supports60FpsAt720p = false,
            supports60FpsAt1080p = false,
            supports60FpsAt4k = false,
            maxRecommendedResolution = ExportResolutionPreset.RES_1080P,
            preferredEncoderName = null,
        )

        fun probe(): DeviceExportCapabilities {
            return runCatching {
                val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
                val profiles = codecList.codecInfos
                    .filter { it.isEncoder }
                    .flatMap { info -> inspectCodecInfo(info) }
                fromEncoderProfiles(profiles)
            }.getOrElse {
                conservativeBaseline()
            }
        }

        fun fromEncoderProfiles(profiles: List<VideoEncoderProfile>): DeviceExportCapabilities {
            if (profiles.isEmpty()) return conservativeBaseline()

            val supports1080p = profiles.any { it.supports1080p }
            val supports4k = profiles.any { it.supports4k }
            val supports60FpsAt720p = profiles.any { it.supports1080p && it.supports60FpsAt1080p } ||
                profiles.any { it.maxWidth >= 1280 && it.maxHeight >= 720 && it.supports60FpsAt1080p }
            val supports60FpsAt1080p = profiles.any { it.supports1080p && it.supports60FpsAt1080p }
            val supports60FpsAt4k = profiles.any { it.supports4k && it.supports60FpsAt4k }

            val maxRes = when {
                supports4k -> ExportResolutionPreset.RES_4K
                supports1080p -> ExportResolutionPreset.RES_1080P
                else -> ExportResolutionPreset.RES_720P
            }

            val preferredEncoder = profiles
                .sortedByDescending {
                    (if (it.isHardwareAccelerated) 100 else 0) +
                        (if (it.mimeType == MediaFormat.MIMETYPE_VIDEO_AVC) 20 else 10) +
                        (if (it.supports4k) 4 else if (it.supports1080p) 2 else 0)
                }
                .firstOrNull()
                ?.codecName

            return DeviceExportCapabilities(
                supports720p = true,
                supports1080p = supports1080p,
                supports4k = supports4k,
                supports60FpsAt720p = supports60FpsAt720p,
                supports60FpsAt1080p = supports60FpsAt1080p,
                supports60FpsAt4k = supports60FpsAt4k,
                maxRecommendedResolution = maxRes,
                preferredEncoderName = preferredEncoder,
            )
        }

        private fun inspectCodecInfo(info: MediaCodecInfo): List<VideoEncoderProfile> {
            val result = mutableListOf<VideoEncoderProfile>()
            for (mime in info.supportedTypes) {
                if (mime !in SUPPORTED_MIME_TYPES) continue
                val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
                val videoCaps = caps.videoCapabilities ?: continue

                val maxW = videoCaps.supportedWidths.upper
                val maxH = videoCaps.supportedHeights.upper
                val supports1080 = supportsAnyOrientation(videoCaps, 1920, 1080)
                val supports4k = supportsAnyOrientation(videoCaps, 3840, 2160)
                val supports60At1080 = supportsAnyOrientationAtRate(videoCaps, 1920, 1080, 60.0)
                val supports60At4k = supportsAnyOrientationAtRate(videoCaps, 3840, 2160, 60.0)

                val isHw = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                        !info.name.startsWith("c2.android.", ignoreCase = true)
                }

                result += VideoEncoderProfile(
                    codecName = info.name,
                    mimeType = mime,
                    isHardwareAccelerated = isHw,
                    maxWidth = maxW,
                    maxHeight = maxH,
                    supports1080p = supports1080,
                    supports4k = supports4k,
                    supports60FpsAt1080p = supports60At1080,
                    supports60FpsAt4k = supports60At4k,
                )
            }
            return result
        }

        private fun supportsAnyOrientation(
            caps: MediaCodecInfo.VideoCapabilities,
            w: Int,
            h: Int,
        ): Boolean = caps.isSizeSupported(w, h) || caps.isSizeSupported(h, w)

        private fun supportsAnyOrientationAtRate(
            caps: MediaCodecInfo.VideoCapabilities,
            w: Int,
            h: Int,
            fps: Double,
        ): Boolean = caps.areSizeAndRateSupported(w, h, fps) || caps.areSizeAndRateSupported(h, w, fps)
    }
}
