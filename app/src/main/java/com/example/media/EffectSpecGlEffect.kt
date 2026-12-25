package com.example.media

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.example.domain.model.EffectSpec
import com.example.domain.model.TransitionType

/**
 * Media3 [GlEffect] wrapping a single [EffectSpec] using its real GLSL ES 2.0 shader
 * from [GlslShaderLibrary]. Works identically for clip-level and global FX track spans.
 */
@OptIn(UnstableApi::class)
class EffectSpecGlEffect(
    val effect: EffectSpec,
    val clipStartTimeMs: Long = 0L,
    val isGlobal: Boolean = effect.isGlobal,
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return EffectSpecGlShaderProgram(
            useHdr = useHdr,
            effect = effect,
            clipStartTimeMs = clipStartTimeMs,
            isGlobal = isGlobal,
        )
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return effect.intensity <= 0.001f && effect.intensityKeyframes.isEmpty
    }
}

@OptIn(UnstableApi::class)
class EffectSpecGlShaderProgram(
    private val useHdr: Boolean,
    private val effect: EffectSpec,
    private val clipStartTimeMs: Long,
    private val isGlobal: Boolean,
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity = */ 1) {

    private var glProgram: GlProgram? = null
    private var configuredWidth: Int = 1
    private var configuredHeight: Int = 1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        configuredWidth = inputWidth.coerceAtLeast(1)
        configuredHeight = inputHeight.coerceAtLeast(1)

        if (glProgram == null) {
            try {
                val program = GlProgram(
                    GlslShaderLibrary.DEFAULT_VERTEX_SHADER,
                    GlslShaderLibrary.fragmentShaderFor(effect.type),
                )
                program.setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
                )
                glProgram = program
            } catch (glEx: GlUtil.GlException) {
                throw VideoFrameProcessingException.from(glEx)
            }
        }
        return Size(configuredWidth, configuredHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)

            val localMs = (presentationTimeUs / 1_000L).coerceAtLeast(0L)
            val evalTimeMs = if (isGlobal) localMs else localMs
            val intensity = effect.evaluateIntensityAt(evalTimeMs).coerceIn(0f, 1f)
            val timeSec = ((if (isGlobal) localMs else (clipStartTimeMs + localMs)) / 1_000f)

            program.setFloatUniform("uTime", timeSec)
            program.setFloatUniform("uIntensity", intensity)
            program.setFloatUniform("uSpeed", effect.speed.coerceIn(0f, 1f))
            program.setFloatUniform("uParam", effect.param.coerceIn(0f, 1f))
            program.setFloatsUniform(
                "uResolution",
                floatArrayOf(configuredWidth.toFloat(), configuredHeight.toFloat()),
            )
            program.setFloatsUniform(
                "uTexelSize",
                floatArrayOf(1f / configuredWidth.toFloat(), 1f / configuredHeight.toFloat()),
            )
            program.setIntUniform("uUseHdr", if (useHdr) 1 else 0)

            program.bindAttributesAndUniforms()
            GlUtil.clearFocusedBuffers()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (glEx: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(glEx)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram?.delete()
            glProgram = null
        } catch (glEx: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(glEx)
        }
    }
}

/**
 * Media3 [GlEffect] driving GPU transition uniforms (`uProgress` 0.0 -> 1.0) on
 * outgoing and incoming clips across overlapping dual-lane transition seams.
 */
@OptIn(UnstableApi::class)
class TransitionShaderGlEffect(
    val transitionType: TransitionType,
    val clipDurationMs: Long,
    val windowDurationMs: Long,
    val isOutgoing: Boolean,
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return TransitionGlShaderProgram(
            useHdr = useHdr,
            transitionType = transitionType,
            clipDurationMs = clipDurationMs,
            windowDurationMs = windowDurationMs,
            isOutgoing = isOutgoing,
        )
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return transitionType == TransitionType.CUT || windowDurationMs <= 0L
    }
}

@OptIn(UnstableApi::class)
class TransitionGlShaderProgram(
    private val useHdr: Boolean,
    private val transitionType: TransitionType,
    private val clipDurationMs: Long,
    private val windowDurationMs: Long,
    private val isOutgoing: Boolean,
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity = */ 1) {

    private var glProgram: GlProgram? = null
    private var configuredWidth: Int = 1
    private var configuredHeight: Int = 1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        configuredWidth = inputWidth.coerceAtLeast(1)
        configuredHeight = inputHeight.coerceAtLeast(1)

        if (glProgram == null) {
            try {
                val program = GlProgram(
                    GlslShaderLibrary.DEFAULT_VERTEX_SHADER,
                    GlslShaderLibrary.transitionFragmentShader(),
                )
                program.setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
                )
                glProgram = program
            } catch (glEx: GlUtil.GlException) {
                throw VideoFrameProcessingException.from(glEx)
            }
        }
        return Size(configuredWidth, configuredHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)

            val clipMs = (presentationTimeUs / 1_000L).coerceIn(0L, clipDurationMs.coerceAtLeast(1L))
            val safeWindow = windowDurationMs.coerceIn(1L, clipDurationMs.coerceAtLeast(1L))
            val progress = if (isOutgoing) {
                val windowStart = (clipDurationMs - safeWindow).coerceAtLeast(0L)
                if (clipMs < windowStart) 0f else ((clipMs - windowStart).toFloat() / safeWindow.toFloat()).coerceIn(0f, 1f)
            } else {
                if (clipMs > safeWindow) 1f else (clipMs.toFloat() / safeWindow.toFloat()).coerceIn(0f, 1f)
            }

            val effectiveMode = if (isOutgoing && progress <= 0.001f) {
                0
            } else if (!isOutgoing && progress >= 0.999f) {
                0
            } else {
                transitionType.shaderCode
            }

            program.setIntUniform("uTransitionMode", effectiveMode)
            program.setFloatUniform("uProgress", progress)
            program.setIntUniform("uIsOutgoing", if (isOutgoing) 1 else 0)
            program.setFloatsUniform(
                "uResolution",
                floatArrayOf(configuredWidth.toFloat(), configuredHeight.toFloat()),
            )
            program.setFloatsUniform(
                "uTexelSize",
                floatArrayOf(1f / configuredWidth.toFloat(), 1f / configuredHeight.toFloat()),
            )
            program.setIntUniform("uUseHdr", if (useHdr) 1 else 0)

            program.bindAttributesAndUniforms()
            GlUtil.clearFocusedBuffers()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (glEx: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(glEx)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram?.delete()
            glProgram = null
        } catch (glEx: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(glEx)
        }
    }
}
