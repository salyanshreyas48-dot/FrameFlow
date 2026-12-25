package com.example.domain.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class EffectCategory(val label: String) {
    TRENDING("Trending"),
    RETRO("Retro"),
    GLITCH("Glitch"),
    LIGHT("Light"),
    BLUR("Blur"),
}

enum class EffectType(
    val label: String,
    val category: EffectCategory,
    val shaderCode: Int,
    val isTrending: Boolean = false,
    val speedLabel: String = "Speed",
    val paramLabel: String = "Detail",
    val defaultIntensity: Float = 0.75f,
    val defaultSpeed: Float = 0.5f,
    val defaultParam: Float = 0.5f,
) {
    VHS_TRACKING(
        label = "VHS",
        category = EffectCategory.RETRO,
        shaderCode = 1,
        isTrending = true,
        speedLabel = "Jitter",
        paramLabel = "Scanlines",
        defaultIntensity = 0.78f,
        defaultSpeed = 0.55f,
        defaultParam = 0.60f,
    ),
    FILM_GRAIN(
        label = "Film Grain",
        category = EffectCategory.RETRO,
        shaderCode = 2,
        isTrending = true,
        speedLabel = "Rate",
        paramLabel = "Size",
        defaultIntensity = 0.58f,
        defaultSpeed = 0.65f,
        defaultParam = 0.45f,
    ),
    HALFTONE_CRT(
        label = "CRT",
        category = EffectCategory.RETRO,
        shaderCode = 3,
        isTrending = false,
        speedLabel = "Flicker",
        paramLabel = "Pitch",
        defaultIntensity = 0.72f,
        defaultSpeed = 0.40f,
        defaultParam = 0.55f,
    ),
    CHROMATIC_ABERRATION(
        label = "RGB Split",
        category = EffectCategory.GLITCH,
        shaderCode = 4,
        isTrending = true,
        speedLabel = "Pulse",
        paramLabel = "Angle",
        defaultIntensity = 0.70f,
        defaultSpeed = 0.35f,
        defaultParam = 0.25f,
    ),
    DIGITAL_GLITCH(
        label = "Glitch",
        category = EffectCategory.GLITCH,
        shaderCode = 5,
        isTrending = true,
        speedLabel = "Rate",
        paramLabel = "Slices",
        defaultIntensity = 0.72f,
        defaultSpeed = 0.68f,
        defaultParam = 0.55f,
    ),
    RIPPLE_WAVE(
        label = "Ripple",
        category = EffectCategory.GLITCH,
        shaderCode = 6,
        isTrending = false,
        speedLabel = "Speed",
        paramLabel = "Frequency",
        defaultIntensity = 0.62f,
        defaultSpeed = 0.55f,
        defaultParam = 0.50f,
    ),
    FISHEYE_LENS(
        label = "Fisheye",
        category = EffectCategory.GLITCH,
        shaderCode = 7,
        isTrending = false,
        speedLabel = "Breath",
        paramLabel = "FOV",
        defaultIntensity = 0.65f,
        defaultSpeed = 0.0f,
        defaultParam = 0.60f,
    ),
    MOTION_BLUR(
        label = "Motion Blur",
        category = EffectCategory.BLUR,
        shaderCode = 8,
        isTrending = true,
        speedLabel = "Stretch",
        paramLabel = "Angle",
        defaultIntensity = 0.58f,
        defaultSpeed = 0.45f,
        defaultParam = 0.0f,
    ),
    VIGNETTE_PRO(
        label = "Vignette Pro",
        category = EffectCategory.LIGHT,
        shaderCode = 9,
        isTrending = false,
        speedLabel = "Feather",
        paramLabel = "Roundness",
        defaultIntensity = 0.70f,
        defaultSpeed = 0.55f,
        defaultParam = 0.65f,
    ),
    GLOW_BLOOM(
        label = "Bloom",
        category = EffectCategory.LIGHT,
        shaderCode = 10,
        isTrending = true,
        speedLabel = "Radius",
        paramLabel = "Threshold",
        defaultIntensity = 0.72f,
        defaultSpeed = 0.60f,
        defaultParam = 0.48f,
    ),
    EDGE_NEON(
        label = "Edge Neon",
        category = EffectCategory.LIGHT,
        shaderCode = 11,
        isTrending = true,
        speedLabel = "Cycle",
        paramLabel = "Edge",
        defaultIntensity = 0.80f,
        defaultSpeed = 0.40f,
        defaultParam = 0.52f,
    ),
    ;

    companion object {
        fun fromNameOrNull(name: String): EffectType? =
            entries.firstOrNull { it.name == name }

        fun fromNameOrDefault(name: String): EffectType =
            entries.firstOrNull { it.name == name } ?: VHS_TRACKING

        fun forCategory(category: EffectCategory): List<EffectType> =
            if (category == EffectCategory.TRENDING) {
                entries.filter { it.isTrending }
            } else {
                entries.filter { it.category == category }
            }
    }
}

enum class TransitionCategory(val label: String) {
    BASIC("Basic"),
    MOVEMENT("Movement"),
    LIGHT("Light"),
    GLITCH("Glitch"),
}

/**
 * Parameterized, non-destructive GPU GLSL shader effect instance.
 * Can live on a single clip (`clip.effects`) or globally across the timeline (`timeline.globalEffects`).
 */
data class EffectSpec(
    val id: String = UUID.randomUUID().toString(),
    val type: EffectType,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 3_000L,
    val intensity: Float = type.defaultIntensity, // 0f..1f
    val speed: Float = type.defaultSpeed, // 0f..1f
    val param: Float = type.defaultParam, // 0f..1f shader-specific control
    val parameters: Map<String, Float> = emptyMap(),
    val intensityKeyframes: KeyframeTrack<Float> = KeyframeTrack(),
    val isGlobal: Boolean = false,
) {
    val durationMs: Long
        get() = (endTimeMs - startTimeMs).coerceAtLeast(0L)

    fun isActiveAt(timeMs: Long): Boolean =
        timeMs in startTimeMs..endTimeMs && intensity > 0.001f

    fun evaluateIntensityAt(timeMs: Long): Float {
        if (timeMs < startTimeMs || timeMs > endTimeMs) return 0f
        val localMs = (timeMs - startTimeMs).coerceIn(0L, durationMs.coerceAtLeast(1L))
        return if (intensityKeyframes.isNotEmpty) {
            KeyframeEvaluator.evaluate(intensityKeyframes, localMs, intensity).coerceIn(0f, 1f)
        } else {
            intensity.coerceIn(0f, 1f)
        }
    }

    fun resolvedParam(key: String, fallback: Float): Float =
        parameters[key] ?: fallback

    companion object {
        const val PARAM_SPEED = "speed"
        const val PARAM_DETAIL = "detail"
    }
}

object EffectSpecCodec {
    fun encodeList(effects: List<EffectSpec>): String {
        if (effects.isEmpty()) return ""
        val array = JSONArray()
        effects.forEach { array.put(encodeOne(it)) }
        return array.toString()
    }

    fun decodeList(json: String): List<EffectSpec> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    decodeOne(obj)?.let(this::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeOne(spec: EffectSpec): JSONObject = JSONObject().apply {
        put("id", spec.id)
        put("t", spec.type.name)
        put("s", spec.startTimeMs)
        put("e", spec.endTimeMs)
        put("i", spec.intensity.toDouble())
        put("sp", spec.speed.toDouble())
        put("p", spec.param.toDouble())
        put("g", spec.isGlobal)
        if (spec.parameters.isNotEmpty()) {
            val paramsObj = JSONObject()
            spec.parameters.forEach { (k, v) -> paramsObj.put(k, v.toDouble()) }
            put("pm", paramsObj)
        }
        if (spec.intensityKeyframes.isNotEmpty) {
            val kfArray = JSONArray()
            spec.intensityKeyframes.keyframes.forEach { pt ->
                kfArray.put(
                    JSONObject().apply {
                        put("ms", pt.timeOffsetMs)
                        put("v", pt.value.toDouble())
                        put("et", pt.easing.type.name)
                        put("x1", pt.easing.x1.toDouble())
                        put("y1", pt.easing.y1.toDouble())
                        put("x2", pt.easing.x2.toDouble())
                        put("y2", pt.easing.y2.toDouble())
                    },
                )
            }
            put("kf", kfArray)
        }
    }

    fun decodeOne(obj: JSONObject): EffectSpec? {
        val type = EffectType.fromNameOrNull(obj.optString("t")) ?: return null
        val params = mutableMapOf<String, Float>()
        obj.optJSONObject("pm")?.let { pm ->
            val keys = pm.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                params[key] = pm.optDouble(key, 0.0).toFloat()
            }
        }
        val kfPoints = mutableListOf<Keyframe<Float>>()
        obj.optJSONArray("kf")?.let { arr ->
            for (i in 0 until arr.length()) {
                val k = arr.optJSONObject(i) ?: continue
                val et = EasingType.fromNameOrDefault(k.optString("et", EasingType.LINEAR.name))
                val easing = EasingCurve(
                    type = et,
                    x1 = k.optDouble("x1", 0.0).toFloat(),
                    y1 = k.optDouble("y1", 0.0).toFloat(),
                    x2 = k.optDouble("x2", 1.0).toFloat(),
                    y2 = k.optDouble("y2", 1.0).toFloat(),
                )
                kfPoints.add(
                    Keyframe(
                        timeOffsetMs = k.optLong("ms", 0L).coerceAtLeast(0L),
                        value = k.optDouble("v", type.defaultIntensity.toDouble()).toFloat().coerceIn(0f, 1f),
                        easing = easing,
                    ),
                )
            }
        }
        val start = obj.optLong("s", 0L).coerceAtLeast(0L)
        val end = obj.optLong("e", start + 3_000L).coerceAtLeast(start)
        return EffectSpec(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            type = type,
            startTimeMs = start,
            endTimeMs = end,
            intensity = obj.optDouble("i", type.defaultIntensity.toDouble()).toFloat().coerceIn(0f, 1f),
            speed = obj.optDouble("sp", type.defaultSpeed.toDouble()).toFloat().coerceIn(0f, 1f),
            param = obj.optDouble("p", type.defaultParam.toDouble()).toFloat().coerceIn(0f, 1f),
            parameters = params,
            intensityKeyframes = KeyframeTrack(kfPoints.sortedBy { it.timeOffsetMs }),
            isGlobal = obj.optBoolean("g", false),
        )
    }
}
