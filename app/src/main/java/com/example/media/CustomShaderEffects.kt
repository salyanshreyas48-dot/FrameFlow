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
import com.example.domain.model.ClipKeyframes
import com.example.domain.model.ClipMask
import com.example.domain.model.KeyframeEvaluator
import com.example.domain.model.MaskShape
import com.example.domain.model.ShaderPreset
import com.example.domain.model.TransitionType
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI

/**
 * Extensible OpenGL ES shader hook for attaching custom GLSL fragment shaders
 * into FrameFlow's Media3 VideoFrameProcessor / Transformer pipeline.
 */
@OptIn(UnstableApi::class)
interface CustomGlShaderHook {
    val id: String
    val vertexShaderGlsl: String
        get() = DEFAULT_VERTEX_SHADER
    val fragmentShaderGlsl: String

    fun onBindUniforms(
        glProgram: GlProgram,
        presentationTimeUs: Long,
        intensity: Float,
        inputWidth: Int,
        inputHeight: Int,
    ) {}

    companion object {
        const val DEFAULT_VERTEX_SHADER: String = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """
    }
}

/**
 * Registry where custom OpenGL ES shader hooks can be registered at runtime by id.
 */
@OptIn(UnstableApi::class)
object ShaderHookRegistry {
    private val hooks = ConcurrentHashMap<String, CustomGlShaderHook>()

    fun registerHook(hook: CustomGlShaderHook) {
        hooks[hook.id] = hook
    }

    fun unregisterHook(id: String) {
        hooks.remove(id)
    }

    fun resolveHook(id: String?): CustomGlShaderHook? = id?.let { hooks[it] }

    fun registeredIds(): Set<String> = hooks.keys.toSet()
}

data class TransitionEnvelope(
    val inType: TransitionType,
    val inProgress: Float, // 0f at boundary -> 1f when fully entered
    val outType: TransitionType,
    val outProgress: Float, // 1f during main body -> 0f at exit boundary
) {
    val activeType: TransitionType
        get() = when {
            inType != TransitionType.CUT && inProgress < 1.0f -> inType
            outType != TransitionType.CUT && outProgress < 1.0f -> outType
            else -> TransitionType.CUT
        }

    /**
     * Normalized visibility envelope in [0f, 1f]: 1f means full clip visibility, 0f means peak transition.
     */
    val envelopeFactor: Float
        get() = minOf(inProgress, outProgress).coerceIn(0f, 1f)
}

fun computeTransitionEnvelope(
    clipDurationMs: Long,
    transitionInType: TransitionType,
    transitionInDurationMs: Long,
    transitionOutType: TransitionType,
    transitionOutDurationMs: Long,
    presentationTimeUs: Long,
): TransitionEnvelope {
    val safeClipDurationUs = (clipDurationMs.coerceAtLeast(250L)) * 1_000L
    val timeUs = presentationTimeUs.coerceIn(0L, safeClipDurationUs)

    val halfInUs = if (transitionInType == TransitionType.CUT) {
        0L
    } else {
        (transitionInDurationMs.coerceAtLeast(0L) * 1_000L / 2L).coerceAtMost(safeClipDurationUs / 2L)
    }
    val halfOutUs = if (transitionOutType == TransitionType.CUT) {
        0L
    } else {
        (transitionOutDurationMs.coerceAtLeast(0L) * 1_000L / 2L).coerceAtMost(safeClipDurationUs / 2L)
    }

    val inProgress = if (halfInUs > 0L && timeUs < halfInUs) {
        (timeUs.toFloat() / halfInUs.toFloat()).coerceIn(0f, 1f)
    } else {
        1.0f
    }

    val timeRemainingUs = (safeClipDurationUs - timeUs).coerceAtLeast(0L)
    val outProgress = if (halfOutUs > 0L && timeRemainingUs < halfOutUs) {
        (timeRemainingUs.toFloat() / halfOutUs.toFloat()).coerceIn(0f, 1f)
    } else {
        1.0f
    }

    return TransitionEnvelope(
        inType = transitionInType,
        inProgress = inProgress,
        outType = transitionOutType,
        outProgress = outProgress,
    )
}

data class CustomShaderParams(
    val shaderPreset: ShaderPreset = ShaderPreset.NONE,
    val shaderIntensity: Float = 0.75f,
    val brightness: Float = 0.0f,
    val contrast: Float = 0.0f,
    val saturation: Float = 0.0f,
    val exposure: Float = 0.0f, // -100..100
    val highlights: Float = 0.0f, // -100..100
    val shadows: Float = 0.0f, // -100..100
    val temperature: Float = 0.0f, // -100..100
    val tint: Float = 0.0f, // -100..100
    val sharpness: Float = 0.0f, // -100..100
    val vignette: Float = 0.0f, // -100..100
    val transitionInType: TransitionType = TransitionType.CUT,
    val transitionInDurationMs: Long = 0L,
    val transitionOutType: TransitionType = TransitionType.CUT,
    val transitionOutDurationMs: Long = 0L,
    val clipDurationMs: Long = 1_000L,
    val customHookId: String? = null,
    val mask: ClipMask = ClipMask(),
    val keyframes: ClipKeyframes = ClipKeyframes(),
    val baseOpacity: Float = 1.0f,
    val baseBlur: Float = 0.0f,
    val basePosX: Float = 0.5f,
    val basePosY: Float = 0.5f,
    val baseScale: Float = 1.0f,
    val baseRotationDeg: Float = 0.0f,
    val frameAspect: Float = 1.0f,
) {
    val hasActiveTransition: Boolean
        get() = (transitionInType != TransitionType.CUT && transitionInDurationMs > 0L) ||
            (transitionOutType != TransitionType.CUT && transitionOutDurationMs > 0L)

    val hasActiveColorGrading: Boolean
        get() = exposure != 0.0f ||
            highlights != 0.0f ||
            shadows != 0.0f ||
            temperature != 0.0f ||
            tint != 0.0f ||
            sharpness != 0.0f ||
            vignette != 0.0f

    val hasActiveKeyframesOrOpacityBlur: Boolean
        get() = keyframes.hasAnyKeyframe ||
            baseOpacity < 0.999f ||
            baseBlur > 0.001f ||
            baseScale != 1.0f ||
            baseRotationDeg != 0.0f

    val hasActiveShaderOrHook: Boolean
        get() = shaderPreset != ShaderPreset.NONE ||
            hasActiveColorGrading ||
            mask.isActive ||
            hasActiveKeyframesOrOpacityBlur ||
            customHookId != null

    val hasAnyWork: Boolean
        get() = hasActiveShaderOrHook || hasActiveTransition
}

@OptIn(UnstableApi::class)
class FrameFlowClipShaderEffect(
    val params: CustomShaderParams,
    private val customHook: CustomGlShaderHook? = ShaderHookRegistry.resolveHook(params.customHookId),
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return FrameFlowGlShaderProgram(
            useHdr = useHdr,
            params = params,
            customHook = customHook,
        )
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return !params.hasAnyWork && customHook == null
    }
}

@OptIn(UnstableApi::class)
class FrameFlowGlShaderProgram(
    useHdr: Boolean,
    private val params: CustomShaderParams,
    private val customHook: CustomGlShaderHook?,
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity = */ 1) {

    private var glProgram: GlProgram? = null
    private var configuredWidth: Int = 1
    private var configuredHeight: Int = 1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        configuredWidth = inputWidth.coerceAtLeast(1)
        configuredHeight = inputHeight.coerceAtLeast(1)

        if (glProgram == null) {
            try {
                val vertexGlsl = customHook?.vertexShaderGlsl ?: CustomGlShaderHook.DEFAULT_VERTEX_SHADER
                val fragmentGlsl = customHook?.fragmentShaderGlsl ?: BUILT_IN_FRAGMENT_SHADER
                val program = GlProgram(vertexGlsl, fragmentGlsl)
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

            val envelope = computeTransitionEnvelope(
                clipDurationMs = params.clipDurationMs,
                transitionInType = params.transitionInType,
                transitionInDurationMs = params.transitionInDurationMs,
                transitionOutType = params.transitionOutType,
                transitionOutDurationMs = params.transitionOutDurationMs,
                presentationTimeUs = presentationTimeUs,
            )
            val transitionMode = envelope.activeType.shaderCode
            val isOutgoing = envelope.outType != TransitionType.CUT && envelope.outProgress < 1.0f

            if (customHook != null) {
                customHook.onBindUniforms(
                    glProgram = program,
                    presentationTimeUs = presentationTimeUs,
                    intensity = params.shaderIntensity.coerceIn(0f, 1f),
                    inputWidth = configuredWidth,
                    inputHeight = configuredHeight,
                )
            } else {
                program.setIntUniform("uShaderMode", params.shaderPreset.shaderCode)
                program.setFloatUniform("uShaderIntensity", params.shaderIntensity.coerceIn(0f, 1f))
                program.setFloatUniform("uExposure", (params.exposure / 100f).coerceIn(-1f, 1f))
                program.setFloatUniform("uHighlights", (params.highlights / 100f).coerceIn(-1f, 1f))
                program.setFloatUniform("uShadows", (params.shadows / 100f).coerceIn(-1f, 1f))
                program.setFloatUniform("uTemp", (params.temperature / 100f).coerceIn(-1f, 1f))
                program.setFloatUniform("uTint", (params.tint / 100f).coerceIn(-1f, 1f))
                program.setFloatUniform("uSharpness", (params.sharpness / 100f).coerceIn(-1f, 1f))
                program.setFloatUniform("uVignette", (params.vignette / 100f).coerceIn(-1f, 1f))
                program.setFloatsUniform(
                    "uTexelSize",
                    floatArrayOf(1f / configuredWidth.toFloat(), 1f / configuredHeight.toFloat()),
                )
                program.setIntUniform("uTransitionMode", transitionMode)
                program.setFloatUniform("uTransitionEnvelope", envelope.envelopeFactor)
                program.setIntUniform("uIsOutgoing", if (isOutgoing) 1 else 0)

                // Per-frame keyframe evaluation (exact millisecond relative to clip start)
                val localMs = (presentationTimeUs / 1_000L).coerceIn(0L, params.clipDurationMs.coerceAtLeast(1L))
                val kf = params.keyframes
                val evalPosX = KeyframeEvaluator.evaluate(kf.positionX, localMs, params.basePosX).coerceIn(0f, 1f)
                val evalPosY = KeyframeEvaluator.evaluate(kf.positionY, localMs, params.basePosY).coerceIn(0f, 1f)
                val evalScale = KeyframeEvaluator.evaluate(kf.scale, localMs, params.baseScale).coerceIn(0.1f, 5f)
                val evalRotDeg = KeyframeEvaluator.evaluate(kf.rotation, localMs, params.baseRotationDeg)
                val evalOpacity = KeyframeEvaluator.evaluate(kf.opacity, localMs, params.baseOpacity).coerceIn(0f, 1f)
                val evalBlur = KeyframeEvaluator.evaluate(kf.blur, localMs, params.baseBlur).coerceIn(0f, 1f)

                program.setFloatUniform("uKfOpacity", evalOpacity)
                program.setFloatUniform("uKfBlur", evalBlur)
                program.setFloatUniform("uKfScale", evalScale)
                program.setFloatUniform("uKfRotRad", (evalRotDeg * PI.toFloat() / 180f))
                program.setFloatsUniform("uKfOffset", floatArrayOf(evalPosX - 0.5f, 0.5f - evalPosY))

                // Mask uniforms (UV origin is bottom-left in OpenGL, top-left in Compose)
                val mask = params.mask
                val aspect = if (configuredHeight > 0) {
                    configuredWidth.toFloat() / configuredHeight.toFloat()
                } else {
                    params.frameAspect.coerceAtLeast(0.2f)
                }
                program.setIntUniform("uMaskShape", mask.shape.shaderCode)
                program.setFloatsUniform("uMaskCenter", floatArrayOf(mask.centerX, 1.0f - mask.centerY))
                program.setFloatsUniform("uMaskSize", floatArrayOf(mask.width.coerceAtLeast(0.02f), mask.height.coerceAtLeast(0.02f)))
                program.setFloatUniform("uMaskRotRad", (-mask.rotationDeg * PI.toFloat() / 180f))
                program.setFloatUniform("uMaskFeather", mask.feather.coerceIn(0f, 1f))
                program.setFloatUniform("uMaskCornerRadius", mask.cornerRadius.coerceIn(0f, 1f))
                program.setIntUniform("uMaskInverted", if (mask.inverted) 1 else 0)
                program.setFloatUniform("uFrameAspect", aspect.coerceIn(0.2f, 5.0f))
            }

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

    companion object {
        private const val BUILT_IN_FRAGMENT_SHADER: String = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform int uShaderMode;
            uniform float uShaderIntensity;
            uniform float uExposure;
            uniform float uHighlights;
            uniform float uShadows;
            uniform float uTemp;
            uniform float uTint;
            uniform float uSharpness;
            uniform float uVignette;
            uniform vec2 uTexelSize;
            uniform int uTransitionMode;
            uniform float uTransitionEnvelope;
            uniform int uIsOutgoing;
            uniform float uKfOpacity;
            uniform float uKfBlur;
            uniform float uKfScale;
            uniform float uKfRotRad;
            uniform vec2 uKfOffset;
            uniform int uMaskShape;
            uniform vec2 uMaskCenter;
            uniform vec2 uMaskSize;
            uniform float uMaskRotRad;
            uniform float uMaskFeather;
            uniform float uMaskCornerRadius;
            uniform int uMaskInverted;
            uniform float uFrameAspect;
            varying vec2 vTexSamplingCoord;

            vec2 rotate2d(vec2 p, float angleRad) {
                float c = cos(angleRad);
                float s = sin(angleRad);
                return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
            }

            float dot2(vec2 v) {
                return dot(v, v);
            }

            float sdRoundedBox(vec2 p, vec2 b, float r) {
                vec2 q = abs(p) - b + vec2(r);
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            }

            float sdHeart(vec2 p) {
                p.x = abs(p.x);
                if (p.y + p.x > 1.0) {
                    return sqrt(dot2(p - vec2(0.25, 0.75))) - 0.35355339;
                }
                return sqrt(min(
                    dot2(p - vec2(0.0, 1.0)),
                    dot2(p - 0.5 * max(p.x + p.y, 0.0))
                )) * sign(p.x - p.y);
            }

            float sdStar5(vec2 p, float r, float rf) {
                const vec2 k1 = vec2(0.809016994375, -0.587785252292);
                const vec2 k2 = vec2(-k1.x, k1.y);
                p.x = abs(p.x);
                p -= 2.0 * max(dot(k1, p), 0.0) * k1;
                p -= 2.0 * max(dot(k2, p), 0.0) * k2;
                p.x = abs(p.x);
                p.y -= r;
                vec2 ba = rf * vec2(-k1.y, k1.x) - vec2(0.0, 1.0);
                float h = clamp(dot(p, ba) / dot(ba, ba), 0.0, r);
                return length(p - ba * h) * sign(p.y * ba.x - p.x * ba.y);
            }

            float evaluateMaskAlpha(vec2 uv) {
                if (uMaskShape == 0) return 1.0;

                // Work in aspect-corrected space centered at uMaskCenter so circles/hearts/stars stay round
                vec2 p = uv - uMaskCenter;
                p.x *= uFrameAspect;
                p = rotate2d(p, -uMaskRotRad);

                float halfW = max(0.01, uMaskSize.x * 0.5 * uFrameAspect);
                float halfH = max(0.01, uMaskSize.y * 0.5);
                float featherSpan = max(0.004, uMaskFeather * 0.38);
                float dist = -1.0;

                if (uMaskShape == 1) {
                    // Linear Split: keep one half-plane
                    dist = p.y;
                } else if (uMaskShape == 2) {
                    // Mirror: horizontal symmetric strip band
                    dist = abs(p.y) - halfH * 0.65;
                } else if (uMaskShape == 3) {
                    // Circle / Ellipse
                    vec2 normP = p / vec2(halfW, halfH);
                    dist = (length(normP) - 1.0) * min(halfW, halfH);
                } else if (uMaskShape == 4) {
                    // Rounded Rectangle
                    float minHalf = min(halfW, halfH);
                    float r = clamp(uMaskCornerRadius, 0.0, 1.0) * minHalf;
                    dist = sdRoundedBox(p, vec2(halfW, halfH), r);
                } else if (uMaskShape == 5) {
                    // Heart (IQ SDF scaled cleanly to mask bounds)
                    float scale = max(0.05, min(halfW, halfH) * 1.45);
                    vec2 hp = p / scale;
                    hp.y += 0.52;
                    dist = sdHeart(hp) * scale;
                } else if (uMaskShape == 6) {
                    // 5-Point Star
                    float radius = max(0.05, min(halfW, halfH));
                    dist = sdStar5(p, radius, 0.45);
                }

                float alpha = 1.0 - smoothstep(-featherSpan * 0.5, featherSpan * 0.5, dist);
                if (uMaskInverted == 1) {
                    alpha = 1.0 - alpha;
                }
                return clamp(alpha, 0.0, 1.0);
            }

            vec3 applyPreset(vec3 color, vec2 uv, int mode) {
                float luma = dot(color, vec3(0.299, 0.587, 0.114));
                if (mode == 1) {
                    vec3 warm = vec3(
                        clamp(color.r * 1.12 + 0.03, 0.0, 1.0),
                        clamp(color.g * 1.02 + 0.01, 0.0, 1.0),
                        clamp(color.b * 0.86, 0.0, 1.0)
                    );
                    return warm;
                } else if (mode == 2) {
                    vec3 tealShadows = vec3(color.r * 0.78, color.g * 1.06 + 0.04, color.b * 1.14 + 0.06);
                    return clamp(mix(vec3(luma), tealShadows, 1.12), 0.0, 1.0);
                } else if (mode == 3) {
                    float dist = distance(uv, vec2(0.5, 0.5));
                    float vig = smoothstep(0.85, 0.25, dist);
                    return color * mix(0.25, 1.0, vig);
                } else if (mode == 4) {
                    float curved = smoothstep(0.06, 0.94, luma);
                    return vec3(curved);
                }
                return color;
            }

            void main() {
                vec2 uv = vTexSamplingCoord;

                // Apply keyframe position/scale/rotation inverse UV transform
                vec2 sampleUv = uv - uKfOffset - vec2(0.5, 0.5);
                sampleUv.x *= uFrameAspect;
                sampleUv = rotate2d(sampleUv, -uKfRotRad);
                sampleUv /= max(0.05, uKfScale);
                sampleUv.x /= uFrameAspect;
                sampleUv += vec2(0.5, 0.5);

                if (uTransitionMode == 4) {
                    float slideAmt = (1.0 - uTransitionEnvelope) * 0.18;
                    sampleUv.y = clamp(sampleUv.y + (uIsOutgoing == 1 ? -slideAmt : slideAmt), 0.0, 1.0);
                }

                float inBounds = (sampleUv.x >= 0.0 && sampleUv.x <= 1.0 && sampleUv.y >= 0.0 && sampleUv.y <= 1.0) ? 1.0 : 0.0;
                vec2 clampedUv = clamp(sampleUv, 0.0, 1.0);
                vec4 src = texture2D(uTexSampler, clampedUv);
                vec3 graded = src.rgb;

                // Keyframed Gaussian-weighted 9-tap Blur
                if (uKfBlur > 0.005) {
                    vec2 stepUv = uTexelSize * (uKfBlur * 18.0);
                    vec3 acc = graded * 0.22;
                    acc += texture2D(uTexSampler, clamp(clampedUv + vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb * 0.12;
                    acc += texture2D(uTexSampler, clamp(clampedUv - vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb * 0.12;
                    acc += texture2D(uTexSampler, clamp(clampedUv + vec2(0.0, stepUv.y), 0.0, 1.0)).rgb * 0.12;
                    acc += texture2D(uTexSampler, clamp(clampedUv - vec2(0.0, stepUv.y), 0.0, 1.0)).rgb * 0.12;
                    acc += texture2D(uTexSampler, clamp(clampedUv + stepUv * 0.85, 0.0, 1.0)).rgb * 0.075;
                    acc += texture2D(uTexSampler, clamp(clampedUv - stepUv * 0.85, 0.0, 1.0)).rgb * 0.075;
                    acc += texture2D(uTexSampler, clamp(clampedUv + vec2(stepUv.x, -stepUv.y) * 0.85, 0.0, 1.0)).rgb * 0.075;
                    acc += texture2D(uTexSampler, clamp(clampedUv + vec2(-stepUv.x, stepUv.y) * 0.85, 0.0, 1.0)).rgb * 0.075;
                    graded = clamp(acc, 0.0, 1.0);
                }

                // Optional 5-tap sharpness / soften kernel
                if (abs(uSharpness) > 0.005) {
                    vec3 blur = (
                        texture2D(uTexSampler, clampedUv + vec2(uTexelSize.x, 0.0)).rgb +
                        texture2D(uTexSampler, clampedUv - vec2(uTexelSize.x, 0.0)).rgb +
                        texture2D(uTexSampler, clampedUv + vec2(0.0, uTexelSize.y)).rgb +
                        texture2D(uTexSampler, clampedUv - vec2(0.0, uTexelSize.y)).rgb
                    ) * 0.25;
                    graded = clamp(graded + (graded - blur) * (uSharpness * 1.4), 0.0, 1.0);
                }

                // Exposure (EV gain curve)
                if (abs(uExposure) > 0.001) {
                    graded *= pow(2.0, uExposure * 1.25);
                }

                // Highlights & Shadows tonal masks
                float luma = dot(graded, vec3(0.299, 0.587, 0.114));
                if (abs(uHighlights) > 0.001) {
                    float hiMask = smoothstep(0.45, 1.0, luma);
                    graded += vec3(uHighlights * 0.35 * hiMask);
                }
                if (abs(uShadows) > 0.001) {
                    float shMask = 1.0 - smoothstep(0.0, 0.55, luma);
                    graded += vec3(uShadows * 0.35 * shMask);
                }

                // Temperature (amber <-> blue) & Tint (green <-> magenta)
                if (abs(uTemp) > 0.001 || abs(uTint) > 0.001) {
                    graded.r += uTemp * 0.16 + uTint * 0.06;
                    graded.g -= uTint * 0.14;
                    graded.b -= uTemp * 0.16 - uTint * 0.06;
                }

                graded = clamp(graded, 0.0, 1.0);

                // Built-in shader LUT/preset
                if (uShaderMode > 0) {
                    vec3 target = applyPreset(graded, clampedUv, uShaderMode);
                    graded = mix(graded, target, clamp(uShaderIntensity, 0.0, 1.0));
                }

                // Parameterized Vignette (-1 lifts edges, +1 darkens edges)
                if (abs(uVignette) > 0.001) {
                    float dist = distance(clampedUv, vec2(0.5, 0.5));
                    float mask = smoothstep(0.28, 0.88, dist);
                    graded = clamp(graded * (1.0 - uVignette * 0.72 * mask), 0.0, 1.0);
                }

                // Transition envelope shading
                if (uTransitionMode == 1) {
                    float crossAlpha = mix(0.15, 1.0, uTransitionEnvelope);
                    graded *= crossAlpha;
                } else if (uTransitionMode == 2) {
                    graded *= uTransitionEnvelope;
                } else if (uTransitionMode == 3) {
                    float edge = uIsOutgoing == 1 ? (1.0 - uTransitionEnvelope) : uTransitionEnvelope;
                    float mask = uIsOutgoing == 1
                        ? smoothstep(edge - 0.08, edge + 0.02, clampedUv.x)
                        : 1.0 - smoothstep(edge - 0.02, edge + 0.08, clampedUv.x);
                    graded *= clamp(mask, 0.0, 1.0);
                } else if (uTransitionMode == 4) {
                    graded *= mix(0.25, 1.0, uTransitionEnvelope);
                }

                // Combine keyframe bounds, keyframe opacity, and feathered SDF mask
                float maskAlpha = evaluateMaskAlpha(uv);
                float finalAlpha = clamp(src.a * inBounds * uKfOpacity * maskAlpha, 0.0, 1.0);
                gl_FragColor = vec4(clamp(graded, 0.0, 1.0) * finalAlpha, finalAlpha);
            }
        """
    }
}
