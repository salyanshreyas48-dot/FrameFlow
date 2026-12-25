package com.example.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.domain.model.KeyframeEvaluator
import com.example.domain.model.KeyframeTrack
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Real-time PCM 16-bit AudioProcessor that applies per-clip linear gain (0.0x - 2.0x),
 * optional volume keyframe automation, and linear fade-in / fade-out envelopes.
 */
@OptIn(UnstableApi::class)
class ClipGainAndFadeAudioProcessor(
    gain: Float = 1.0f,
    fadeInMs: Long = 0L,
    fadeOutMs: Long = 0L,
    totalDurationMs: Long = 0L,
    private val volumeKeyframeTrack: KeyframeTrack<Float>? = null,
) : BaseAudioProcessor() {

    private val clampedGain: Float = gain.coerceIn(0.0f, 2.0f)
    private val safeDurationMs: Long = totalDurationMs.coerceAtLeast(0L)
    private val safeFadeInMs: Long = fadeInMs.coerceIn(0L, safeDurationMs)
    private val safeFadeOutMs: Long = fadeOutMs.coerceIn(0L, (safeDurationMs - safeFadeInMs).coerceAtLeast(0L))

    private var basePositionUs: Long = 0L
    private var processedFrames: Long = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun isActive(): Boolean =
        super.isActive() && (
            clampedGain != 1.0f ||
                safeFadeInMs > 0L ||
                safeFadeOutMs > 0L ||
                volumeKeyframeTrack?.isNotEmpty == true
            )

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val bytesPerFrame = inputAudioFormat.bytesPerFrame
        if (bytesPerFrame <= 0) return

        val channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val frameCount = remaining / bytesPerFrame
        val output = replaceOutputBuffer(frameCount * bytesPerFrame)

        for (frame in 0 until frameCount) {
            val framePosMs = (basePositionUs + (processedFrames * 1_000_000L) / sampleRate) / 1_000L
            val multiplier = computeSampleMultiplierForMs(framePosMs)

            for (ch in 0 until channelCount) {
                val sample = inputBuffer.short.toInt()
                val scaled = (sample * multiplier)
                    .roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                output.putShort(scaled)
            }
            processedFrames++
        }

        // Consume any trailing partial frame bytes if present
        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit())
        }
        output.flip()
    }

    override fun onFlush() {
        basePositionUs = 0L
        processedFrames = 0L
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        basePositionUs = streamMetadata.positionOffsetUs.coerceAtLeast(0L)
        processedFrames = 0L
    }

    override fun onReset() {
        basePositionUs = 0L
        processedFrames = 0L
    }

    fun computeSampleMultiplierForMs(positionMs: Long): Float {
        var multiplier = if (volumeKeyframeTrack?.isNotEmpty == true) {
            KeyframeEvaluator.evaluate(volumeKeyframeTrack, positionMs, clampedGain).coerceIn(0f, 2f)
        } else {
            clampedGain
        }
        if (safeFadeInMs > 0L && positionMs < safeFadeInMs) {
            val ratio = (positionMs.coerceAtLeast(0L).toFloat() / safeFadeInMs.toFloat()).coerceIn(0f, 1f)
            multiplier *= ratio
        }
        if (safeFadeOutMs > 0L && safeDurationMs > 0L) {
            val fadeOutStartMs = (safeDurationMs - safeFadeOutMs).coerceAtLeast(0L)
            if (positionMs >= fadeOutStartMs) {
                val remainingMs = (safeDurationMs - positionMs).coerceAtLeast(0L)
                val ratio = (remainingMs.toFloat() / safeFadeOutMs.toFloat()).coerceIn(0f, 1f)
                multiplier *= ratio
            }
        }
        return multiplier
    }
}
