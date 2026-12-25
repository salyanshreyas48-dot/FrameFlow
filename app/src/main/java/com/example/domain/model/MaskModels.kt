package com.example.domain.model

enum class MaskShape(val label: String, val shaderCode: Int) {
    NONE("None", 0),
    LINEAR_SPLIT("Split", 1),
    MIRROR("Mirror", 2),
    CIRCLE("Circle", 3),
    RECTANGLE("Rect", 4),
    HEART("Heart", 5),
    STAR("Star", 6),
    ;

    companion object {
        fun fromNameOrDefault(name: String): MaskShape =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

/**
 * Non-destructive shape mask configuration in normalized clip coordinates (0..1).
 * Shared mathematically across the live Compose canvas handles and OpenGL ES export shader.
 */
data class ClipMask(
    val shape: MaskShape = MaskShape.NONE,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val width: Float = 0.56f,
    val height: Float = 0.56f,
    val rotationDeg: Float = 0.0f,
    val feather: Float = 0.08f, // 0f crisp edge .. 1f wide soft-edge blur
    val cornerRadius: Float = 0.16f, // 0f sharp .. 1f pill/circle (used by RECTANGLE)
    val inverted: Boolean = false,
) {
    val isActive: Boolean
        get() = shape != MaskShape.NONE

    companion object {
        fun defaultFor(shape: MaskShape): ClipMask = when (shape) {
            MaskShape.NONE -> ClipMask(shape = MaskShape.NONE)
            MaskShape.LINEAR_SPLIT -> ClipMask(
                shape = MaskShape.LINEAR_SPLIT,
                centerX = 0.5f,
                centerY = 0.5f,
                width = 0.5f,
                height = 0.5f,
                rotationDeg = 0f,
                feather = 0.06f,
            )
            MaskShape.MIRROR -> ClipMask(
                shape = MaskShape.MIRROR,
                centerX = 0.5f,
                centerY = 0.5f,
                width = 0.44f,
                height = 0.65f,
                rotationDeg = 0f,
                feather = 0.08f,
            )
            MaskShape.CIRCLE -> ClipMask(
                shape = MaskShape.CIRCLE,
                centerX = 0.5f,
                centerY = 0.5f,
                width = 0.55f,
                height = 0.55f,
                rotationDeg = 0f,
                feather = 0.08f,
            )
            MaskShape.RECTANGLE -> ClipMask(
                shape = MaskShape.RECTANGLE,
                centerX = 0.5f,
                centerY = 0.5f,
                width = 0.62f,
                height = 0.52f,
                rotationDeg = 0f,
                feather = 0.06f,
                cornerRadius = 0.16f,
            )
            MaskShape.HEART -> ClipMask(
                shape = MaskShape.HEART,
                centerX = 0.5f,
                centerY = 0.5f,
                width = 0.58f,
                height = 0.58f,
                rotationDeg = 0f,
                feather = 0.06f,
            )
            MaskShape.STAR -> ClipMask(
                shape = MaskShape.STAR,
                centerX = 0.5f,
                centerY = 0.5f,
                width = 0.58f,
                height = 0.58f,
                rotationDeg = 0f,
                feather = 0.06f,
            )
        }
    }
}
