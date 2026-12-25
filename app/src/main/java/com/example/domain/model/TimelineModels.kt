package com.example.domain.model

enum class AspectRatioPreset(
    val ratioLabel: String,
    val widthPx: Int,
    val heightPx: Int,
    val presetSubtitle: String,
) {
    PORTRAIT_9_16("9:16", 1080, 1920, "Vertical"),
    LANDSCAPE_16_9("16:9", 1920, 1080, "Widescreen"),
    SQUARE_1_1("1:1", 1080, 1080, "Square"),
    PORTRAIT_4_5("4:5", 1080, 1350, "Editorial"),
    ;

    val aspectFloat: Float
        get() = widthPx.toFloat() / heightPx.toFloat()

    companion object {
        fun fromNameOrDefault(name: String): AspectRatioPreset =
            entries.firstOrNull { it.name == name } ?: PORTRAIT_9_16
    }
}

enum class FrameRatePreset(
    val fps: Int,
    val label: String,
) {
    FPS_24(24, "24 fps"),
    FPS_30(30, "30 fps"),
    FPS_60(60, "60 fps"),
    ;

    companion object {
        fun fromFpsOrDefault(fps: Int): FrameRatePreset =
            entries.firstOrNull { it.fps == fps } ?: FPS_30
    }
}

enum class TrackType {
    VIDEO,
    AUDIO,
    OVERLAY,
}

enum class ClipKind {
    MEDIA,
    TEXT_OVERLAY,
    PIP_IMAGE_OVERLAY,
}

enum class OverlayFontFamily(val label: String) {
    SANS("Sans"),
    DISPLAY("Display"),
    MONO("Mono"),
    SERIF("Serif"),
    HANDWRITTEN("Script"),
    ;

    companion object {
        fun fromNameOrDefault(name: String): OverlayFontFamily =
            entries.firstOrNull { it.name == name } ?: DISPLAY
    }
}

enum class TransitionType(
    val label: String,
    val category: TransitionCategory = TransitionCategory.BASIC,
    val shaderCode: Int = 0,
) {
    CUT("Cut", TransitionCategory.BASIC, 0),
    CROSS_DISSOLVE("Dissolve", TransitionCategory.BASIC, 1),
    DIP_TO_BLACK("Dip Black", TransitionCategory.BASIC, 2),
    DIP_TO_WHITE("Dip White", TransitionCategory.LIGHT, 3),
    WIPE_LEFT("Wipe", TransitionCategory.BASIC, 4),
    SPLIT_REVEAL("Split", TransitionCategory.BASIC, 5),
    SLIDE_LEFT("Slide L", TransitionCategory.MOVEMENT, 6),
    SLIDE_RIGHT("Slide R", TransitionCategory.MOVEMENT, 7),
    SLIDE_UP("Slide Up", TransitionCategory.MOVEMENT, 8),
    SLIDE_DOWN("Slide Dn", TransitionCategory.MOVEMENT, 9),
    ZOOM_IN("Zoom In", TransitionCategory.MOVEMENT, 10),
    CROSS_ZOOM("Cross Zoom", TransitionCategory.MOVEMENT, 11),
    SPIN_SWIRL("Swirl", TransitionCategory.MOVEMENT, 12),
    WHIP_PAN("Whip Pan", TransitionCategory.LIGHT, 13),
    FLASH_GLOW("Flash Glow", TransitionCategory.LIGHT, 14),
    GLITCH_TRANSITION("RGB Cut", TransitionCategory.GLITCH, 15),
    ;

    companion object {
        fun fromNameOrDefault(name: String): TransitionType =
            entries.firstOrNull { it.name == name } ?: CUT

        fun forCategory(category: TransitionCategory): List<TransitionType> =
            entries.filter { it.category == category }
    }
}

enum class ShaderPreset(val label: String, val shaderCode: Int) {
    NONE("None", 0),
    WARM_FILM("Warm Film", 1),
    CYBER_TEAL("Cyan Teal", 2),
    VIGNETTE("Vignette", 3),
    MONO_NOIR("Noir Mono", 4),
    ;

    companion object {
        fun fromNameOrDefault(name: String): ShaderPreset =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

enum class SpeedCurvePreset(val label: String) {
    NONE("None"),
    MONTAGE("Montage"),
    BULLET("Bullet"),
    JUMP_CUT("Jump Cut"),
    SMOOTH_OUT("Smooth Out"),
    CUSTOM("Custom"),
    ;

    companion object {
        fun fromNameOrDefault(name: String): SpeedCurvePreset =
            entries.firstOrNull { it.name == name } ?: NONE

        fun defaultPointsFor(preset: SpeedCurvePreset): List<SpeedCurvePoint> = when (preset) {
            NONE, CUSTOM -> listOf(
                SpeedCurvePoint(0.0f, 1.0f),
                SpeedCurvePoint(0.25f, 1.0f),
                SpeedCurvePoint(0.50f, 1.0f),
                SpeedCurvePoint(0.75f, 1.0f),
                SpeedCurvePoint(1.0f, 1.0f),
            )

            MONTAGE -> listOf(
                SpeedCurvePoint(0.0f, 1.2f),
                SpeedCurvePoint(0.28f, 3.2f),
                SpeedCurvePoint(0.52f, 0.5f),
                SpeedCurvePoint(0.76f, 2.8f),
                SpeedCurvePoint(1.0f, 1.0f),
            )

            BULLET -> listOf(
                SpeedCurvePoint(0.0f, 2.4f),
                SpeedCurvePoint(0.22f, 0.35f),
                SpeedCurvePoint(0.50f, 0.25f),
                SpeedCurvePoint(0.78f, 0.45f),
                SpeedCurvePoint(1.0f, 2.8f),
            )

            JUMP_CUT -> listOf(
                SpeedCurvePoint(0.0f, 1.0f),
                SpeedCurvePoint(0.32f, 4.2f),
                SpeedCurvePoint(0.50f, 0.6f),
                SpeedCurvePoint(0.72f, 4.0f),
                SpeedCurvePoint(1.0f, 1.0f),
            )

            SMOOTH_OUT -> listOf(
                SpeedCurvePoint(0.0f, 2.6f),
                SpeedCurvePoint(0.25f, 1.8f),
                SpeedCurvePoint(0.50f, 1.1f),
                SpeedCurvePoint(0.75f, 0.65f),
                SpeedCurvePoint(1.0f, 0.4f),
            )
        }
    }
}

data class SpeedCurvePoint(
    val x: Float, // normalized timeline position 0f..1f
    val speed: Float, // 0.2f..5.0f
)

object SpeedCurveCodec {
    fun encode(points: List<SpeedCurvePoint>): String =
        points.joinToString(";") { "${"%.3f".format(java.util.Locale.US, it.x)},${"%.3f".format(java.util.Locale.US, it.speed)}" }

    fun decode(raw: String): List<SpeedCurvePoint> {
        if (raw.isBlank()) return SpeedCurvePreset.defaultPointsFor(SpeedCurvePreset.NONE)
        val parsed = raw.split(";").mapNotNull { token ->
            val parts = token.split(",")
            if (parts.size != 2) return@mapNotNull null
            val x = parts[0].toFloatOrNull() ?: return@mapNotNull null
            val s = parts[1].toFloatOrNull() ?: return@mapNotNull null
            SpeedCurvePoint(x.coerceIn(0f, 1f), s.coerceIn(0.2f, 5.0f))
        }.sortedBy { it.x }
        return if (parsed.size >= 2) parsed else SpeedCurvePreset.defaultPointsFor(SpeedCurvePreset.NONE)
    }
}

enum class ColorAdjustParam(val label: String) {
    EXPOSURE("Exposure"),
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    SATURATION("Saturation"),
    HIGHLIGHTS("Highlights"),
    SHADOWS("Shadows"),
    TEMP("Temp"),
    TINT("Tint"),
    SHARPNESS("Sharpness"),
    VIGNETTE("Vignette"),
}

data class TimelineProject(
    val id: Long,
    val title: String,
    val aspectRatio: AspectRatioPreset,
    val targetFps: FrameRatePreset,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val playheadMs: Long,
    val durationMs: Long,
    val trackCount: Int,
    val clipCount: Int,
)

data class TimelineClip(
    val id: Long,
    val projectId: Long,
    val trackId: Long,
    val sourceUri: String,
    val displayName: String,
    val startTimeMs: Long,
    val durationMs: Long,
    val sourceDurationMs: Long,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val speed: Float,
    val volume: Float,
    val orderIndex: Int,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val clipKind: ClipKind = ClipKind.MEDIA,
    val overlayText: String = "",
    val overlayFontFamily: OverlayFontFamily = OverlayFontFamily.DISPLAY,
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
    val shaderPreset: ShaderPreset = ShaderPreset.NONE,
    val shaderIntensity: Float = 0.75f,
    val isMuted: Boolean = false,
    val keepPitch: Boolean = true,
    val speedCurvePreset: SpeedCurvePreset = SpeedCurvePreset.NONE,
    val speedCurvePoints: String = "",
    val exposure: Float = 0.0f, // -100..100
    val highlights: Float = 0.0f, // -100..100
    val shadows: Float = 0.0f, // -100..100
    val temperature: Float = 0.0f, // -100..100
    val tint: Float = 0.0f, // -100..100
    val sharpness: Float = 0.0f, // -100..100
    val vignette: Float = 0.0f, // -100..100
    val opacity: Float = 1.0f, // 0..1
    val blur: Float = 0.0f, // 0..1
    val keyframes: ClipKeyframes = ClipKeyframes(),
    val mask: ClipMask = ClipMask(),
    val textStyle: TextStyleSpec = TextStyleSpec(),
    val effects: List<EffectSpec> = emptyList(),
) {
    val endTimeMs: Long
        get() = startTimeMs + durationMs

    val isVisualOverlay: Boolean
        get() = clipKind == ClipKind.TEXT_OVERLAY || clipKind == ClipKind.PIP_IMAGE_OVERLAY

    val effectiveVolume: Float
        get() = if (isMuted) 0f else volume

    val hasAdvancedColorAdjustments: Boolean
        get() = exposure != 0f ||
            highlights != 0f ||
            shadows != 0f ||
            temperature != 0f ||
            tint != 0f ||
            sharpness != 0f ||
            vignette != 0f

    val hasColorOrShaderEffects: Boolean
        get() = brightness != 0.0f ||
            contrast != 0.0f ||
            saturation != 0.0f ||
            opacity < 1.0f ||
            blur > 0.0f ||
            keyframes.hasAnyKeyframe ||
            mask.isActive ||
            effects.isNotEmpty() ||
            hasAdvancedColorAdjustments ||
            shaderPreset != ShaderPreset.NONE

    val hasActiveSpeedCurve: Boolean
        get() = speedCurvePreset != SpeedCurvePreset.NONE && speedCurvePoints.isNotBlank()

    fun getColorParamValue(param: ColorAdjustParam): Float = when (param) {
        ColorAdjustParam.EXPOSURE -> exposure
        ColorAdjustParam.BRIGHTNESS -> (brightness / 0.5f) * 100f
        ColorAdjustParam.CONTRAST -> (contrast / 0.5f) * 100f
        ColorAdjustParam.SATURATION -> saturation
        ColorAdjustParam.HIGHLIGHTS -> highlights
        ColorAdjustParam.SHADOWS -> shadows
        ColorAdjustParam.TEMP -> temperature
        ColorAdjustParam.TINT -> tint
        ColorAdjustParam.SHARPNESS -> sharpness
        ColorAdjustParam.VIGNETTE -> vignette
    }.coerceIn(-100f, 100f)

    fun withColorParamValue(param: ColorAdjustParam, value: Float): TimelineClip {
        val clamped = value.coerceIn(-100f, 100f)
        return when (param) {
            ColorAdjustParam.EXPOSURE -> copy(exposure = clamped)
            ColorAdjustParam.BRIGHTNESS -> copy(brightness = (clamped / 100f) * 0.5f)
            ColorAdjustParam.CONTRAST -> copy(contrast = (clamped / 100f) * 0.5f)
            ColorAdjustParam.SATURATION -> copy(saturation = clamped)
            ColorAdjustParam.HIGHLIGHTS -> copy(highlights = clamped)
            ColorAdjustParam.SHADOWS -> copy(shadows = clamped)
            ColorAdjustParam.TEMP -> copy(temperature = clamped)
            ColorAdjustParam.TINT -> copy(tint = clamped)
            ColorAdjustParam.SHARPNESS -> copy(sharpness = clamped)
            ColorAdjustParam.VIGNETTE -> copy(vignette = clamped)
        }
    }
}

data class TimelineTransition(
    val id: Long,
    val projectId: Long,
    val trackId: Long,
    val fromClipId: Long,
    val toClipId: Long,
    val type: TransitionType,
    val durationMs: Long,
)

data class TimelineTrack(
    val id: Long,
    val projectId: Long,
    val type: TrackType,
    val label: String,
    val orderIndex: Int,
    val isMuted: Boolean,
    val isLocked: Boolean,
    val isHidden: Boolean,
    val clips: List<TimelineClip>,
    val transitions: List<TimelineTransition>,
    val isSolo: Boolean = false,
)

data class TimelineState(
    val project: TimelineProject,
    val tracks: List<TimelineTrack>,
    val playheadMs: Long,
    val totalDurationMs: Long,
    val canUndo: Boolean,
    val canRedo: Boolean,
    val activeSnapshotIndex: Int,
    val snapshotCount: Int,
    val globalEffects: List<EffectSpec> = emptyList(),
)
