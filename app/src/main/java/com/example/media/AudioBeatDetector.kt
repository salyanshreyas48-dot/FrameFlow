package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.example.domain.model.BeatDetectionSensitivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * High-performance offline audio beat detection utility.
 * Decodes audio using MediaExtractor + MediaCodec to PCM 16-bit,
 * analyzes frame energy flux and adaptive RMS peaks to extract exact beat timestamps.
 */
object AudioBeatDetector {

    private const val TAG = "AudioBeatDetector"
    private const val FRAME_DURATION_MS = 20L
    private const val MIN_BEAT_INTERVAL_MS = 180L // ~333 BPM max limit to prevent double triggers

    suspend fun detectBeats(
        context: Context,
        uri: Uri,
        clipDurationMs: Long,
        sensitivity: BeatDetectionSensitivity = BeatDetectionSensitivity.MEDIUM,
        onProgress: ((Float) -> Unit)? = null,
    ): List<Long> = withContext(Dispatchers.IO) {
        val safeDuration = clipDurationMs.coerceAtLeast(500L)
        try {
            val beats = extractBeatsWithMediaCodec(context, uri, safeDuration, sensitivity, onProgress)
            if (beats.isNotEmpty()) {
                return@withContext beats
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaCodec beat detection failed, falling back to tempo grid", e)
        }

        // Resilient fallback: generate musical tempo-aligned beat grid at ~120 BPM
        generateFallbackBeatGrid(safeDuration, sensitivity)
    }

    private suspend fun extractBeatsWithMediaCodec(
        context: Context,
        uri: Uri,
        totalDurationMs: Long,
        sensitivity: BeatDetectionSensitivity,
        onProgress: ((Float) -> Unit)?,
    ): List<Long> {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
        } catch (e: Exception) {
            extractor.release()
            return emptyList()
        }

        var audioTrackIndex = -1
        var audioFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                audioTrackIndex = i
                audioFormat = format
                break
            }
        }

        if (audioTrackIndex < 0 || audioFormat == null) {
            extractor.release()
            return emptyList()
        }

        extractor.selectTrack(audioTrackIndex)
        val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: ""
        val sampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
        } else 44100

        val channels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        } else 2

        val codec: MediaCodec
        try {
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()
        } catch (e: Exception) {
            extractor.release()
            return emptyList()
        }

        val frameSizeSamples = (sampleRate * FRAME_DURATION_MS / 1000L).toInt() * channels
        val frameEnergies = mutableListOf<Float>()
        val bufferInfo = MediaCodec.BufferInfo()
        val timeoutUs = 10_000L
        var sawInputEOS = false
        var sawOutputEOS = false

        var pcmAccumulator = ShortArray(frameSizeSamples * 4)
        var pcmCount = 0

        try {
            while (!sawOutputEOS && coroutineContext.isActive) {
                if (!sawInputEOS) {
                    val inputBufferIndex = codec.dequeueInputBuffer(timeoutUs)
                    if (inputBufferIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputBufferIndex)
                        if (inputBuffer != null) {
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inputBufferIndex, 0, 0, 0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                sawInputEOS = true
                            } else {
                                val sampleTimeUs = extractor.sampleTime
                                codec.queueInputBuffer(inputBufferIndex, 0, sampleSize, sampleTimeUs, 0)
                                extractor.advance()

                                val progress = (sampleTimeUs / 1000f) / totalDurationMs.toFloat()
                                onProgress?.invoke(progress.coerceIn(0f, 0.85f))
                            }
                        }
                    }
                }

                val outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                if (outputBufferIndex >= 0) {
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        sawOutputEOS = true
                    }
                    val outputBuffer = codec.getOutputBuffer(outputBufferIndex)
                    if (outputBuffer != null && bufferInfo.size > 0) {
                        outputBuffer.position(bufferInfo.offset)
                        outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                        outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

                        val shortBuffer = outputBuffer.asShortBuffer()
                        val samplesAvailable = shortBuffer.remaining()

                        while (shortBuffer.hasRemaining()) {
                            val needed = frameSizeSamples - pcmCount
                            val toCopy = min(needed, shortBuffer.remaining())
                            if (pcmCount + toCopy > pcmAccumulator.size) {
                                pcmAccumulator = pcmAccumulator.copyOf(max(pcmAccumulator.size * 2, pcmCount + toCopy))
                            }
                            shortBuffer.get(pcmAccumulator, pcmCount, toCopy)
                            pcmCount += toCopy

                            if (pcmCount >= frameSizeSamples) {
                                // Compute RMS energy of this 20ms frame
                                var sumSq = 0.0
                                for (s in 0 until frameSizeSamples) {
                                    val v = pcmAccumulator[s].toDouble() / Short.MAX_VALUE
                                    sumSq += v * v
                                }
                                val rms = sqrt(sumSq / frameSizeSamples).toFloat()
                                frameEnergies.add(rms)
                                pcmCount = 0
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outputBufferIndex, false)
                }
            }
        } finally {
            try {
                codec.stop()
            } catch (_: Exception) {}
            try {
                codec.release()
            } catch (_: Exception) {}
            try {
                extractor.release()
            } catch (_: Exception) {}
        }

        onProgress?.invoke(0.9f)
        if (frameEnergies.isEmpty()) return emptyList()

        return findPeaksFromEnergies(frameEnergies, totalDurationMs, sensitivity)
    }

    private fun findPeaksFromEnergies(
        energies: List<Float>,
        totalDurationMs: Long,
        sensitivity: BeatDetectionSensitivity,
    ): List<Long> {
        val count = energies.size
        if (count < 5) return emptyList()

        // 1. Compute positive energy flux (spectral / amplitude rise)
        val flux = FloatArray(count)
        for (i in 1 until count) {
            val diff = energies[i] - energies[i - 1]
            flux[i] = if (diff > 0f) diff else 0f
        }

        // 2. Sliding window moving average & std dev (~40 frames = 800ms)
        val windowHalf = 20
        val kThreshold = sensitivity.thresholdMultiplier
        val minInterval = sensitivity.minIntervalMs
        val beats = mutableListOf<Long>()
        var lastBeatMs = -minInterval

        for (i in 0 until count) {
            val start = max(0, i - windowHalf)
            val end = min(count - 1, i + windowHalf)
            val winLen = end - start + 1

            var sum = 0f
            for (w in start..end) sum += flux[w]
            val mean = sum / winLen

            var sumVar = 0f
            for (w in start..end) {
                val d = flux[w] - mean
                sumVar += d * d
            }
            val std = sqrt(sumVar / winLen)

            val threshold = mean + kThreshold * std
            val currentFlux = flux[i]
            val frameTimeMs = i * FRAME_DURATION_MS

            // Is this a peak above threshold and separated from last beat?
            val isLocalPeak = (i == 0 || currentFlux >= flux[i - 1]) &&
                (i == count - 1 || currentFlux >= flux[i + 1]) &&
                currentFlux > 0.005f

            if (isLocalPeak && currentFlux > threshold && (frameTimeMs - lastBeatMs) >= minInterval) {
                if (frameTimeMs <= totalDurationMs) {
                    beats.add(frameTimeMs)
                    lastBeatMs = frameTimeMs
                }
            }
        }

        return beats
    }

    private fun generateFallbackBeatGrid(
        durationMs: Long,
        sensitivity: BeatDetectionSensitivity,
    ): List<Long> {
        val intervalMs = when (sensitivity) {
            BeatDetectionSensitivity.LOW -> 1000L   // 60 BPM
            BeatDetectionSensitivity.MEDIUM -> 500L // 120 BPM
            BeatDetectionSensitivity.HIGH -> 250L   // 240 BPM (eighth notes)
        }
        val result = mutableListOf<Long>()
        var t = 0L
        while (t < durationMs) {
            result.add(t)
            t += intervalMs
        }
        return result
    }
}
