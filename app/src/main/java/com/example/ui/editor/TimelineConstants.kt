package com.example.ui.editor

import androidx.compose.ui.unit.dp

/**
 * Shared layout and zoom constraints for FrameFlow's custom multi-track NLE timeline.
 * Clamped strictly from 15.dp/s (overview zoom) to 320.dp/s (frame-accurate zoom).
 */
object TimelineConstants {
    const val BASE_DP_PER_SECOND = 80f
    const val MIN_DP_PER_SECOND = 15f
    const val MAX_DP_PER_SECOND = 320f

    const val MIN_ZOOM_SCALE = MIN_DP_PER_SECOND / BASE_DP_PER_SECOND // 0.1875f
    const val MAX_ZOOM_SCALE = MAX_DP_PER_SECOND / BASE_DP_PER_SECOND // 4.0f

    const val SCRUB_THROTTLE_MS = 40L
    const val SNAP_THRESHOLD_DP = 10f

    val RULER_HEIGHT = 24.dp
    val VIDEO_TRACK_HEIGHT = 56.dp
    val OVERLAY_TRACK_HEIGHT = 36.dp
    val AUDIO_TRACK_HEIGHT = 44.dp
    val TRACK_LANE_SPACING = 6.dp
    val CLIP_CORNER_RADIUS = 6.dp
    val TRIM_HANDLE_VISUAL_WIDTH = 10.dp

    fun dpPerSecondForZoom(zoomScale: Float): Float =
        (BASE_DP_PER_SECOND * zoomScale).coerceIn(MIN_DP_PER_SECOND, MAX_DP_PER_SECOND)
}

/**
 * Adaptive major/minor tick interval pair in milliseconds based on current dp/second zoom density.
 */
data class RulerTickSpec(
    val majorStepMs: Long,
    val minorStepMs: Long,
    val showFractionalSeconds: Boolean = false,
)

fun computeRulerTickSpec(dpPerSecond: Float): RulerTickSpec = when {
    dpPerSecond < 26f -> RulerTickSpec(majorStepMs = 10_000L, minorStepMs = 2_000L)
    dpPerSecond < 52f -> RulerTickSpec(majorStepMs = 5_000L, minorStepMs = 1_000L)
    dpPerSecond < 110f -> RulerTickSpec(majorStepMs = 2_000L, minorStepMs = 500L)
    dpPerSecond < 210f -> RulerTickSpec(majorStepMs = 1_000L, minorStepMs = 200L)
    else -> RulerTickSpec(majorStepMs = 500L, minorStepMs = 100L, showFractionalSeconds = true)
}

fun formatRulerTimestamp(timeMs: Long, showFractional: Boolean): String {
    val safeMs = timeMs.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1_000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return if (showFractional && (safeMs % 1_000L) != 0L) {
        val tenths = (safeMs % 1_000L) / 100L
        "%02d:%02d.%d".format(java.util.Locale.US, minutes, seconds, tenths)
    } else {
        "%02d:%02d".format(java.util.Locale.US, minutes, seconds)
    }
}
