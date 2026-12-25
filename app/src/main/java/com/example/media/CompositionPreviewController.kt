package com.example.media

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoGraph
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MultipleInputVideoGraph
import androidx.media3.effect.SingleInputVideoGraph
import androidx.media3.transformer.CompositionPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class, ExperimentalApi::class)
class CompositionPreviewController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var compositionPlayer: CompositionPlayer? = null
    private var currentVideoMode: CompositionVideoMode? = null
    private var activeCompositionResult: BuiltCompositionResult? = null
    private var playbackTickerJob: Job? = null
    private var fallbackSingleVideoFactory: (() -> BuiltCompositionResult)? = null

    private val _playerState = MutableStateFlow<Player?>(null)
    val player: StateFlow<Player?> = _playerState.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _playerError = MutableStateFlow<String?>(null)
    val playerError: StateFlow<String?> = _playerError.asStateFlow()

    private val _videoMode = MutableStateFlow(CompositionVideoMode.NONE)
    val videoMode: StateFlow<CompositionVideoMode> = _videoMode.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            if (isPlaying) {
                startPlayerPositionPolling()
            } else {
                playbackTickerJob?.cancel()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                _isPlaying.value = false
                playbackTickerJob?.cancel()
                val duration = activeCompositionResult?.totalDurationMs ?: 0L
                _positionMs.value = duration
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _isPlaying.value = false
            playbackTickerJob?.cancel()

            // Safe fallback for lower-end devices when multi-video compositor/decoders fail
            if (currentVideoMode == CompositionVideoMode.MULTI_VIDEO) {
                val fallback = fallbackSingleVideoFactory?.invoke()
                if (fallback != null && fallback.composition != null) {
                    updateComposition(fallback, fallbackBuilder = null)
                    _playerError.value = "Multi-video unsupported on this GPU; switched to primary track"
                    return
                }
            }
            _playerError.value = error.localizedMessage ?: "Preview playback error"
        }
    }

    fun updateComposition(
        built: BuiltCompositionResult,
        fallbackBuilder: (() -> BuiltCompositionResult)? = null,
    ) {
        val previousDuration = activeCompositionResult?.totalDurationMs ?: 0L
        activeCompositionResult = built
        fallbackSingleVideoFactory = fallbackBuilder
        _videoMode.value = built.videoMode
        _playerError.value = null

        val clampedPos = _positionMs.value.coerceIn(0L, built.totalDurationMs.coerceAtLeast(0L))
        if (clampedPos != _positionMs.value || previousDuration != built.totalDurationMs) {
            _positionMs.value = clampedPos
        }

        val composition = built.composition
        if (composition == null) {
            releasePlayerOnly()
            return
        }

        val needsNewPlayer = compositionPlayer == null || currentVideoMode != built.videoMode

        if (needsNewPlayer) {
            releasePlayerOnly()
            val graphFactory: VideoGraph.Factory = selectVideoGraphFactory(built.videoMode)
            val builder = CompositionPlayer.Builder(context.applicationContext)
                .setLooper(Looper.getMainLooper())
                .setVideoGraphFactory(graphFactory)
            val newPlayer = builder.build().also { cp ->
                cp.addListener(playerListener)
            }
            compositionPlayer = newPlayer
            currentVideoMode = built.videoMode
            _playerState.value = newPlayer
        }

        compositionPlayer?.let { cp ->
            val wasPlaying = cp.isPlaying
            cp.setComposition(composition)
            cp.prepare()
            cp.seekTo(clampedPos)
            if (wasPlaying) {
                cp.play()
            }
        }
    }

    fun togglePlayPause() {
        if (_isPlaying.value) {
            pause()
        } else {
            play()
        }
    }

    fun play() {
        val totalDuration = activeCompositionResult?.totalDurationMs ?: 0L
        if (totalDuration <= 0L) return

        if (_positionMs.value >= totalDuration) {
            _positionMs.value = 0L
            compositionPlayer?.seekTo(0L)
        }

        val cp = compositionPlayer
        if (cp != null && activeCompositionResult?.hasPlayableMedia == true) {
            cp.play()
        } else {
            startStubPlaybackClock(totalDuration)
        }
    }

    fun pause() {
        playbackTickerJob?.cancel()
        compositionPlayer?.pause()
        _isPlaying.value = false
    }

    fun seekTo(targetMs: Long) {
        val totalDuration = activeCompositionResult?.totalDurationMs ?: 0L
        val clamped = targetMs.coerceIn(0L, totalDuration.coerceAtLeast(0L))
        _positionMs.value = clamped
        compositionPlayer?.seekTo(clamped)
    }

    fun stepFrame(deltaFrames: Int, fps: Int) {
        pause()
        val frameDurationMs = (1_000L / fps.coerceAtLeast(1)).coerceAtLeast(16L)
        seekTo(_positionMs.value + deltaFrames * frameDurationMs)
    }

    fun clearSurfaceSafely() {
        compositionPlayer?.clearVideoSurface()
    }

    fun release() {
        playbackTickerJob?.cancel()
        releasePlayerOnly()
    }

    private fun releasePlayerOnly() {
        playbackTickerJob?.cancel()
        _isPlaying.value = false
        compositionPlayer?.let { cp ->
            runCatching { cp.removeListener(playerListener) }
            runCatching { cp.stop() }
            runCatching { cp.clearVideoSurface() }
            runCatching { cp.release() }
        }
        compositionPlayer = null
        currentVideoMode = null
        _playerState.value = null
    }

    companion object {
        fun selectVideoGraphFactory(videoMode: CompositionVideoMode): VideoGraph.Factory =
            when (videoMode) {
                CompositionVideoMode.MULTI_VIDEO -> MultipleInputVideoGraph.Factory()
                CompositionVideoMode.AUDIO_ONLY,
                CompositionVideoMode.SINGLE_VIDEO,
                CompositionVideoMode.NONE,
                -> SingleInputVideoGraph.Factory()
            }
    }

    private fun startPlayerPositionPolling() {
        playbackTickerJob?.cancel()
        playbackTickerJob = scope.launch {
            while (isActive) {
                val cp = compositionPlayer ?: break
                val duration = activeCompositionResult?.totalDurationMs ?: cp.duration.coerceAtLeast(0L)
                _positionMs.value = cp.currentPosition.coerceIn(0L, duration.coerceAtLeast(0L))
                delay(16L)
            }
        }
    }

    private fun startStubPlaybackClock(totalDurationMs: Long) {
        playbackTickerJob?.cancel()
        _isPlaying.value = true
        playbackTickerJob = scope.launch {
            var lastTick = System.currentTimeMillis()
            while (isActive && _isPlaying.value) {
                delay(16L)
                val now = System.currentTimeMillis()
                val elapsed = (now - lastTick).coerceAtLeast(0L)
                lastTick = now
                val next = _positionMs.value + elapsed
                if (next >= totalDurationMs) {
                    _positionMs.value = totalDurationMs
                    _isPlaying.value = false
                } else {
                    _positionMs.value = next
                }
            }
        }
    }
}
