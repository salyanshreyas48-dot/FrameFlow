package com.example.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

data class RecordedVoiceoverResult(
    val file: File,
    val durationMs: Long,
    val anchorPlayheadMs: Long,
)

class VoiceoverRecorder(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startedAtMs: Long = 0L
    private var anchorPlayheadMs: Long = 0L
    private var meterJob: Job? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun startRecording(playheadMs: Long): Boolean {
        if (_isRecording.value) return false
        _errorMessage.value = null
        anchorPlayheadMs = playheadMs.coerceAtLeast(0L)

        val dir = File(context.filesDir, VOICEOVER_DIR).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(dir, "VO_$stamp.m4a")
        currentFile = outFile

        val instance = createMediaRecorder()
        return try {
            instance.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44_100)
                setAudioEncodingBitRate(128_000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = instance
            startedAtMs = System.currentTimeMillis()
            _elapsedMs.value = 0L
            _amplitude.value = 0f
            _isRecording.value = true
            startMeterPolling()
            true
        } catch (t: Throwable) {
            runCatching { instance.reset() }
            runCatching { instance.release() }
            runCatching { outFile.delete() }
            recorder = null
            currentFile = null
            _isRecording.value = false
            _errorMessage.value = t.localizedMessage ?: "Microphone unavailable on this device"
            false
        }
    }

    fun stopRecording(): RecordedVoiceoverResult? {
        meterJob?.cancel()
        val activeRecorder = recorder
        val file = currentFile
        val elapsed = if (startedAtMs > 0L) (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L) else 0L

        recorder = null
        currentFile = null
        _isRecording.value = false
        _amplitude.value = 0f
        _elapsedMs.value = 0L

        if (activeRecorder == null || file == null) {
            return null
        }

        val stoppedCleanly = runCatching {
            activeRecorder.stop()
        }.isSuccess
        runCatching { activeRecorder.reset() }
        runCatching { activeRecorder.release() }

        if (!stoppedCleanly || elapsed < MIN_RECORDING_MS || !file.exists() || file.length() == 0L) {
            runCatching { file.delete() }
            if (elapsed < MIN_RECORDING_MS) {
                _errorMessage.value = "Voiceover too short (hold at least 0.3s)"
            }
            return null
        }

        return RecordedVoiceoverResult(
            file = file,
            durationMs = elapsed,
            anchorPlayheadMs = anchorPlayheadMs,
        )
    }

    fun cancelRecording() {
        meterJob?.cancel()
        val activeRecorder = recorder
        val file = currentFile
        recorder = null
        currentFile = null
        _isRecording.value = false
        _amplitude.value = 0f
        _elapsedMs.value = 0L

        if (activeRecorder != null) {
            runCatching { activeRecorder.stop() }
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
        }
        if (file != null) {
            runCatching { file.delete() }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun release() {
        cancelRecording()
    }

    private fun startMeterPolling() {
        meterJob?.cancel()
        meterJob = scope.launch {
            while (isActive && _isRecording.value) {
                _elapsedMs.value = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
                val raw = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                val normalized = sqrt((raw / 32767f).coerceIn(0f, 1f))
                _amplitude.value = normalized
                delay(50L)
            }
        }
    }

    private fun createMediaRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context.applicationContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

    companion object {
        private const val VOICEOVER_DIR = "voiceovers"
        private const val MIN_RECORDING_MS = 300L
    }
}
