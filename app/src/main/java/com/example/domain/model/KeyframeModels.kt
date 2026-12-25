package com.example.domain.model

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

enum class KeyframeProperty(val label: String, val shortLabel: String) {
    POSITION_X("Position X", "Pos X"),
    POSITION_Y("Position Y", "Pos Y"),
    SCALE("Scale", "Scale"),
    ROTATION("Rotation", "Rotate"),
    OPACITY("Opacity", "Opacity"),
    VOLUME("Volume", "Volume"),
    BLUR("Blur", "Blur"),
}

enum class EasingType(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    EASE_IN_OUT("Smooth"),
    SNAPPY("Snappy"),
    BOUNCE("Bounce"),
    OVERSHOOT("Overshoot"),
    CUSTOM_BEZIER("Custom"),
    ;

    companion object {
        fun fromNameOrDefault(name: String): EasingType =
            entries.firstOrNull { it.name == name } ?: LINEAR
    }
}

data class EasingCurve(
    val type: EasingType = EasingType.LINEAR,
    val x1: Float = 0.0f,
    val y1: Float = 0.0f,
    val x2: Float = 1.0f,
    val y2: Float = 1.0f,
) {
    companion object {
        val LINEAR = EasingCurve(EasingType.LINEAR, 0.0f, 0.0f, 1.0f, 1.0f)
        val EASE_IN = EasingCurve(EasingType.EASE_IN, 0.42f, 0.0f, 1.0f, 1.0f)
        val EASE_OUT = EasingCurve(EasingType.EASE_OUT, 0.0f, 0.0f, 0.58f, 1.0f)
        val SMOOTH = EasingCurve(EasingType.EASE_IN_OUT, 0.42f, 0.0f, 0.58f, 1.0f)
        val SNAPPY = EasingCurve(EasingType.SNAPPY, 0.16f, 0.96f, 0.24f, 1.0f)
        val BOUNCE = EasingCurve(EasingType.BOUNCE, 0.34f, 1.35f, 0.64f, 1.0f)
        val OVERSHOOT = EasingCurve(EasingType.OVERSHOOT, 0.34f, 1.56f, 0.64f, 1.0f)

        val EDITOR_PRESETS = listOf(LINEAR, SMOOTH, SNAPPY, BOUNCE, OVERSHOOT)

        fun forType(type: EasingType): EasingCurve = when (type) {
            EasingType.LINEAR -> LINEAR
            EasingType.EASE_IN -> EASE_IN
            EasingType.EASE_OUT -> EASE_OUT
            EasingType.EASE_IN_OUT -> SMOOTH
            EasingType.SNAPPY -> SNAPPY
            EasingType.BOUNCE -> BOUNCE
            EasingType.OVERSHOOT -> OVERSHOOT
            EasingType.CUSTOM_BEZIER -> SMOOTH.copy(type = EasingType.CUSTOM_BEZIER)
        }
    }
}

data class Keyframe<T>(
    val timeOffsetMs: Long,
    val value: T,
    val easing: EasingCurve = EasingCurve.LINEAR,
)

data class KeyframeTrack<T>(
    val keyframes: List<Keyframe<T>> = emptyList(),
) {
    val isEmpty: Boolean get() = keyframes.isEmpty()
    val isNotEmpty: Boolean get() = keyframes.isNotEmpty()
    val size: Int get() = keyframes.size

    fun sorted(): KeyframeTrack<T> = copy(keyframes = keyframes.sortedBy { it.timeOffsetMs })

    fun findNear(timeOffsetMs: Long, toleranceMs: Long = KEYFRAME_SNAP_TOLERANCE_MS): Keyframe<T>? =
        keyframes.minByOrNull { abs(it.timeOffsetMs - timeOffsetMs) }
            ?.takeIf { abs(it.timeOffsetMs - timeOffsetMs) <= toleranceMs }

    fun upsert(timeOffsetMs: Long, value: T, easing: EasingCurve? = null, toleranceMs: Long = KEYFRAME_SNAP_TOLERANCE_MS): KeyframeTrack<T> {
        val safeOffset = timeOffsetMs.coerceAtLeast(0L)
        val existing = findNear(safeOffset, toleranceMs)
        val updatedList = if (existing != null) {
            keyframes.map { kf ->
                if (kf.timeOffsetMs == existing.timeOffsetMs) {
                    kf.copy(value = value, easing = easing ?: kf.easing)
                } else {
                    kf
                }
            }
        } else {
            keyframes + Keyframe(safeOffset, value, easing ?: EasingCurve.SMOOTH)
        }
        return KeyframeTrack(updatedList.sortedBy { it.timeOffsetMs })
    }

    fun removeNear(timeOffsetMs: Long, toleranceMs: Long = KEYFRAME_SNAP_TOLERANCE_MS): KeyframeTrack<T> {
        val target = findNear(timeOffsetMs, toleranceMs) ?: return this
        return KeyframeTrack(keyframes.filterNot { it.timeOffsetMs == target.timeOffsetMs })
    }

    fun updateEasingNear(timeOffsetMs: Long, easing: EasingCurve, toleranceMs: Long = KEYFRAME_SNAP_TOLERANCE_MS): KeyframeTrack<T> {
        if (keyframes.isEmpty()) return this
        val target = findNear(timeOffsetMs, toleranceMs)
            ?: keyframes.lastOrNull { it.timeOffsetMs <= timeOffsetMs }
            ?: keyframes.first()
        return KeyframeTrack(
            keyframes.map { kf ->
                if (kf.timeOffsetMs == target.timeOffsetMs) kf.copy(easing = easing) else kf
            },
        )
    }

    companion object {
        const val KEYFRAME_SNAP_TOLERANCE_MS = 45L
    }
}

data class ClipKeyframes(
    val positionX: KeyframeTrack<Float> = KeyframeTrack(),
    val positionY: KeyframeTrack<Float> = KeyframeTrack(),
    val scale: KeyframeTrack<Float> = KeyframeTrack(),
    val rotation: KeyframeTrack<Float> = KeyframeTrack(),
    val opacity: KeyframeTrack<Float> = KeyframeTrack(),
    val volume: KeyframeTrack<Float> = KeyframeTrack(),
    val blur: KeyframeTrack<Float> = KeyframeTrack(),
) {
    val hasAnyKeyframe: Boolean
        get() = positionX.isNotEmpty ||
            positionY.isNotEmpty ||
            scale.isNotEmpty ||
            rotation.isNotEmpty ||
            opacity.isNotEmpty ||
            volume.isNotEmpty ||
            blur.isNotEmpty

    fun trackFor(property: KeyframeProperty): KeyframeTrack<Float> = when (property) {
        KeyframeProperty.POSITION_X -> positionX
        KeyframeProperty.POSITION_Y -> positionY
        KeyframeProperty.SCALE -> scale
        KeyframeProperty.ROTATION -> rotation
        KeyframeProperty.OPACITY -> opacity
        KeyframeProperty.VOLUME -> volume
        KeyframeProperty.BLUR -> blur
    }

    fun withTrack(property: KeyframeProperty, track: KeyframeTrack<Float>): ClipKeyframes = when (property) {
        KeyframeProperty.POSITION_X -> copy(positionX = track)
        KeyframeProperty.POSITION_Y -> copy(positionY = track)
        KeyframeProperty.SCALE -> copy(scale = track)
        KeyframeProperty.ROTATION -> copy(rotation = track)
        KeyframeProperty.OPACITY -> copy(opacity = track)
        KeyframeProperty.VOLUME -> copy(volume = track)
        KeyframeProperty.BLUR -> copy(blur = track)
    }

    /**
     * Distinct clip-relative timestamps sorted ascending, grouping markers within tolerance.
     */
    fun distinctTimestampsMs(toleranceMs: Long = KeyframeTrack.KEYFRAME_SNAP_TOLERANCE_MS): List<Long> {
        val raw = buildList {
            positionX.keyframes.forEach { add(it.timeOffsetMs) }
            positionY.keyframes.forEach { add(it.timeOffsetMs) }
            scale.keyframes.forEach { add(it.timeOffsetMs) }
            rotation.keyframes.forEach { add(it.timeOffsetMs) }
            opacity.keyframes.forEach { add(it.timeOffsetMs) }
            volume.keyframes.forEach { add(it.timeOffsetMs) }
            blur.keyframes.forEach { add(it.timeOffsetMs) }
        }.sorted()
        if (raw.isEmpty()) return emptyList()
        val grouped = mutableListOf(raw.first())
        for (i in 1 until raw.size) {
            if (raw[i] - grouped.last() > toleranceMs) {
                grouped.add(raw[i])
            }
        }
        return grouped
    }

    fun hasKeyframeNear(
        timeOffsetMs: Long,
        toleranceMs: Long = KeyframeTrack.KEYFRAME_SNAP_TOLERANCE_MS,
    ): Boolean = distinctTimestampsMs(toleranceMs).any { abs(it - timeOffsetMs) <= toleranceMs }

    fun removeAllNear(
        timeOffsetMs: Long,
        toleranceMs: Long = KeyframeTrack.KEYFRAME_SNAP_TOLERANCE_MS,
    ): ClipKeyframes = copy(
        positionX = positionX.removeNear(timeOffsetMs, toleranceMs),
        positionY = positionY.removeNear(timeOffsetMs, toleranceMs),
        scale = scale.removeNear(timeOffsetMs, toleranceMs),
        rotation = rotation.removeNear(timeOffsetMs, toleranceMs),
        opacity = opacity.removeNear(timeOffsetMs, toleranceMs),
        volume = volume.removeNear(timeOffsetMs, toleranceMs),
        blur = blur.removeNear(timeOffsetMs, toleranceMs),
    )

    fun toJsonString(): String = KeyframeCodec.encode(this)
}

data class EvaluatedClipState(
    val positionX: Float,
    val positionY: Float,
    val scale: Float,
    val rotationDeg: Float,
    val opacity: Float,
    val volume: Float,
    val blur: Float,
)

/**
 * Pure Kotlin mathematically exact Keyframe interpolator supporting Linear,
 * EaseIn/Out/InOut, Bounce, Overshoot, and custom Cubic Bezier curves.
 */
object KeyframeEvaluator {

    fun evaluate(
        track: KeyframeTrack<Float>,
        timeMs: Long,
        fallback: Float = 0f,
    ): Float = evaluate(
        track = track,
        timeMs = timeMs,
        fallback = fallback,
        lerp = { a, b, t -> a + (b - a) * t },
    )

    fun <T> evaluate(
        track: KeyframeTrack<T>,
        timeMs: Long,
        fallback: T,
        lerp: (T, T, Float) -> T,
    ): T {
        val frames = track.keyframes
        if (frames.isEmpty()) return fallback
        if (frames.size == 1) return frames[0].value

        val sorted = if (isSorted(frames)) frames else frames.sortedBy { it.timeOffsetMs }
        if (timeMs <= sorted.first().timeOffsetMs) return sorted.first().value
        if (timeMs >= sorted.last().timeOffsetMs) return sorted.last().value

        for (i in 0 until sorted.lastIndex) {
            val from = sorted[i]
            val to = sorted[i + 1]
            if (timeMs in from.timeOffsetMs..to.timeOffsetMs) {
                val span = (to.timeOffsetMs - from.timeOffsetMs).coerceAtLeast(1L)
                val linearT = ((timeMs - from.timeOffsetMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val easedT = applyEasing(linearT, from.easing)
                return lerp(from.value, to.value, easedT)
            }
        }
        return sorted.last().value
    }

    fun evaluateClipState(
        clip: TimelineClip,
        clipLocalMs: Long,
    ): EvaluatedClipState {
        val clampedLocalMs = clipLocalMs.coerceIn(0L, clip.durationMs.coerceAtLeast(0L))
        val kf = clip.keyframes
        return EvaluatedClipState(
            positionX = evaluate(kf.positionX, clampedLocalMs, clip.overlayPosX).coerceIn(0.0f, 1.0f),
            positionY = evaluate(kf.positionY, clampedLocalMs, clip.overlayPosY).coerceIn(0.0f, 1.0f),
            scale = evaluate(kf.scale, clampedLocalMs, clip.overlayScale).coerceIn(0.1f, 5.0f),
            rotationDeg = evaluate(kf.rotation, clampedLocalMs, clip.overlayRotationDeg),
            opacity = evaluate(kf.opacity, clampedLocalMs, clip.opacity).coerceIn(0.0f, 1.0f),
            volume = evaluate(kf.volume, clampedLocalMs, clip.effectiveVolume).coerceIn(0.0f, 2.0f),
            blur = evaluate(kf.blur, clampedLocalMs, clip.blur).coerceIn(0.0f, 1.0f),
        )
    }

    fun applyEasing(t: Float, curve: EasingCurve): Float {
        val x = t.coerceIn(0f, 1f)
        return when (curve.type) {
            EasingType.LINEAR -> x
            EasingType.BOUNCE -> evaluateBounce(x, curve)
            else -> evaluateCubicBezier(x, curve.x1, curve.y1, curve.x2, curve.y2)
        }
    }

    /**
     * Damped bounce easing blended gracefully with custom bezier overshoot intensity.
     */
    private fun evaluateBounce(t: Float, curve: EasingCurve): Float {
        val n1 = 7.5625f
        val d1 = 2.75f
        val bounce = when {
            t < 1f / d1 -> n1 * t * t
            t < 2f / d1 -> {
                val u = t - 1.5f / d1
                n1 * u * u + 0.75f
            }
            t < 2.5f / d1 -> {
                val u = t - 2.25f / d1
                n1 * u * u + 0.9375f
            }
            else -> {
                val u = t - 2.625f / d1
                n1 * u * u + 0.984375f
            }
        }
        return if (curve.y1 > 1.0f) {
            val scale = (curve.y1 - 1.0f).coerceIn(0f, 1f)
            bounce + (evaluateCubicBezier(t, curve.x1, curve.y1, curve.x2, curve.y2) - bounce) * (scale * 0.25f)
        } else {
            bounce
        }
    }

    /**
     * Solves cubic Bezier B_x(u) = t using Newton-Raphson with bisection safeguard,
     * then returns B_y(u). Allows y1/y2 outside [0..1] for genuine Overshoot curves.
     */
    fun evaluateCubicBezier(
        t: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
    ): Float {
        val targetX = t.coerceIn(0f, 1f)
        if (targetX <= 0f) return 0f
        if (targetX >= 1f) return 1f
        val cx1 = x1.coerceIn(0f, 1f)
        val cx2 = x2.coerceIn(0f, 1f)
        if (cx1 == y1 && cx2 == y2) return targetX

        var u = targetX
        var lo = 0f
        var hi = 1f
        for (iter in 0 until 12) {
            val bx = sampleBezier(u, cx1, cx2)
            val err = bx - targetX
            if (abs(err) < 1e-5f) break
            if (err < 0f) lo = u else hi = u
            val dx = sampleBezierDerivative(u, cx1, cx2)
            val newton = if (abs(dx) > 1e-5f) u - err / dx else (lo + hi) * 0.5f
            u = if (newton in lo..hi) newton else (lo + hi) * 0.5f
        }
        return sampleBezier(u, y1, y2)
    }

    private fun sampleBezier(u: Float, p1: Float, p2: Float): Float {
        val inv = 1f - u
        return 3f * inv * inv * u * p1 + 3f * inv * u * u * p2 + u * u * u
    }

    private fun sampleBezierDerivative(u: Float, p1: Float, p2: Float): Float {
        val inv = 1f - u
        return 3f * inv * inv * p1 + 6f * inv * u * (p2 - p1) + 3f * u * u * (1f - p2)
    }

    private fun <T> isSorted(list: List<Keyframe<T>>): Boolean {
        for (i in 0 until list.lastIndex) {
            if (list[i].timeOffsetMs > list[i + 1].timeOffsetMs) return false
        }
        return true
    }
}

object KeyframeCodec {

    fun encode(keyframes: ClipKeyframes): String {
        if (!keyframes.hasAnyKeyframe) return ""
        val root = JSONObject()
        putTrack(root, "positionX", keyframes.positionX)
        putTrack(root, "positionY", keyframes.positionY)
        putTrack(root, "scale", keyframes.scale)
        putTrack(root, "rotation", keyframes.rotation)
        putTrack(root, "opacity", keyframes.opacity)
        putTrack(root, "volume", keyframes.volume)
        putTrack(root, "blur", keyframes.blur)
        return root.toString()
    }

    fun decode(json: String): ClipKeyframes {
        if (json.isBlank()) return ClipKeyframes()
        return runCatching {
            val root = JSONObject(json)
            ClipKeyframes(
                positionX = readTrack(root, "positionX"),
                positionY = readTrack(root, "positionY"),
                scale = readTrack(root, "scale"),
                rotation = readTrack(root, "rotation"),
                opacity = readTrack(root, "opacity"),
                volume = readTrack(root, "volume"),
                blur = readTrack(root, "blur"),
            )
        }.getOrDefault(ClipKeyframes())
    }

    private fun putTrack(root: JSONObject, key: String, track: KeyframeTrack<Float>) {
        if (track.isEmpty) return
        val arr = JSONArray()
        track.keyframes.sortedBy { it.timeOffsetMs }.forEach { kf ->
            val obj = JSONObject()
            obj.put("t", kf.timeOffsetMs)
            obj.put("v", kf.value.toDouble())
            val e = kf.easing
            if (e.type != EasingType.LINEAR) {
                obj.put("et", e.type.name)
                obj.put("x1", e.x1.toDouble())
                obj.put("y1", e.y1.toDouble())
                obj.put("x2", e.x2.toDouble())
                obj.put("y2", e.y2.toDouble())
            }
            arr.put(obj)
        }
        root.put(key, arr)
    }

    private fun readTrack(root: JSONObject, key: String): KeyframeTrack<Float> {
        val arr = root.optJSONArray(key) ?: return KeyframeTrack()
        val list = ArrayList<Keyframe<Float>>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val t = obj.optLong("t", 0L).coerceAtLeast(0L)
            val v = obj.optDouble("v", 0.0).toFloat()
            val etName = obj.optString("et", EasingType.LINEAR.name)
            val et = EasingType.fromNameOrDefault(etName)
            val defaults = EasingCurve.forType(et)
            val easing = EasingCurve(
                type = et,
                x1 = obj.optDouble("x1", defaults.x1.toDouble()).toFloat().coerceIn(0f, 1f),
                y1 = obj.optDouble("y1", defaults.y1.toDouble()).toFloat().coerceIn(-0.6f, 1.8f),
                x2 = obj.optDouble("x2", defaults.x2.toDouble()).toFloat().coerceIn(0f, 1f),
                y2 = obj.optDouble("y2", defaults.y2.toDouble()).toFloat().coerceIn(-0.6f, 1.8f),
            )
            list.add(Keyframe(timeOffsetMs = t, value = v, easing = easing))
        }
        return KeyframeTrack(list.sortedBy { it.timeOffsetMs })
    }
}
