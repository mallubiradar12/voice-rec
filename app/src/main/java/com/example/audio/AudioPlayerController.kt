package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackState(
    val activePath: String? = null,
    val isPlaying: Boolean = false,
    val isPrepared: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val error: String? = null
)

class AudioPlayerController(context: Context) {
    private val tag = "AudioPlayerController"
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pause()
        }
    }

    fun loadAndPlay(filePath: String, startPositionMs: Long = 0L, autoPlay: Boolean = true) {
        val file = File(filePath)
        if (!file.exists()) {
            _state.value = PlaybackState(error = "Audio file is missing on device.")
            return
        }

        if (_state.value.activePath == filePath && _state.value.isPrepared && mediaPlayer != null) {
            if (startPositionMs > 0L) seekTo(startPositionMs)
            if (autoPlay && !_state.value.isPlaying) resume()
            return
        }

        releasePlayer()
        val speed = _state.value.speed
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnPreparedListener { player ->
                    val dur = player.duration.toLong().coerceAtLeast(0L)
                    applyPlaybackSpeed(player, speed)
                    if (startPositionMs in 1..dur) {
                        player.seekTo(startPositionMs.toInt())
                    }
                    _state.value = PlaybackState(
                        activePath = filePath,
                        isPlaying = autoPlay,
                        isPrepared = true,
                        positionMs = startPositionMs.coerceIn(0L, dur),
                        durationMs = dur,
                        speed = speed
                    )
                    if (autoPlay) {
                        requestFocus()
                        player.start()
                        startProgressPolling()
                    }
                }
                setOnCompletionListener { player ->
                    progressJob?.cancel()
                    runCatching { player.seekTo(0) }
                    _state.update { it.copy(isPlaying = false, positionMs = 0L) }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(tag, "MediaPlayer error what=$what extra=$extra")
                    _state.update { it.copy(isPlaying = false, error = "Playback error ($what).") }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
            _state.update {
                it.copy(activePath = filePath, isPrepared = false, isPlaying = false, error = null)
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to prepare player", e)
            _state.value = PlaybackState(error = e.localizedMessage ?: "Cannot play this file.")
        }
    }

    /**
     * Used by the Enhancement Studio for instant A/B comparison between Original and Enhanced audio.
     */
    fun switchSourcePreservePosition(newPath: String, autoPlayIfWasPlaying: Boolean = true) {
        val currentPos = _state.value.positionMs
        val shouldPlay = autoPlayIfWasPlaying && _state.value.isPlaying
        loadAndPlay(newPath, startPositionMs = currentPos, autoPlay = shouldPlay)
    }

    fun togglePlayPause(filePath: String) {
        if (_state.value.activePath == filePath && _state.value.isPrepared) {
            if (_state.value.isPlaying) pause() else resume()
        } else {
            loadAndPlay(filePath, startPositionMs = 0L, autoPlay = true)
        }
    }

    fun resume() {
        val mp = mediaPlayer ?: return
        if (!_state.value.isPrepared) return
        requestFocus()
        runCatching {
            applyPlaybackSpeed(mp, _state.value.speed)
            mp.start()
            _state.update { it.copy(isPlaying = true, error = null) }
            startProgressPolling()
        }
    }

    fun pause() {
        val mp = mediaPlayer ?: return
        progressJob?.cancel()
        runCatching {
            if (mp.isPlaying) mp.pause()
        }
        _state.update {
            it.copy(
                isPlaying = false,
                positionMs = runCatching { mp.currentPosition.toLong() }.getOrDefault(it.positionMs)
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val mp = mediaPlayer ?: return
        if (!_state.value.isPrepared) return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        runCatching { mp.seekTo(clamped.toInt()) }
        _state.update { it.copy(positionMs = clamped) }
    }

    fun skipBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    fun setSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        _state.update { it.copy(speed = safeSpeed) }
        val mp = mediaPlayer ?: return
        if (_state.value.isPrepared) {
            applyPlaybackSpeed(mp, safeSpeed)
        }
    }

    fun stopAndRelease() {
        releasePlayer()
        _state.value = PlaybackState(speed = _state.value.speed)
    }

    private fun applyPlaybackSpeed(mp: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val params = PlaybackParams().setSpeed(speed).setPitch(1.0f)
                val wasPlaying = mp.isPlaying
                mp.playbackParams = params
                if (!wasPlaying) mp.pause()
            }
        }
    }

    private fun startProgressPolling() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && _state.value.isPlaying) {
                    val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(_state.value.positionMs)
                    _state.update { it.copy(positionMs = pos.coerceAtLeast(0L)) }
                }
                delay(60L)
            }
        }
    }

    private fun requestFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
    }

    private fun releasePlayer() {
        progressJob?.cancel()
        progressJob = null
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        }
    }
}
