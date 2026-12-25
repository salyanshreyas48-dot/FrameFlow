package com.example.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.domain.model.EqPreset
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 5-Band Parametric Peaking Equalizer AudioProcessor operating on 16-bit PCM.
 * Center frequencies: 60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz.
 * Uses Direct Form II Transposed biquad filters per band per channel with zero latency.
 */
@OptIn(UnstableApi::class)
class ParametricEqAudioProcessor(
    gainBandsDb: List<Float> = EqPreset.FLAT.defaultBands,
) : BaseAudioProcessor() {

    companion object {
        val CENTER_FREQUENCIES_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
        const val BAND_COUNT = 5
        const val DEFAULT_Q = 1.2f
    }

    private val bands: FloatArray = FloatArray(BAND_COUNT) { idx ->
        gainBandsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
    }

    // Biquad coefficients: b0, b1, b2, a1, a2 per band
    private val b0 = FloatArray(BAND_COUNT)
    private val b1 = FloatArray(BAND_COUNT)
    private val b2 = FloatArray(BAND_COUNT)
    private val a1 = FloatArray(BAND_COUNT)
    private val a2 = FloatArray(BAND_COUNT)

    // Filter states for Transposed Direct Form II: state1 and state2 per channel per band
    // Indexed as: (channel * BAND_COUNT + band) * 2 + stateIndex (0 or 1)
    private var filterState = FloatArray(0)
    private var currentSampleRate: Int = 44100
    private var currentChannels: Int = 2

    init {
        recomputeCoefficients(currentSampleRate)
    }

    val isBypassed: Boolean
        get() = bands.all { abs(it) < 0.05f }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        currentSampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        currentChannels = inputAudioFormat.channelCount.coerceAtLeast(1)
        filterState = FloatArray(currentChannels * BAND_COUNT * 2)
        recomputeCoefficients(currentSampleRate)
        return inputAudioFormat
    }

    override fun isActive(): Boolean = super.isActive() && !isBypassed

    private fun recomputeCoefficients(sampleRate: Int) {
        val fs = sampleRate.toFloat()
        for (i in 0 until BAND_COUNT) {
            val f0 = CENTER_FREQUENCIES_HZ[i].coerceAtMost(fs * 0.45f)
            val gainDb = bands[i]
            if (abs(gainDb) < 0.05f) {
                // Identity
                b0[i] = 1f
                b1[i] = 0f
                b2[i] = 0f
                a1[i] = 0f
                a2[i] = 0f
                continue
            }

            val aAmp = 10f.pow(gainDb / 40f)
            val w0 = (2f * PI.toFloat() * f0 / fs)
            val sinW0 = sin(w0)
            val cosW0 = cos(w0)
            val alpha = sinW0 / (2f * DEFAULT_Q)

            val rawB0 = 1f + alpha * aAmp
            val rawB1 = -2f * cosW0
            val rawB2 = 1f - alpha * aAmp
            val rawA0 = 1f + alpha / aAmp
            val rawA1 = -2f * cosW0
            val rawA2 = 1f - alpha / aAmp

            val invA0 = 1f / rawA0
            b0[i] = rawB0 * invA0
            b1[i] = rawB1 * invA0
            b2[i] = rawB2 * invA0
            a1[i] = rawA1 * invA0
            a2[i] = rawA2 * invA0
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val bytesPerFrame = inputAudioFormat.bytesPerFrame
        if (bytesPerFrame <= 0) return

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val frameCount = remaining / bytesPerFrame
        val output = replaceOutputBuffer(frameCount * bytesPerFrame)

        if (filterState.size < channels * BAND_COUNT * 2) {
            filterState = FloatArray(channels * BAND_COUNT * 2)
        }

        for (frame in 0 until frameCount) {
            for (ch in 0 until channels) {
                var sample = inputBuffer.short.toFloat()

                // Cascade through the 5 biquad band filters
                for (b in 0 until BAND_COUNT) {
                    if (abs(bands[b]) < 0.05f) continue

                    val stateOffset = (ch * BAND_COUNT + b) * 2
                    val s1 = filterState[stateOffset]
                    val s2 = filterState[stateOffset + 1]

                    // Direct Form II Transposed
                    val y = b0[b] * sample + s1
                    val newS1 = b1[b] * sample - a1[b] * y + s2
                    val newS2 = b2[b] * sample - a2[b] * y

                    filterState[stateOffset] = newS1
                    filterState[stateOffset + 1] = newS2

                    sample = y
                }

                val outShort = sample
                    .roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                output.putShort(outShort)
            }
        }

        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit())
        }
        output.flip()
    }

    override fun onFlush() {
        filterState.fill(0f)
    }

    override fun onReset() {
        filterState.fill(0f)
    }
}
