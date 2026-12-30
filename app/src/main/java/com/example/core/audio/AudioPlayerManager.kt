package com.example.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PlayerSourceSlot {
    PRIMARY,
    COMPARE_ORIGINAL,
}

data class AudioPlayerState(
    val title: String = "",
    val primaryUri: Uri? = null,
    val compareOriginalUri: Uri? = null,
    val activeSlot: PlayerSourceSlot = PlayerSourceSlot.PRIMARY,
    val isPlaying: Boolean = false,
    val isPrepared: Boolean = false,
    val currentPositionMs: Int = 0,
    val durationMs: Int = 0,
    val volume: Float = 1f,
    val errorMessage: String? = null,
) {
    val hasTrack: Boolean get() = primaryUri != null
    val canCompareAB: Boolean get() = compareOriginalUri != null && primaryUri != null
}

class AudioPlayerManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var pollJob: Job? = null

    private val _state = MutableStateFlow(AudioPlayerState())
    val state: StateFlow<AudioPlayerState> = _state.asStateFlow()

    fun loadTrack(
        uri: Uri,
        title: String,
        compareOriginalUri: Uri? = null,
        autoPlay: Boolean = true,
    ) {
        _state.update {
            it.copy(
                title = title,
                primaryUri = uri,
                compareOriginalUri = compareOriginalUri,
                activeSlot = PlayerSourceSlot.PRIMARY,
                errorMessage = null,
                currentPositionMs = 0,
                isPrepared = false,
                isPlaying = false,
            )
        }
        prepareUri(uri = uri, startAtMs = 0, autoPlay = autoPlay)
    }

    fun switchCompareSlot(slot: PlayerSourceSlot) {
        val current = _state.value
        if (current.activeSlot == slot) return
        val targetUri = when (slot) {
            PlayerSourceSlot.PRIMARY -> current.primaryUri
            PlayerSourceSlot.COMPARE_ORIGINAL -> current.compareOriginalUri
        } ?: return

        val resumePosition = mediaPlayer?.currentPosition ?: current.currentPositionMs
        val wasPlaying = current.isPlaying
        _state.update { it.copy(activeSlot = slot, errorMessage = null) }
        prepareUri(uri = targetUri, startAtMs = resumePosition, autoPlay = wasPlaying)
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: run {
            val uri = when (_state.value.activeSlot) {
                PlayerSourceSlot.PRIMARY -> _state.value.primaryUri
                PlayerSourceSlot.COMPARE_ORIGINAL -> _state.value.compareOriginalUri
            } ?: return
            prepareUri(uri = uri, startAtMs = _state.value.currentPositionMs, autoPlay = true)
            return
        }
        if (!_state.value.isPrepared) return

        if (mp.isPlaying) {
            mp.pause()
            _state.update { it.copy(isPlaying = false) }
            stopPolling()
        } else {
            mp.start()
            _state.update { it.copy(isPlaying = true) }
            startPolling()
        }
    }

    fun seekTo(positionMs: Int) {
        val mp = mediaPlayer ?: return
        if (!_state.value.isPrepared) return
        val clamped = positionMs.coerceIn(0, _state.value.durationMs.coerceAtLeast(0))
        runCatching { mp.seekTo(clamped) }
        _state.update { it.copy(currentPositionMs = clamped) }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        runCatching { mediaPlayer?.setVolume(clamped, clamped) }
        _state.update { it.copy(volume = clamped) }
    }

    fun stopAndClear() {
        stopPolling()
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _state.value = AudioPlayerState(volume = _state.value.volume)
    }

    fun release() {
        stopAndClear()
        scope.cancel()
    }

    private fun prepareUri(uri: Uri, startAtMs: Int, autoPlay: Boolean) {
        stopPolling()
        runCatching {
            mediaPlayer?.reset()
            mediaPlayer?.release()
        }
        mediaPlayer = null

        val mp = MediaPlayer()
        mediaPlayer = mp
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build(),
            )
            mp.setDataSource(context, uri)
            val vol = _state.value.volume
            mp.setVolume(vol, vol)
            mp.setOnPreparedListener { player ->
                val dur = player.duration.coerceAtLeast(0)
                if (startAtMs in 1..dur) {
                    runCatching { player.seekTo(startAtMs) }
                }
                _state.update {
                    it.copy(
                        isPrepared = true,
                        durationMs = dur,
                        currentPositionMs = startAtMs.coerceIn(0, dur),
                        errorMessage = null,
                    )
                }
                if (autoPlay) {
                    player.start()
                    _state.update { it.copy(isPlaying = true) }
                    startPolling()
                }
            }
            mp.setOnCompletionListener {
                stopPolling()
                _state.update { it.copy(isPlaying = false, currentPositionMs = it.durationMs) }
            }
            mp.setOnErrorListener { _, _, _ ->
                stopPolling()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isPrepared = false,
                        errorMessage = "No se pudo reproducir este archivo de audio en el dispositivo.",
                    )
                }
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            runCatching { mp.release() }
            mediaPlayer = null
            _state.update {
                it.copy(
                    isPlaying = false,
                    isPrepared = false,
                    errorMessage = "Error al abrir el audio: ${e.message}",
                )
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (true) {
                val mp = mediaPlayer
                if (mp != null && _state.value.isPrepared) {
                    val pos = runCatching { mp.currentPosition }.getOrDefault(_state.value.currentPositionMs)
                    _state.update { it.copy(currentPositionMs = pos) }
                }
                delay(200L)
            }
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }
}
