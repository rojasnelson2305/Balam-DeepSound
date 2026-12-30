package com.example.music.service

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.music.data.MusicTrackEntity
import com.example.music.data.RepeatModeOption
import com.google.common.util.concurrent.ListenableFuture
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

data class MusicPlaybackState(
    val connected: Boolean = false,
    val queue: List<MusicTrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val currentTrack: MusicTrackEntity? = null,
    val currentPlaylistId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val volumeFraction: Float = 0.7f,
    val errorMessage: String? = null,
) {
    val hasTrack: Boolean get() = currentTrack != null
}

class MusicPlayerController(
    private val context: Context,
    private val onPersistPlayback: (trackUri: String, positionMs: Long, playlistId: Long?, queueUris: List<String>) -> Unit,
    private val onPlaybackError: (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var lastPersistTimestamp = 0L

    private val _state = MutableStateFlow(
        MusicPlaybackState(volumeFraction = readSystemVolumeFraction()),
    )
    val state: StateFlow<MusicPlaybackState> = _state.asStateFlow()

    private var pendingRestore: PendingRestore? = null

    private data class PendingRestore(
        val queue: List<MusicTrackEntity>,
        val startIndex: Int,
        val positionMs: Long,
        val playlistId: Long?,
        val shuffle: Boolean,
        val repeatMode: RepeatModeOption,
        val autoPlay: Boolean,
    )

    fun connect() {
        if (controllerFuture != null) return
        if (android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            return
        }
        val component = ComponentName(context, BalamMediaService::class.java)
        val serviceInfo = runCatching {
            context.packageManager.resolveService(
                android.content.Intent("androidx.media3.session.MediaSessionService").setComponent(component),
                0,
            )
        }.getOrNull()
        if (serviceInfo == null) return

        val future = runCatching {
            val sessionToken = SessionToken(context, component)
            MediaController.Builder(context, sessionToken).buildAsync()
        }.getOrNull() ?: return

        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mc ->
                    controller = mc
                    setupListener(mc)
                    _state.update { it.copy(connected = true, volumeFraction = readSystemVolumeFraction()) }
                    pendingRestore?.let { req ->
                        pendingRestore = null
                        applyQueueInternal(mc, req)
                    } ?: syncFromController(mc)
                }.onFailure { err ->
                    onPlaybackError("No se pudo iniciar el servicio de reproducción: ${err.localizedMessage ?: "error"}")
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun setupListener(mc: MediaController) {
        mc.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
                if (isPlaying) {
                    startProgressLoop()
                } else {
                    stopProgressLoop()
                    persistCurrent(force = true)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncFromController(mc)
                persistCurrent(force = true)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                syncFromController(mc)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _state.update { it.copy(repeatMode = fromMedia3Repeat(repeatMode)) }
            }

            override fun onPlayerError(error: PlaybackException) {
                val msg = "No se pudo reproducir este archivo de audio (${error.errorCodeName})."
                _state.update { it.copy(errorMessage = msg, isPlaying = false) }
                onPlaybackError(msg)
            }
        })
    }

    fun playQueue(
        tracks: List<MusicTrackEntity>,
        startIndex: Int,
        playlistId: Long? = null,
        shuffle: Boolean = _state.value.shuffleEnabled,
        repeatMode: RepeatModeOption = _state.value.repeatMode,
    ) {
        if (tracks.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val req = PendingRestore(
            queue = tracks,
            startIndex = safeIdx,
            positionMs = 0L,
            playlistId = playlistId,
            shuffle = shuffle,
            repeatMode = repeatMode,
            autoPlay = true,
        )
        val mc = controller
        if (mc == null) {
            pendingRestore = req
            _state.update {
                it.copy(
                    queue = tracks,
                    currentIndex = safeIdx,
                    currentTrack = tracks[safeIdx],
                    currentPlaylistId = playlistId,
                    durationMs = tracks[safeIdx].durationMs,
                    positionMs = 0L,
                    shuffleEnabled = shuffle,
                    repeatMode = repeatMode,
                )
            }
            connect()
        } else {
            applyQueueInternal(mc, req)
        }
    }

    fun restoreLastSession(
        tracks: List<MusicTrackEntity>,
        startIndex: Int,
        positionMs: Long,
        playlistId: Long?,
        shuffle: Boolean,
        repeatMode: RepeatModeOption,
    ) {
        if (tracks.isEmpty() || _state.value.hasTrack) return
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val req = PendingRestore(
            queue = tracks,
            startIndex = safeIdx,
            positionMs = positionMs.coerceAtLeast(0L),
            playlistId = playlistId,
            shuffle = shuffle,
            repeatMode = repeatMode,
            autoPlay = false,
        )
        _state.update {
            it.copy(
                queue = tracks,
                currentIndex = safeIdx,
                currentTrack = tracks[safeIdx],
                currentPlaylistId = playlistId,
                durationMs = tracks[safeIdx].durationMs,
                positionMs = positionMs.coerceAtLeast(0L),
                shuffleEnabled = shuffle,
                repeatMode = repeatMode,
                isPlaying = false,
            )
        }
        val mc = controller
        if (mc != null && mc.mediaItemCount == 0) {
            applyQueueInternal(mc, req)
        } else if (mc == null) {
            pendingRestore = req
        }
    }

    private fun applyQueueInternal(mc: MediaController, req: PendingRestore) {
        val items = req.queue.map { it.toMediaItem() }
        mc.shuffleModeEnabled = req.shuffle
        mc.repeatMode = toMedia3Repeat(req.repeatMode)
        mc.setMediaItems(items, req.startIndex, req.positionMs)
        mc.prepare()
        if (req.autoPlay) {
            mc.play()
        } else {
            mc.pause()
        }
        _state.update {
            it.copy(
                queue = req.queue,
                currentIndex = req.startIndex,
                currentTrack = req.queue.getOrNull(req.startIndex),
                currentPlaylistId = req.playlistId,
                positionMs = req.positionMs,
                durationMs = req.queue.getOrNull(req.startIndex)?.durationMs ?: 0L,
                shuffleEnabled = req.shuffle,
                repeatMode = req.repeatMode,
                errorMessage = null,
            )
        }
        persistCurrent(force = true)
    }

    fun togglePlayPause() {
        val mc = controller ?: run {
            connect()
            return
        }
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.playbackState == Player.STATE_ENDED) {
                mc.seekTo(0L)
            }
            if (mc.mediaItemCount > 0) {
                mc.prepare()
                mc.play()
            }
        }
    }

    fun playNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
            if (!mc.isPlaying) mc.play()
        } else if (mc.mediaItemCount > 0) {
            mc.seekTo(0, 0L)
            mc.play()
        }
    }

    fun playPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3000L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        mc.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        persistCurrent(force = true)
    }

    fun removeTrackFromQueue(contentUri: String) {
        removeTracksFromQueue(setOf(contentUri))
    }

    fun removeTracksFromQueue(contentUris: Set<String>) {
        if (contentUris.isEmpty()) return
        val currentQueue = _state.value.queue
        val removeIndices = currentQueue.mapIndexedNotNull { idx, t ->
            if (t.contentUri in contentUris) idx else null
        }
        if (removeIndices.isEmpty()) return

        val mc = controller
        if (mc != null) {
            removeIndices.sortedDescending().forEach { idx ->
                if (idx in 0 until mc.mediaItemCount) {
                    mc.removeMediaItem(idx)
                }
            }
            if (mc.mediaItemCount == 0) {
                mc.pause()
            }
        }

        val oldCurUri = _state.value.currentTrack?.contentUri
        val wasCurrentRemoved = oldCurUri != null && oldCurUri in contentUris
        val newQueue = currentQueue.filterNot { it.contentUri in contentUris }
        val newIndex = if (newQueue.isEmpty()) {
            -1
        } else if (wasCurrentRemoved) {
            _state.value.currentIndex.coerceIn(0, newQueue.lastIndex)
        } else {
            newQueue.indexOfFirst { it.contentUri == oldCurUri }.coerceAtLeast(0)
        }
        val newTrack = newQueue.getOrNull(newIndex)
        _state.update {
            it.copy(
                queue = newQueue,
                currentIndex = newIndex,
                currentTrack = newTrack,
                durationMs = if (wasCurrentRemoved) (newTrack?.durationMs ?: 0L) else it.durationMs,
                positionMs = if (wasCurrentRemoved) 0L else it.positionMs,
                isPlaying = if (newQueue.isEmpty()) false else it.isPlaying,
            )
        }
        if (newTrack != null) {
            persistCurrent(force = true)
        }
    }

    fun setShuffleEnabled(enabled: Boolean) {
        controller?.shuffleModeEnabled = enabled
        _state.update { it.copy(shuffleEnabled = enabled) }
    }

    fun cycleRepeatMode(): RepeatModeOption {
        val next = when (_state.value.repeatMode) {
            RepeatModeOption.OFF -> RepeatModeOption.ALL
            RepeatModeOption.ALL -> RepeatModeOption.ONE
            RepeatModeOption.ONE -> RepeatModeOption.OFF
        }
        controller?.repeatMode = toMedia3Repeat(next)
        _state.update { it.copy(repeatMode = next) }
        return next
    }

    fun setRepeatMode(mode: RepeatModeOption) {
        controller?.repeatMode = toMedia3Repeat(mode)
        _state.update { it.copy(repeatMode = mode) }
    }

    fun setSystemVolumeFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (clamped * max).toInt().coerceIn(0, max)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
        _state.update { it.copy(volumeFraction = clamped) }
    }

    fun refreshVolumeFraction() {
        _state.update { it.copy(volumeFraction = readSystemVolumeFraction()) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private fun readSystemVolumeFraction(): Float {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (current.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    private fun syncFromController(mc: MediaController) {
        val queue = _state.value.queue
        val idx = mc.currentMediaItemIndex
        val track = mc.currentMediaItem?.mediaId?.let { id ->
            queue.firstOrNull { it.contentUri == id }
        } ?: queue.getOrNull(idx)
        val rawDur = mc.duration
        val duration = if (rawDur > 0L) rawDur else (track?.durationMs ?: 0L)

        _state.update {
            it.copy(
                currentIndex = idx,
                currentTrack = track ?: it.currentTrack,
                isPlaying = mc.isPlaying,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = duration.coerceAtLeast(0L),
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = fromMedia3Repeat(mc.repeatMode),
                volumeFraction = readSystemVolumeFraction(),
            )
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val mc = controller ?: break
                val pos = mc.currentPosition.coerceAtLeast(0L)
                val rawDur = mc.duration
                _state.update {
                    it.copy(
                        positionMs = pos,
                        durationMs = if (rawDur > 0L) rawDur else it.durationMs,
                        volumeFraction = readSystemVolumeFraction(),
                    )
                }
                val now = System.currentTimeMillis()
                if (now - lastPersistTimestamp >= 5000L) {
                    persistCurrent(force = false)
                }
                delay(500L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun persistCurrent(force: Boolean) {
        val s = _state.value
        val track = s.currentTrack ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastPersistTimestamp < 4000L) return
        lastPersistTimestamp = now
        onPersistPlayback(
            track.contentUri,
            s.positionMs,
            s.currentPlaylistId,
            s.queue.map { it.contentUri },
        )
    }

    private fun MusicTrackEntity.toMediaItem(): MediaItem {
        val extras = Bundle().apply {
            putString("format", format)
            putLong("albumId", albumId)
            putString("folderName", folderName)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(contentUri)
            .setUri(Uri.parse(contentUri))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun toMedia3Repeat(mode: RepeatModeOption): Int = when (mode) {
        RepeatModeOption.OFF -> Player.REPEAT_MODE_OFF
        RepeatModeOption.ONE -> Player.REPEAT_MODE_ONE
        RepeatModeOption.ALL -> Player.REPEAT_MODE_ALL
    }

    private fun fromMedia3Repeat(mode: Int): RepeatModeOption = when (mode) {
        Player.REPEAT_MODE_ONE -> RepeatModeOption.ONE
        Player.REPEAT_MODE_ALL -> RepeatModeOption.ALL
        else -> RepeatModeOption.OFF
    }

    fun release() {
        persistCurrent(force = true)
        stopProgressLoop()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        scope.cancel()
    }
}
