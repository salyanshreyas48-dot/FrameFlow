package com.example.domain.model

import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.sin

enum class TextAlignMode(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
    ;

    companion object {
        fun fromNameOrDefault(name: String): TextAlignMode =
            entries.firstOrNull { it.name == name } ?: CENTER
    }
}

enum class TextFillMode(val label: String) {
    SOLID("Solid"),
    GRADIENT("Gradient"),
    ;

    companion object {
        fun fromNameOrDefault(name: String): TextFillMode =
            entries.firstOrNull { it.name == name } ?: SOLID
    }
}

enum class TextAnimationType(val label: String) {
    NONE("None"),
    TYPEWRITER("Typewriter"),
    FADE("Fade"),
    POP("Pop"),
    SLIDE_UP("Slide Up"),
    SLIDE_DOWN("Slide Down"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    BOUNCE("Bounce"),
    ZOOM_IN("Zoom In"),
    WAVE("Wave"),
    ;

    companion object {
        fun fromNameOrDefault(name: String): TextAnimationType =
            entries.firstOrNull { it.name == name } ?: NONE

        val IN_OUT_OPTIONS = listOf(
            NONE, TYPEWRITER, FADE, POP, SLIDE_UP, SLIDE_DOWN, SLIDE_LEFT, SLIDE_RIGHT, BOUNCE, ZOOM_IN,
        )

        val LOOP_OPTIONS = listOf(
            NONE, WAVE, BOUNCE, POP, FADE,
        )
    }
}

enum class TextPillPreset(val label: String) {
    NONE("None"),
    CLEAN_GLASS("Clean Glass"),
    SOLID_DARK("Solid Dark"),
    NEON_OUTLINE("Neon Outline"),
    HIGHLIGHT_MARKER("Marker"),
}

/**
 * Rich, non-destructive multi-layer typography specification for TEXT_OVERLAY clips.
 * Shared across live Compose rendering, Media3 BitmapOverlay export, Room persistence, and Undo snapshots.
 */
data class TextStyleSpec(
    val fontWeight: Int = 700, // 400 regular .. 700 bold
    val isItalic: Boolean = false,
    val letterSpacingEm: Float = 0.0f, // -0.08f .. 0.35f
    val lineHeightMultiplier: Float = 1.18f, // 0.85f .. 2.0f
    val textAlign: TextAlignMode = TextAlignMode.CENTER,
    val isAllCaps: Boolean = false,
    // Fill layer
    val fillMode: TextFillMode = TextFillMode.SOLID,
    val gradientStartArgb: Long = 0xFF00E5FFL,
    val gradientEndArgb: Long = 0xFF8B5CF6L,
    val gradientAngleDeg: Float = 0f,
    // Stroke / Outline layer
    val strokeEnabled: Boolean = false,
    val strokeColorArgb: Long = 0xFF000000L,
    val strokeWidthDp: Float = 2.0f,
    // Background Pill / Bubble layer
    val pillOpacity: Float = 0.80f,
    val pillCornerRadiusDp: Float = 14f,
    val pillPaddingHDp: Float = 18f,
    val pillPaddingVDp: Float = 10f,
    val pillBorderEnabled: Boolean = false,
    val pillBorderColorArgb: Long = 0xFF00E5FFL,
    // Drop shadow layer
    val shadowEnabled: Boolean = false,
    val shadowColorArgb: Long = 0xFF000000L,
    val shadowOffsetXDp: Float = 0f,
    val shadowOffsetYDp: Float = 4f,
    val shadowBlurDp: Float = 8f,
    val shadowOpacity: Float = 0.65f,
    // Outer glow layer
    val glowEnabled: Boolean = false,
    val glowColorArgb: Long = 0xFF00E5FFL,
    val glowIntensity: Float = 0.72f,
    val glowBlurDp: Float = 14f,
    // In / Out / Loop motion
    val animationIn: TextAnimationType = TextAnimationType.NONE,
    val animationInDurationMs: Long = 500L,
    val animationInEasing: EasingType = EasingType.EASE_OUT,
    val animationOut: TextAnimationType = TextAnimationType.NONE,
    val animationOutDurationMs: Long = 400L,
    val animationOutEasing: EasingType = EasingType.EASE_IN,
    val animationLoop: TextAnimationType = TextAnimationType.NONE,
    val animationLoopDurationMs: Long = 1200L,
) {
    val isBold: Boolean get() = fontWeight >= 600

    fun formattedText(rawText: String): String {
        val base = rawText.ifBlank { "Caption" }
        return if (isAllCaps) base.uppercase() else base
    }

    val hasActiveMotion: Boolean
        get() = animationIn != TextAnimationType.NONE ||
            animationOut != TextAnimationType.NONE ||
            animationLoop != TextAnimationType.NONE

    fun toJsonString(): String = TextStyleCodec.encode(this)

    fun applyPillPreset(preset: TextPillPreset): Pair<Boolean, Pair<Long, TextStyleSpec>> = when (preset) {
        TextPillPreset.NONE -> false to (0xCC0E1014L to copy(pillBorderEnabled = false))
        TextPillPreset.CLEAN_GLASS -> true to (
            0x66171A21L to copy(
                pillOpacity = 0.45f,
                pillCornerRadiusDp = 16f,
                pillPaddingHDp = 20f,
                pillPaddingVDp = 10f,
                pillBorderEnabled = true,
                pillBorderColorArgb = 0x4DFFFFFFL,
            )
            )
        TextPillPreset.SOLID_DARK -> true to (
            0xFF0E1014L to copy(
                pillOpacity = 0.94f,
                pillCornerRadiusDp = 12f,
                pillPaddingHDp = 18f,
                pillPaddingVDp = 10f,
                pillBorderEnabled = false,
            )
            )
        TextPillPreset.NEON_OUTLINE -> true to (
            0xB3000000L to copy(
                pillOpacity = 0.65f,
                pillCornerRadiusDp = 14f,
                pillPaddingHDp = 20f,
                pillPaddingVDp = 10f,
                pillBorderEnabled = true,
                pillBorderColorArgb = 0xFF00E5FFL,
                glowEnabled = true,
                glowColorArgb = 0xFF00E5FFL,
                glowIntensity = 0.55f,
            )
            )
        TextPillPreset.HIGHLIGHT_MARKER -> true to (
            0xFFFACC15L to copy(
                pillOpacity = 0.96f,
                pillCornerRadiusDp = 6f,
                pillPaddingHDp = 14f,
                pillPaddingVDp = 6f,
                pillBorderEnabled = false,
            )
            )
    }

    companion object {
        val CURATED_SWATCHES = listOf(
            0xFFF3F5F8L, // Studio White
            0xFF00E5FFL, // Electric Cyan
            0xFF8B5CF6L, // Violet
            0xFFFACC15L, // Marker Yellow
            0xFFF59E0BL, // Amber
            0xFF10B981L, // Emerald
            0xFFEF4444L, // Coral Red
            0xFFFF5A79L, // Neon Rose
            0xFF0E1014L, // Obsidian Black
            0xFF000000L, // Pure Black
        )
    }
}

data class EvaluatedTextFrame(
    val visibleCharCount: Int, // Int.MAX_VALUE when fully revealed
    val offsetXNorm: Float = 0f,
    val offsetYNorm: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val alpha: Float = 1f,
    val wavePhaseRad: Float = 0f,
    val isWaveActive: Boolean = false,
)

/**
 * Pure Kotlin evaluator combining In, Out, and Loop text animations at any clip-relative timestamp.
 */
object TextAnimationEvaluator {

    fun evaluate(
        clip: TimelineClip,
        clipLocalMs: Long,
    ): EvaluatedTextFrame {
        val style = clip.textStyle
        val durationMs = clip.durationMs.coerceAtLeast(1L)
        val localMs = clipLocalMs.coerceIn(0L, durationMs)
        val fullTextLen = style.formattedText(clip.overlayText).length.coerceAtLeast(1)

        var visibleChars = Int.MAX_VALUE
        var offsetX = 0f
        var offsetY = 0f
        var scaleX = 1f
        var scaleY = 1f
        var alpha = 1f
        var wavePhase = 0f
        var isWave = false

        // 1. Entrance animation
        if (style.animationIn != TextAnimationType.NONE && style.animationInDurationMs > 0L) {
            val inDur = style.animationInDurationMs.coerceAtMost(durationMs)
            if (localMs < inDur) {
                val rawT = (localMs.toFloat() / inDur.toFloat()).coerceIn(0f, 1f)
                val eased = KeyframeEvaluator.applyEasing(rawT, EasingCurve.forType(style.animationInEasing))
                when (style.animationIn) {
                    TextAnimationType.TYPEWRITER -> {
                        visibleChars = (rawT * fullTextLen).toInt().coerceIn(0, fullTextLen)
                    }
                    TextAnimationType.FADE -> {
                        alpha *= eased.coerceIn(0f, 1f)
                    }
                    TextAnimationType.POP -> {
                        val popCurve = KeyframeEvaluator.applyEasing(rawT, EasingCurve.OVERSHOOT)
                        scaleX *= (0.15f + 0.85f * popCurve).coerceAtLeast(0.05f)
                        scaleY *= (0.15f + 0.85f * popCurve).coerceAtLeast(0.05f)
                        alpha *= (rawT * 2.5f).coerceIn(0f, 1f)
                    }
                    TextAnimationType.ZOOM_IN -> {
                        val s = (1.65f - 0.65f * eased).coerceAtLeast(0.5f)
                        scaleX *= s
                        scaleY *= s
                        alpha *= eased.coerceIn(0f, 1f)
                    }
                    TextAnimationType.SLIDE_UP -> {
                        offsetY += (1f - eased) * 0.14f
                        alpha *= (rawT * 2f).coerceIn(0f, 1f)
                    }
                    TextAnimationType.SLIDE_DOWN -> {
                        offsetY -= (1f - eased) * 0.14f
                        alpha *= (rawT * 2f).coerceIn(0f, 1f)
                    }
                    TextAnimationType.SLIDE_LEFT -> {
                        offsetX += (1f - eased) * 0.22f
                        alpha *= (rawT * 2f).coerceIn(0f, 1f)
                    }
                    TextAnimationType.SLIDE_RIGHT -> {
                        offsetX -= (1f - eased) * 0.22f
                        alpha *= (rawT * 2f).coerceIn(0f, 1f)
                    }
                    TextAnimationType.BOUNCE -> {
                        val b = KeyframeEvaluator.applyEasing(rawT, EasingCurve.BOUNCE)
                        offsetY -= (1f - b) * 0.18f
                        alpha *= (rawT * 3f).coerceIn(0f, 1f)
                    }
                    TextAnimationType.WAVE -> {
                        isWave = true
                        wavePhase = rawT * (2f * PI.toFloat())
                    }
                    TextAnimationType.NONE -> Unit
                }
            }
        }

        // 2. Exit animation
        if (style.animationOut != TextAnimationType.NONE && style.animationOutDurationMs > 0L) {
            val outDur = style.animationOutDurationMs.coerceAtMost(durationMs)
            val remaining = durationMs - localMs
            if (remaining < outDur) {
                val rawT = ((outDur - remaining).toFloat() / outDur.toFloat()).coerceIn(0f, 1f)
                val eased = KeyframeEvaluator.applyEasing(rawT, EasingCurve.forType(style.animationOutEasing))
                when (style.animationOut) {
                    TextAnimationType.TYPEWRITER -> {
                        val charsLeft = ((1f - rawT) * fullTextLen).toInt().coerceIn(0, fullTextLen)
                        visibleChars = minOf(visibleChars, charsLeft)
                    }
                    TextAnimationType.FADE -> {
                        alpha *= (1f - eased).coerceIn(0f, 1f)
                    }
                    TextAnimationType.POP, TextAnimationType.ZOOM_IN -> {
                        val s = (1f - eased * 0.85f).coerceAtLeast(0.05f)
                        scaleX *= s
                        scaleY *= s
                        alpha *= (1f - eased).coerceIn(0f, 1f)
                    }
                    TextAnimationType.SLIDE_UP -> {
                        offsetY -= eased * 0.14f
                        alpha *= (1f - rawT * 1.4f).coerceIn(0f, 1f)
                    }
                    TextAnimationType.SLIDE_DOWN -> {
                        offsetY += eased * 0.14f
                        alpha *= (1f - rawT * 1.4f).coerceIn(0f, 1f)
                    }
                    TextAnimationType.SLIDE_LEFT -> {
                        offsetX -= eased * 0.22f
                        alpha *= (1f - rawT * 1.4f).coerceIn(0f, 1f)
                    }
                    TextAnimationType.SLIDE_RIGHT -> {
                        offsetX += eased * 0.22f
                        alpha *= (1f - rawT * 1.4f).coerceIn(0f, 1f)
                    }
                    TextAnimationType.BOUNCE -> {
                        val b = KeyframeEvaluator.applyEasing(rawT, EasingCurve.BOUNCE)
                        offsetY += b * 0.16f
                        alpha *= (1f - rawT).coerceIn(0f, 1f)
                    }
                    TextAnimationType.WAVE -> {
                        isWave = true
                        wavePhase = rawT * (2f * PI.toFloat())
                        alpha *= (1f - eased).coerceIn(0f, 1f)
                    }
                    TextAnimationType.NONE -> Unit
                }
            }
        }

        // 3. Continuous Loop animation
        if (style.animationLoop != TextAnimationType.NONE && style.animationLoopDurationMs > 0L) {
            val period = style.animationLoopDurationMs.coerceAtLeast(250L).toFloat()
            val phase = ((localMs % period.toLong()).toFloat() / period) * (2f * PI.toFloat())
            when (style.animationLoop) {
                TextAnimationType.WAVE -> {
                    isWave = true
                    wavePhase = phase
                }
                TextAnimationType.BOUNCE -> {
                    val bounce = kotlin.math.abs(sin(phase))
                    offsetY -= bounce * 0.025f
                }
                TextAnimationType.POP -> {
                    val pulse = 1f + sin(phase) * 0.06f
                    scaleX *= pulse
                    scaleY *= pulse
                }
                TextAnimationType.FADE -> {
                    alpha *= (0.72f + 0.28f * (0.5f + 0.5f * sin(phase)))
                }
                else -> Unit
            }
        }

        return EvaluatedTextFrame(
            visibleCharCount = visibleChars,
            offsetXNorm = offsetX,
            offsetYNorm = offsetY,
            scaleX = scaleX.coerceIn(0.05f, 3.0f),
            scaleY = scaleY.coerceIn(0.05f, 3.0f),
            alpha = alpha.coerceIn(0f, 1f),
            wavePhaseRad = wavePhase,
            isWaveActive = isWave,
        )
    }
}

object TextStyleCodec {
    fun encode(spec: TextStyleSpec): String {
        val obj = JSONObject()
        obj.put("fw", spec.fontWeight)
        obj.put("it", spec.isItalic)
        obj.put("ls", spec.letterSpacingEm.toDouble())
        obj.put("lh", spec.lineHeightMultiplier.toDouble())
        obj.put("al", spec.textAlign.name)
        obj.put("ac", spec.isAllCaps)
        obj.put("fm", spec.fillMode.name)
        obj.put("gs", spec.gradientStartArgb)
        obj.put("ge", spec.gradientEndArgb)
        obj.put("ga", spec.gradientAngleDeg.toDouble())
        obj.put("se", spec.strokeEnabled)
        obj.put("sc", spec.strokeColorArgb)
        obj.put("sw", spec.strokeWidthDp.toDouble())
        obj.put("po", spec.pillOpacity.toDouble())
        obj.put("pr", spec.pillCornerRadiusDp.toDouble())
        obj.put("ph", spec.pillPaddingHDp.toDouble())
        obj.put("pv", spec.pillPaddingVDp.toDouble())
        obj.put("pbe", spec.pillBorderEnabled)
        obj.put("pbc", spec.pillBorderColorArgb)
        obj.put("she", spec.shadowEnabled)
        obj.put("shc", spec.shadowColorArgb)
        obj.put("shx", spec.shadowOffsetXDp.toDouble())
        obj.put("shy", spec.shadowOffsetYDp.toDouble())
        obj.put("shb", spec.shadowBlurDp.toDouble())
        obj.put("sho", spec.shadowOpacity.toDouble())
        obj.put("ge2", spec.glowEnabled)
        obj.put("gc", spec.glowColorArgb)
        obj.put("gi", spec.glowIntensity.toDouble())
        obj.put("gb", spec.glowBlurDp.toDouble())
        obj.put("ai", spec.animationIn.name)
        obj.put("aid", spec.animationInDurationMs)
        obj.put("aie", spec.animationInEasing.name)
        obj.put("ao", spec.animationOut.name)
        obj.put("aod", spec.animationOutDurationMs)
        obj.put("aoe", spec.animationOutEasing.name)
        obj.put("alp", spec.animationLoop.name)
        obj.put("alpd", spec.animationLoopDurationMs)
        return obj.toString()
    }

    fun decode(json: String): TextStyleSpec {
        if (json.isBlank()) return TextStyleSpec()
        return runCatching {
            val obj = JSONObject(json)
            val d = TextStyleSpec()
            TextStyleSpec(
                fontWeight = obj.optInt("fw", d.fontWeight).coerceIn(300, 900),
                isItalic = obj.optBoolean("it", d.isItalic),
                letterSpacingEm = obj.optDouble("ls", d.letterSpacingEm.toDouble()).toFloat().coerceIn(-0.1f, 0.45f),
                lineHeightMultiplier = obj.optDouble("lh", d.lineHeightMultiplier.toDouble()).toFloat().coerceIn(0.8f, 2.2f),
                textAlign = TextAlignMode.fromNameOrDefault(obj.optString("al", d.textAlign.name)),
                isAllCaps = obj.optBoolean("ac", d.isAllCaps),
                fillMode = TextFillMode.fromNameOrDefault(obj.optString("fm", d.fillMode.name)),
                gradientStartArgb = obj.optLong("gs", d.gradientStartArgb),
                gradientEndArgb = obj.optLong("ge", d.gradientEndArgb),
                gradientAngleDeg = obj.optDouble("ga", d.gradientAngleDeg.toDouble()).toFloat(),
                strokeEnabled = obj.optBoolean("se", d.strokeEnabled),
                strokeColorArgb = obj.optLong("sc", d.strokeColorArgb),
                strokeWidthDp = obj.optDouble("sw", d.strokeWidthDp.toDouble()).toFloat().coerceIn(0.2f, 12f),
                pillOpacity = obj.optDouble("po", d.pillOpacity.toDouble()).toFloat().coerceIn(0f, 1f),
                pillCornerRadiusDp = obj.optDouble("pr", d.pillCornerRadiusDp.toDouble()).toFloat().coerceIn(0f, 48f),
                pillPaddingHDp = obj.optDouble("ph", d.pillPaddingHDp.toDouble()).toFloat().coerceIn(0f, 48f),
                pillPaddingVDp = obj.optDouble("pv", d.pillPaddingVDp.toDouble()).toFloat().coerceIn(0f, 36f),
                pillBorderEnabled = obj.optBoolean("pbe", d.pillBorderEnabled),
                pillBorderColorArgb = obj.optLong("pbc", d.pillBorderColorArgb),
                shadowEnabled = obj.optBoolean("she", d.shadowEnabled),
                shadowColorArgb = obj.optLong("shc", d.shadowColorArgb),
                shadowOffsetXDp = obj.optDouble("shx", d.shadowOffsetXDp.toDouble()).toFloat().coerceIn(-30f, 30f),
                shadowOffsetYDp = obj.optDouble("shy", d.shadowOffsetYDp.toDouble()).toFloat().coerceIn(-30f, 30f),
                shadowBlurDp = obj.optDouble("shb", d.shadowBlurDp.toDouble()).toFloat().coerceIn(0f, 32f),
                shadowOpacity = obj.optDouble("sho", d.shadowOpacity.toDouble()).toFloat().coerceIn(0f, 1f),
                glowEnabled = obj.optBoolean("ge2", d.glowEnabled),
                glowColorArgb = obj.optLong("gc", d.glowColorArgb),
                glowIntensity = obj.optDouble("gi", d.glowIntensity.toDouble()).toFloat().coerceIn(0f, 1f),
                glowBlurDp = obj.optDouble("gb", d.glowBlurDp.toDouble()).toFloat().coerceIn(0f, 36f),
                animationIn = TextAnimationType.fromNameOrDefault(obj.optString("ai", d.animationIn.name)),
                animationInDurationMs = obj.optLong("aid", d.animationInDurationMs).coerceIn(100L, 4000L),
                animationInEasing = EasingType.fromNameOrDefault(obj.optString("aie", d.animationInEasing.name)),
                animationOut = TextAnimationType.fromNameOrDefault(obj.optString("ao", d.animationOut.name)),
                animationOutDurationMs = obj.optLong("aod", d.animationOutDurationMs).coerceIn(100L, 4000L),
                animationOutEasing = EasingType.fromNameOrDefault(obj.optString("aoe", d.animationOutEasing.name)),
                animationLoop = TextAnimationType.fromNameOrDefault(obj.optString("alp", d.animationLoop.name)),
                animationLoopDurationMs = obj.optLong("alpd", d.animationLoopDurationMs).coerceIn(250L, 5000L),
            )
        }.getOrDefault(TextStyleSpec())
    }
}

/**
 * Helper to apply alpha multiplier to an ARGB Long color safely.
 */
fun applyAlphaToArgb(argb: Long, opacity: Float): Long {
    val a = (opacity.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
    val rgb = argb and 0x00FFFFFFL
    return ((a.toLong() shl 24) or rgb)
}
