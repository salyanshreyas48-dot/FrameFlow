package com.example.media

import com.example.domain.model.EffectType
import com.example.domain.model.TransitionType

/**
 * Curated library of real, GPU-accelerated GLSL ES 2.0 fragment shaders for
 * FrameFlow's Effects Engine and Video-to-Video Transition Engine.
 *
 * Every effect shader declares the standard uniform interface:
 * - `uTexSampler` (sampler2D)
 * - `uTime` (float, seconds)
 * - `uIntensity` (float, 0..1)
 * - `uSpeed` (float, 0..1)
 * - `uParam` (float, 0..1)
 * - `uResolution` (vec2, pixels)
 * - `uTexelSize` (vec2, 1/width, 1/height)
 * - `uUseHdr` (int, 0 = SDR, 1 = HDR)
 */
object GlslShaderLibrary {

    const val DEFAULT_VERTEX_SHADER: String = """
        attribute vec4 aFramePosition;
        varying vec2 vTexSamplingCoord;
        void main() {
            gl_Position = aFramePosition;
            vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
        }
    """

    private const val SHADER_HEADER: String = """
        precision mediump float;
        uniform sampler2D uTexSampler;
        uniform float uTime;
        uniform float uIntensity;
        uniform float uSpeed;
        uniform float uParam;
        uniform vec2 uResolution;
        uniform vec2 uTexelSize;
        uniform int uUseHdr;
        varying vec2 vTexSamplingCoord;

        float hash12(vec2 p) {
            vec3 p3 = fract(vec3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        float hash11(float p) {
            p = fract(p * 0.1031);
            p *= p + 33.33;
            p *= p + p;
            return fract(p);
        }

        vec3 toneProtect(vec3 c) {
            if (uUseHdr == 1) {
                return max(c, vec3(0.0));
            }
            return clamp(c, 0.0, 1.0);
        }

        vec3 sampleSafe(vec2 uv) {
            return texture2D(uTexSampler, clamp(uv, vec2(0.0), vec2(1.0))).rgb;
        }
    """

    private val cachedEffectShaders: Map<EffectType, String> by lazy {
        EffectType.entries.associateWith { type -> buildEffectFragmentShader(type) }
    }

    fun fragmentShaderFor(type: EffectType): String =
        cachedEffectShaders[type] ?: buildEffectFragmentShader(type)

    fun transitionFragmentShader(): String = TRANSITION_FRAGMENT_SHADER

    fun requiredEffectUniforms(): List<String> = listOf(
        "uTexSampler",
        "uTime",
        "uIntensity",
        "uSpeed",
        "uParam",
        "uResolution",
        "uTexelSize",
        "uUseHdr",
    )

    fun isShaderSourceValid(source: String): Boolean {
        if (source.isBlank()) return false
        if (!source.contains("void main()")) return false
        if (!source.contains("gl_FragColor")) return false
        return requiredEffectUniforms().all { source.contains(it) }
    }

    private fun buildEffectFragmentShader(type: EffectType): String = SHADER_HEADER + when (type) {
        EffectType.VHS_TRACKING -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                float jitterRate = mix(2.0, 18.0, clamp(uSpeed, 0.0, 1.0));
                float t = floor(uTime * jitterRate);

                // Horizontal tracking tear band rolling down the frame
                float tearCenter = fract(uTime * mix(0.08, 0.42, uSpeed));
                float tearBand = smoothstep(0.09, 0.0, abs(uv.y - tearCenter));
                float lineHash = hash11(floor(uv.y * 180.0) + t * 13.7) - 0.5;
                float fineJitter = (lineHash * 0.006 + tearBand * (hash11(t + uv.y * 40.0) - 0.5) * 0.045) * amt;

                vec2 jUv = vec2(uv.x + fineJitter, uv.y);
                float bleed = (0.0025 + 0.006 * uParam) * amt;
                float r = sampleSafe(jUv + vec2(bleed, 0.0)).r;
                float g = sampleSafe(jUv).g;
                float b = sampleSafe(jUv - vec2(bleed * 1.25, 0.0)).b;
                vec3 col = vec3(r, g, b);

                // Scanlines scaled by uParam and resolution
                float scanFreq = max(120.0, uResolution.y * mix(0.28, 0.72, uParam));
                float scan = 1.0 - (0.12 + 0.22 * uParam) * amt * (0.5 + 0.5 * sin(uv.y * scanFreq * 3.14159265));
                col *= scan;

                // Subtle VHS tape noise + warm analog lift
                float grain = (hash12(uv * uResolution.xy * 0.35 + vec2(t * 7.1, t * 3.3)) - 0.5) * 0.14 * amt;
                col += vec3(grain);
                col += vec3(0.02, 0.01, -0.015) * amt;
                // White tracking snow inside tear band
                float snow = step(0.84, hash12(vec2(floor(uv.x * 160.0), floor(uv.y * 220.0)) + t)) * tearBand * 0.45 * amt;
                col += vec3(snow);

                gl_FragColor = vec4(toneProtect(mix(src.rgb, col, amt)), src.a);
            }
        """

        EffectType.FILM_GRAIN -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                float fps = mix(8.0, 36.0, clamp(uSpeed, 0.0, 1.0));
                float frameSeed = floor(uTime * fps);
                float grainScale = mix(1.0, 0.28, clamp(uParam, 0.0, 1.0));
                vec2 cell = floor(uv * max(uResolution, vec2(320.0)) * grainScale);

                float n1 = hash12(cell + vec2(frameSeed * 19.31, frameSeed * 7.17));
                float n2 = hash12(cell * 0.73 + vec2(frameSeed * 43.13, 11.7));
                float grain = ((n1 + n2) - 1.0);

                // Emulate photographic grain stronger in midtones
                float luma = dot(src.rgb, vec3(0.299, 0.587, 0.114));
                float midtoneWeight = 0.55 + 0.45 * (1.0 - abs(luma * 2.0 - 1.0));
                vec3 col = src.rgb + vec3(grain * 0.28 * midtoneWeight * amt);
                // Subtle micro-color halide variance
                vec3 chromaGrain = vec3(n1 - 0.5, (n1 + n2) * 0.5 - 0.5, n2 - 0.5) * 0.05 * amt;
                col += chromaGrain;

                gl_FragColor = vec4(toneProtect(col), src.a);
            }
        """

        EffectType.HALFTONE_CRT -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                // Subtle barrel curvature for CRT glass
                vec2 c = uv * 2.0 - 1.0;
                float r2 = dot(c, c);
                vec2 warped = c * (1.0 + r2 * 0.09 * amt) * 0.5 + 0.5;
                if (warped.x < 0.0 || warped.x > 1.0 || warped.y < 0.0 || warped.y > 1.0) {
                    gl_FragColor = vec4(mix(src.rgb, vec3(0.0), amt), src.a);
                    return;
                }
                vec3 base = sampleSafe(warped);

                // Shadow-mask RGB phosphor triad + halftone dot modulation
                float pitch = mix(3.0, 9.0, clamp(uParam, 0.0, 1.0));
                vec2 px = warped * max(uResolution, vec2(320.0));
                float triad = mod(floor(px.x / max(1.0, pitch * 0.45)), 3.0);
                vec3 mask = vec3(
                    triad < 1.0 ? 1.18 : 0.72,
                    (triad >= 1.0 && triad < 2.0) ? 1.18 : 0.72,
                    triad >= 2.0 ? 1.18 : 0.72
                );

                vec2 cellUv = fract(px / pitch) - 0.5;
                float luma = dot(base, vec3(0.299, 0.587, 0.114));
                float dotRadius = sqrt(clamp(luma, 0.05, 1.0)) * 0.56;
                float dotMask = smoothstep(dotRadius + 0.12, dotRadius - 0.08, length(cellUv));

                float scan = 0.80 + 0.20 * sin(px.y * 3.14159265 / max(1.5, pitch * 0.55));
                float flicker = 1.0 + (sin(uTime * mix(6.0, 32.0, uSpeed)) * 0.04 * amt);

                vec3 crt = base * mask * mix(0.65, 1.12, dotMask) * scan * flicker;
                float edgeVig = smoothstep(1.35, 0.55, length(c));
                crt *= mix(0.55, 1.0, edgeVig);

                gl_FragColor = vec4(toneProtect(mix(src.rgb, crt, amt)), src.a);
            }
        """

        EffectType.CHROMATIC_ABERRATION -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                float pulse = 1.0 + (uSpeed > 0.01 ? 0.55 * sin(uTime * mix(2.0, 14.0, uSpeed)) : 0.0);
                float angle = uParam * 6.2831853;
                vec2 dir = vec2(cos(angle), sin(angle));
                vec2 radial = (uv - vec2(0.5)) * 1.65;
                vec2 offset = mix(dir, radial, 0.35) * (0.018 * amt * pulse);

                float r = sampleSafe(uv + offset).r;
                float g = src.g;
                float b = sampleSafe(uv - offset).b;
                vec3 split = vec3(r, g, b);

                gl_FragColor = vec4(toneProtect(mix(src.rgb, split, amt)), src.a);
            }
        """

        EffectType.DIGITAL_GLITCH -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                float rate = mix(3.0, 22.0, clamp(uSpeed, 0.0, 1.0));
                float tick = floor(uTime * rate);
                float sliceCount = mix(8.0, 46.0, clamp(uParam, 0.0, 1.0));
                float bandIdx = floor(uv.y * sliceCount);
                float rnd = hash12(vec2(bandIdx, tick * 1.37));
                float activeSlice = step(mix(0.82, 0.42, amt), rnd);

                float shiftX = (hash12(vec2(bandIdx + 17.0, tick * 2.91)) - 0.5) * 0.14 * amt * activeSlice;
                float blockY = floor(uv.y * 12.0);
                float blockX = floor(uv.x * 10.0);
                float blockRnd = hash12(vec2(blockX + blockY * 13.0, tick * 0.73));
                float blockShift = step(0.92 - 0.14 * amt, blockRnd) * (blockRnd - 0.5) * 0.06;

                vec2 gUv = vec2(uv.x + shiftX + blockShift, uv.y);
                float rgbSplit = (0.006 + 0.018 * activeSlice) * amt;
                vec3 col = vec3(
                    sampleSafe(gUv + vec2(rgbSplit, 0.0)).r,
                    sampleSafe(gUv).g,
                    sampleSafe(gUv - vec2(rgbSplit, 0.0)).b
                );
                // Occasional bright cyan/magenta digital artifact row
                float flash = step(0.96, rnd) * amt * 0.35;
                col = mix(col, vec3(0.05, 0.90, 1.0), flash * step(0.5, fract(tick * 0.618)));

                gl_FragColor = vec4(toneProtect(mix(src.rgb, col, amt)), src.a);
            }
        """

        EffectType.RIPPLE_WAVE -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                vec2 centered = uv - vec2(0.5);
                float aspect = max(0.3, uResolution.x / max(1.0, uResolution.y));
                centered.x *= aspect;
                float dist = length(centered);

                float freq = mix(14.0, 52.0, clamp(uParam, 0.0, 1.0));
                float phase = uTime * mix(2.0, 12.0, clamp(uSpeed, 0.0, 1.0));
                float wave = sin(dist * freq - phase);
                float falloff = smoothstep(0.95, 0.05, dist);
                vec2 dir = dist > 0.0001 ? centered / dist : vec2(0.0);
                vec2 offset = dir * wave * (0.026 * amt * falloff);
                offset.x /= aspect;

                vec3 col = sampleSafe(uv + offset);
                // Subtle caustic specular highlight on wave crests
                col += vec3(0.06, 0.08, 0.10) * max(wave, 0.0) * amt * falloff;

                gl_FragColor = vec4(toneProtect(mix(src.rgb, col, amt)), src.a);
            }
        """

        EffectType.FISHEYE_LENS -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                float breath = uSpeed > 0.01 ? (1.0 + 0.18 * sin(uTime * mix(1.0, 6.0, uSpeed))) : 1.0;
                float strength = mix(0.25, 1.65, clamp(uParam, 0.0, 1.0)) * amt * breath;

                vec2 p = uv * 2.0 - 1.0;
                float aspect = max(0.3, uResolution.x / max(1.0, uResolution.y));
                p.x *= aspect;
                float r = length(p);
                float maxR = length(vec2(aspect, 1.0));
                float nr = r / max(0.001, maxR);
                float warpedR = nr * (1.0 + strength * nr * nr) / (1.0 + strength * 0.52);
                vec2 fishUv = p * (warpedR / max(0.0001, nr)) * 0.5;
                fishUv.x /= aspect;
                fishUv += 0.5;

                // Slight edge chromatic dispersion like a wide glass lens
                float disp = 0.0045 * amt * nr;
                vec2 dir = r > 0.0001 ? normalize(p) : vec2(0.0);
                dir.x /= aspect;

                vec3 col = vec3(
                    sampleSafe(fishUv + dir * disp).r,
                    sampleSafe(fishUv).g,
                    sampleSafe(fishUv - dir * disp).b
                );
                float vig = smoothstep(1.18, 0.55, nr);
                col *= mix(0.72, 1.0, vig);

                gl_FragColor = vec4(toneProtect(mix(src.rgb, col, amt)), src.a);
            }
        """

        EffectType.MOTION_BLUR -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                float angle = uParam * 3.14159265;
                vec2 dir = vec2(cos(angle), sin(angle));
                float stretch = mix(0.008, 0.045, clamp(uSpeed, 0.0, 1.0)) * amt;
                vec2 stepUv = dir * stretch * 0.25;

                // 9-tap symmetric Gaussian-weighted directional motion blur
                vec3 acc = src.rgb * 0.22;
                acc += sampleSafe(uv + stepUv * 1.0) * 0.16;
                acc += sampleSafe(uv - stepUv * 1.0) * 0.16;
                acc += sampleSafe(uv + stepUv * 2.0) * 0.11;
                acc += sampleSafe(uv - stepUv * 2.0) * 0.11;
                acc += sampleSafe(uv + stepUv * 3.0) * 0.07;
                acc += sampleSafe(uv - stepUv * 3.0) * 0.07;
                acc += sampleSafe(uv + stepUv * 4.0) * 0.05;
                acc += sampleSafe(uv - stepUv * 4.0) * 0.05;

                gl_FragColor = vec4(toneProtect(mix(src.rgb, acc, amt)), src.a);
            }
        """

        EffectType.VIGNETTE_PRO -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                vec2 p = uv - vec2(0.5);
                float aspect = max(0.3, uResolution.x / max(1.0, uResolution.y));
                float roundMix = clamp(uParam, 0.0, 1.0);
                p.x *= mix(1.0, aspect, roundMix);
                float maxDist = length(vec2(0.5 * mix(1.0, aspect, roundMix), 0.5));
                float dist = length(p) / max(0.001, maxDist);

                float feather = mix(0.18, 0.72, clamp(uSpeed, 0.0, 1.0));
                float inner = max(0.05, 0.85 - amt * 0.52 - feather * 0.35);
                float outer = min(1.35, inner + feather);
                float vig = 1.0 - smoothstep(inner, outer, dist) * amt * 0.92;

                // Very subtle cool cinema falloff in deep corners
                vec3 col = src.rgb * max(vig, 0.0);
                gl_FragColor = vec4(toneProtect(col), src.a);
            }
        """

        EffectType.GLOW_BLOOM -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                float threshold = mix(0.28, 0.82, clamp(uParam, 0.0, 1.0));
                vec2 radius = uTexelSize * mix(3.5, 16.0, clamp(uSpeed, 0.0, 1.0));

                vec3 bloom = vec3(0.0);
                float totalW = 0.0;
                // 13-tap radial thresholded bloom gather
                for (int i = -1; i <= 1; i++) {
                    for (int j = -1; j <= 1; j++) {
                        vec2 off = vec2(float(i), float(j)) * radius;
                        vec3 s = sampleSafe(uv + off);
                        float l = dot(s, vec3(0.299, 0.587, 0.114));
                        float mask = smoothstep(threshold, min(1.0, threshold + 0.32), l);
                        float w = (i == 0 && j == 0) ? 2.0 : 1.0;
                        bloom += s * mask * w;
                        totalW += w;
                    }
                }
                bloom += sampleSafe(uv + vec2(radius.x * 2.0, 0.0)) * 0.6;
                bloom += sampleSafe(uv - vec2(radius.x * 2.0, 0.0)) * 0.6;
                bloom += sampleSafe(uv + vec2(0.0, radius.y * 2.0)) * 0.6;
                bloom += sampleSafe(uv - vec2(0.0, radius.y * 2.0)) * 0.6;
                totalW += 2.4;
                bloom /= max(1.0, totalW);

                vec3 col = src.rgb + bloom * (amt * 1.45);
                gl_FragColor = vec4(toneProtect(col), src.a);
            }
        """

        EffectType.EDGE_NEON -> """
            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                float amt = clamp(uIntensity, 0.0, 1.0);
                if (amt <= 0.001) {
                    gl_FragColor = src;
                    return;
                }
                vec2 t = uTexelSize * mix(1.0, 2.5, clamp(uParam, 0.0, 1.0));
                vec3 tl = sampleSafe(uv + vec2(-t.x, t.y));
                vec3 tc = sampleSafe(uv + vec2(0.0, t.y));
                vec3 tr = sampleSafe(uv + vec2(t.x, t.y));
                vec3 ml = sampleSafe(uv + vec2(-t.x, 0.0));
                vec3 mr = sampleSafe(uv + vec2(t.x, 0.0));
                vec3 bl = sampleSafe(uv + vec2(-t.x, -t.y));
                vec3 bc = sampleSafe(uv + vec2(0.0, -t.y));
                vec3 br = sampleSafe(uv + vec2(t.x, -t.y));

                vec3 gx = -tl - 2.0 * ml - bl + tr + 2.0 * mr + br;
                vec3 gy = -tl - 2.0 * tc - tr + bl + 2.0 * bc + br;
                float edge = length(gx) + length(gy);
                float edgeMask = smoothstep(mix(0.45, 0.14, uParam), mix(1.15, 0.55, uParam), edge);

                // Animated neon hue sweep between Electric Cyan, Violet, and Magenta
                float phase = uTime * mix(0.2, 2.4, clamp(uSpeed, 0.0, 1.0)) + uv.x * 1.5 + uv.y * 0.8;
                vec3 neon = 0.55 + 0.45 * cos(6.28318 * (phase + vec3(0.50, 0.68, 0.86)));
                neon = mix(neon, vec3(0.0, 0.90, 1.0), 0.35);

                vec3 baseDark = src.rgb * mix(1.0, 0.16, amt);
                vec3 col = baseDark + neon * edgeMask * (1.35 * amt);

                gl_FragColor = vec4(toneProtect(col), src.a);
            }
        """
    }

    /**
     * Unified GPU transition shader covering every [TransitionType.shaderCode] (1..15).
     * Drives outgoing (`uIsOutgoing == 1`) and incoming (`uIsOutgoing == 0`) overlapping lanes
     * smoothly across `uProgress` from 0.0 (start of seam) to 1.0 (end of seam).
     */
    private const val TRANSITION_FRAGMENT_SHADER: String = """
        precision mediump float;
        uniform sampler2D uTexSampler;
        uniform int uTransitionMode;
        uniform float uProgress;
        uniform int uIsOutgoing;
        uniform vec2 uResolution;
        uniform vec2 uTexelSize;
        uniform int uUseHdr;
        varying vec2 vTexSamplingCoord;

        float hash12(vec2 p) {
            vec3 p3 = fract(vec3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        vec2 rotate2d(vec2 p, float a) {
            float c = cos(a);
            float s = sin(a);
            return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
        }

        vec3 toneProtect(vec3 c) {
            if (uUseHdr == 1) return max(c, vec3(0.0));
            return clamp(c, 0.0, 1.0);
        }

        vec3 sampleSafe(vec2 uv) {
            return texture2D(uTexSampler, clamp(uv, vec2(0.0), vec2(1.0))).rgb;
        }

        void main() {
            vec2 uv = vTexSamplingCoord;
            float p = clamp(uProgress, 0.0, 1.0);
            float eased = p * p * (3.0 - 2.0 * p);
            float alpha = 1.0;
            vec2 sampleUv = uv;
            vec3 col = sampleSafe(uv);
            float inAlpha = texture2D(uTexSampler, uv).a;

            if (uTransitionMode == 1) {
                // Cross Dissolve
                alpha = (uIsOutgoing == 1) ? (1.0 - eased) : eased;
            } else if (uTransitionMode == 2) {
                // Dip to Black
                if (uIsOutgoing == 1) {
                    float f = 1.0 - clamp(p * 2.0, 0.0, 1.0);
                    col *= f;
                    alpha = p < 0.5 ? 1.0 : 0.0;
                } else {
                    float f = clamp((p - 0.5) * 2.0, 0.0, 1.0);
                    col *= f;
                    alpha = p >= 0.5 ? 1.0 : 0.0;
                }
            } else if (uTransitionMode == 3) {
                // Dip to White
                if (uIsOutgoing == 1) {
                    float w = clamp(p * 2.0, 0.0, 1.0);
                    col = mix(col, vec3(1.0), w);
                    alpha = p < 0.5 ? 1.0 : 0.0;
                } else {
                    float w = 1.0 - clamp((p - 0.5) * 2.0, 0.0, 1.0);
                    col = mix(col, vec3(1.0), w);
                    alpha = p >= 0.5 ? 1.0 : 0.0;
                }
            } else if (uTransitionMode == 4) {
                // Wipe Left
                float feather = 0.04;
                if (uIsOutgoing == 1) {
                    alpha = smoothstep(eased - feather, eased + feather, uv.x);
                } else {
                    alpha = 1.0 - smoothstep(eased - feather, eased + feather, uv.x);
                }
            } else if (uTransitionMode == 5) {
                // Split Reveal (center outward)
                float dist = abs(uv.x - 0.5) * 2.0;
                if (uIsOutgoing == 1) {
                    alpha = smoothstep(eased - 0.04, eased + 0.04, dist);
                } else {
                    alpha = 1.0 - smoothstep(eased - 0.04, eased + 0.04, dist);
                }
            } else if (uTransitionMode == 6) {
                // Slide Left
                float shift = (uIsOutgoing == 1) ? eased : -(1.0 - eased);
                sampleUv = vec2(uv.x + shift, uv.y);
                alpha = (sampleUv.x >= 0.0 && sampleUv.x <= 1.0) ? 1.0 : 0.0;
                col = sampleSafe(sampleUv);
            } else if (uTransitionMode == 7) {
                // Slide Right
                float shift = (uIsOutgoing == 1) ? -eased : (1.0 - eased);
                sampleUv = vec2(uv.x + shift, uv.y);
                alpha = (sampleUv.x >= 0.0 && sampleUv.x <= 1.0) ? 1.0 : 0.0;
                col = sampleSafe(sampleUv);
            } else if (uTransitionMode == 8) {
                // Slide Up
                float shift = (uIsOutgoing == 1) ? -eased : (1.0 - eased);
                sampleUv = vec2(uv.x, uv.y + shift);
                alpha = (sampleUv.y >= 0.0 && sampleUv.y <= 1.0) ? 1.0 : 0.0;
                col = sampleSafe(sampleUv);
            } else if (uTransitionMode == 9) {
                // Slide Down
                float shift = (uIsOutgoing == 1) ? eased : -(1.0 - eased);
                sampleUv = vec2(uv.x, uv.y + shift);
                alpha = (sampleUv.y >= 0.0 && sampleUv.y <= 1.0) ? 1.0 : 0.0;
                col = sampleSafe(sampleUv);
            } else if (uTransitionMode == 10) {
                // Zoom In Punch
                float zoom = (uIsOutgoing == 1) ? mix(1.0, 2.2, eased) : mix(0.55, 1.0, eased);
                sampleUv = (uv - 0.5) / max(0.2, zoom) + 0.5;
                col = sampleSafe(sampleUv);
                alpha = (uIsOutgoing == 1) ? (1.0 - eased) : eased;
            } else if (uTransitionMode == 11) {
                // Cross Zoom with subtle radial blur
                float strength = sin(p * 3.14159265);
                vec2 centered = uv - 0.5;
                float zoom = (uIsOutgoing == 1) ? mix(1.0, 1.85, eased) : mix(1.65, 1.0, eased);
                vec3 acc = vec3(0.0);
                for (int i = 0; i < 5; i++) {
                    float f = float(i) / 4.0;
                    float z = mix(zoom, 1.0, f * 0.25 * strength);
                    acc += sampleSafe(centered / max(0.2, z) + 0.5);
                }
                col = acc * 0.2;
                alpha = (uIsOutgoing == 1) ? (1.0 - eased) : eased;
            } else if (uTransitionMode == 12) {
                // Spin / Swirl
                float strength = sin(p * 3.14159265);
                vec2 centered = uv - 0.5;
                float dist = length(centered);
                float angle = (uIsOutgoing == 1 ? 1.0 : -1.0) * strength * (1.8 + 3.2 * (1.0 - dist));
                sampleUv = rotate2d(centered, angle) + 0.5;
                col = sampleSafe(sampleUv);
                alpha = (uIsOutgoing == 1) ? (1.0 - eased) : eased;
            } else if (uTransitionMode == 13) {
                // Whip Pan (fast horizontal slide + directional blur)
                float shift = (uIsOutgoing == 1) ? eased : -(1.0 - eased);
                float speed = sin(p * 3.14159265);
                vec2 baseUv = vec2(uv.x + shift, uv.y);
                vec3 acc = vec3(0.0);
                for (int i = -2; i <= 2; i++) {
                    acc += sampleSafe(baseUv + vec2(float(i) * 0.018 * speed, 0.0));
                }
                col = acc * 0.2;
                alpha = (baseUv.x >= 0.0 && baseUv.x <= 1.0) ? 1.0 : 0.0;
            } else if (uTransitionMode == 14) {
                // Flash Glow
                float flash = pow(sin(p * 3.14159265), 2.2);
                col = sampleSafe(uv) + vec3(flash * 1.15);
                alpha = (uIsOutgoing == 1) ? (1.0 - eased) : eased;
            } else if (uTransitionMode == 15) {
                // Glitch / RGB Cut
                float strength = sin(p * 3.14159265);
                float band = floor(uv.y * 28.0);
                float rnd = hash12(vec2(band, floor(p * 18.0)));
                float xOff = (rnd - 0.5) * 0.16 * strength;
                float split = 0.025 * strength;
                col = vec3(
                    sampleSafe(uv + vec2(xOff + split, 0.0)).r,
                    sampleSafe(uv + vec2(xOff, 0.0)).g,
                    sampleSafe(uv + vec2(xOff - split, 0.0)).b
                );
                alpha = (uIsOutgoing == 1) ? step(p, 0.5) * (1.0 - p * 0.25) : step(0.5, p);
            }

            float finalAlpha = clamp(inAlpha * alpha, 0.0, 1.0);
            gl_FragColor = vec4(toneProtect(col) * finalAlpha, finalAlpha);
        }
    """

    val supportedTransitionCodes: Set<Int>
        get() = TransitionType.entries.filter { it != TransitionType.CUT }.map { it.shaderCode }.toSet()
}
