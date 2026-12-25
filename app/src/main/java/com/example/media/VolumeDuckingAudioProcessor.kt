package com.example.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Real-time AudioProcessor that automatically ducks background music / audio
 * whenever speech or voiceover intervals are present.
 * Uses smooth exponential attack and release gain smoothing to prevent audio pops.
 */
@OptIn(UnstableApi::class)
class VolumeDuckingAudioProcessor(
    private val clipStartOnTimelineMs: Long,
    private val speechIntervalsMs: List<LongRange>,
    duckingAmountDb: Float = -12.0f,
    attackMs: Long = 150L,
    releaseMs: Long = 400L,
) : BaseAudioProcessor() {

    private val targetDuckGain: Float = 10f.pow(duckingAmountDb.coerceIn(-36f, 0f) / 20f)
    private val attackSec: Float = (attackMs.coerceIn(10L, 2000L) / 1000f).coerceAtLeast(0.005f)
    private val releaseSec: Float = (releaseMs.coerceIn(20L, 5000L) / 1000f).coerceAtLeast(0.010f)

    private var basePositionUs: Long = 0L
    private var processedFrames: Long = 0L
    private var currentGain: Float = 1.0f

    // Pre-sorted speech intervals for efficient range checking
    private val sortedIntervals: List<LongRange> = speechIntervalsMs.sortedBy { it.first }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun isActive(): Boolean =
        super.isActive() && sortedIntervals.isNotEmpty() && targetDuckGain < 0.95f

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val bytesPerFrame = inputAudioFormat.bytesPerFrame
        if (bytesPerFrame <= 0) return

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val frameCount = remaining / bytesPerFrame
        val output = replaceOutputBuffer(frameCount * bytesPerFrame)

        val attackAlpha = exp(-1.0f / (attackSec * sampleRate))
        val releaseAlpha = exp(-1.0f / (releaseSec * sampleRate))

        for (frame in 0 until frameCount) {
            val clipOffsetMs = (basePositionUs + (processedFrames * 1_000_000L) / sampleRate) / 1_000L
            val timelinePosMs = clipStartOnTimelineMs + clipOffsetMs

            val isSpeechActive = isTimelinePosInSpeech(timelinePosMs)
            val desiredGain = if (isSpeechActive) targetDuckGain else 1.0f

            // Smoothly track desired gain
            currentGain = if (desiredGain < currentGain) {
                desiredGain + attackAlpha * (currentGain - desiredGain)
            } else {
                desiredGain + releaseAlpha * (currentGain - desiredGain)
            }

            for (ch in 0 until channels) {
                val sample = inputBuffer.short.toInt()
                val ducked = (sample * currentGain)
                    .roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                output.putShort(ducked)
            }
            processedFrames++
        }

        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit())
        }
        output.flip()
    }

    private fun isTimelinePosInSpeech(timelinePosMs: Long): Boolean {
        for (range in sortedIntervals) {
            if (timelinePosMs in range) return true
            if (range.first > timelinePosMs) break
        }
        return false
    }

    override fun onFlush() {
        basePositionUs = 0L
        processedFrames = 0L
        currentGain = 1.0f
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        basePositionUs = streamMetadata.positionOffsetUs.coerceAtLeast(0L)
        processedFrames = 0L
        currentGain = 1.0f
    }

    override fun onReset() {
        basePositionUs = 0L
        processedFrames = 0L
        currentGain = 1.0f
    }
}
