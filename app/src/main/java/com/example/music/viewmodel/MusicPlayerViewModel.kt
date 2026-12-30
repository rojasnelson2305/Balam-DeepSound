package com.example.music.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.BalamDatabase
import com.example.music.data.AllowedTrackEntity
import com.example.music.data.AlbumArtLoader
import com.example.music.data.AlbumSummary
import com.example.music.data.ArtistSummary
import com.example.music.data.EqPreset
import com.example.music.data.ExcludedFolderEntity
import com.example.music.data.ExcludedTrackEntity
import com.example.music.data.FolderSummary
import com.example.music.data.MediaStoreScanner
import com.example.music.data.MusicRepository
import com.example.music.data.MusicSortOrder
import com.example.music.data.MusicTrackEntity
import com.example.music.data.OmittedFolderTrackEntity
import com.example.music.data.PlayerPreferences
import com.example.music.data.PlayerSettingsData
import com.example.music.data.PlaylistEntity
import com.example.music.data.PlaylistItemEntity
import com.example.music.data.RepeatModeOption
import com.example.music.data.VisualizerStyle
import com.example.music.service.AudioEffectsController
import com.example.music.service.AudioEffectsState
import com.example.music.service.BalamMediaService
import com.example.music.service.MusicPlaybackState
import com.example.music.service.MusicPlayerController
import com.example.music.theme.PlayerThemePreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class LibraryCategoryTab(val displayName: String) {
    SONGS("Canciones"),
    ALBUMS("Álbumes"),
    ARTISTS("Artistas"),
    FOLDERS("Carpetas"),
}

data class PlaylistWithItems(
    val playlist: PlaylistEntity,
    val items: List<Pair<PlaylistItemEntity, MusicTrackEntity>>,
) {
    val trackCount: Int get() = items.size
}

data class MusicLibraryUiState(
    val hasAudioPermission: Boolean = false,
    val isScanning: Boolean = false,
    val hasScannedOnce: Boolean = false,
    val searchQuery: String = "",
    val sortOrder: MusicSortOrder = MusicSortOrder.TITLE,
    val allTracks: List<MusicTrackEntity> = emptyList(),
    val filteredTracks: List<MusicTrackEntity> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val folders: List<FolderSummary> = emptyList(),
    val favoriteUris: Set<String> = emptySet(),
    val favoriteTracks: List<MusicTrackEntity> = emptyList(),
    val playlists: List<PlaylistWithItems> = emptyList(),
    val excludedFolders: List<ExcludedFolderEntity> = emptyList(),
    val excludedTracks: List<ExcludedTrackEntity> = emptyList(),
    val omittedFolderTracks: Map<String, List<OmittedFolderTrackEntity>> = emptyMap(),
    val allowedTracks: List<AllowedTrackEntity> = emptyList(),
    val message: String? = null,
) {
    val totalOmittedCount: Int get() = excludedFolders.size + excludedTracks.size
}

data class FolderOmitStats(
    val folderPath: String,
    val folderName: String,
    val directCount: Int,
    val subfolderCount: Int,
    val totalWithSubfolders: Int,
)

class MusicPlayerViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val repository = MusicRepository(BalamDatabase.getInstance(application).musicDao())
    val preferences = PlayerPreferences(application)
    private val effectsController = AudioEffectsController(application)

    private val playerController = MusicPlayerController(
        context = application,
        onPersistPlayback = { uri, pos, playlistId, queueUris ->
            viewModelScope.launch {
                preferences.saveLastPlayback(uri, pos, playlistId, queueUris)
            }
        },
        onPlaybackError = { msg ->
            _metaState.update { it.copy(message = msg) }
        },
    )

    private data class MetaState(
        val hasAudioPermission: Boolean = false,
        val isScanning: Boolean = false,
        val hasScannedOnce: Boolean = false,
        val searchQuery: String = "",
        val sortOrder: MusicSortOrder = MusicSortOrder.TITLE,
        val message: String? = null,
    )

    private val _metaState = MutableStateFlow(
        MetaState(hasAudioPermission = MediaStoreScanner.hasAudioPermission(application)),
    )

    val settings: StateFlow<PlayerSettingsData> = preferences.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlayerSettingsData(),
    )

    val playbackState: StateFlow<MusicPlaybackState> = playerController.state
    val effectsState: StateFlow<AudioEffectsState> = effectsController.state

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _sleepTimerRemainingMs = MutableStateFlow(0L)
    val sleepTimerRemainingMs: StateFlow<Long> = _sleepTimerRemainingMs.asStateFlow()
    private var localTimerJob: Job? = null
    private var didAttemptRestore = false

    val libraryState: StateFlow<MusicLibraryUiState> = combine(
        _metaState,
        repository.allTracks,
        repository.favoriteUris,
        repository.playlists,
        repository.allPlaylistItems,
    ) { meta, tracks, favUris, playlists, playlistItems ->
        val favSet = favUris.toSet()
        val trackMap = tracks.associateBy { it.contentUri }
        val sorted = sortTracks(tracks, meta.sortOrder)
        val filtered = filterTracks(sorted, meta.searchQuery)
        val favTracks = favUris.mapNotNull { trackMap[it] }
        val playlistsWithItems = playlists.map { pl ->
            val items = playlistItems
                .filter { it.playlistId == pl.id }
                .sortedBy { it.position }
                .mapNotNull { item -> trackMap[item.trackUri]?.let { item to it } }
            PlaylistWithItems(pl, items)
        }
        MusicLibraryUiState(
            hasAudioPermission = meta.hasAudioPermission,
            isScanning = meta.isScanning,
            hasScannedOnce = meta.hasScannedOnce,
            searchQuery = meta.searchQuery,
            sortOrder = meta.sortOrder,
            allTracks = sorted,
            filteredTracks = filtered,
            albums = groupAlbums(tracks),
            artists = groupArtists(tracks),
            folders = groupFolders(tracks),
            favoriteUris = favSet,
            favoriteTracks = favTracks,
            playlists = playlistsWithItems,
            excludedFolders = emptyList(),
            excludedTracks = emptyList(),
            message = meta.message,
        )
    }.combine(repository.excludedFolders) { state, excluded ->
        state.copy(excludedFolders = excluded)
    }.combine(repository.omittedFolderTracks) { state, snaps ->
        state.copy(omittedFolderTracks = snaps.groupBy { it.ownerFolderPath })
    }.combine(repository.allowedTracks) { state, allowed ->
        state.copy(allowedTracks = allowed)
    }.combine(repository.excludedTracks) { state, hiddenTracks ->
        val hasFolderBlocks = state.excludedFolders.isNotEmpty()
        if (hiddenTracks.isEmpty() && !hasFolderBlocks) {
            state.copy(excludedTracks = emptyList())
        } else {
            fun isVisible(t: MusicTrackEntity): Boolean {
                if (hiddenTracks.isNotEmpty() &&
                    MediaStoreScanner.isTrackExcluded(t.contentUri, t.mediaId, t.filePath, hiddenTracks)
                ) return false
                if (hasFolderBlocks &&
                    MediaStoreScanner.isFolderExcluded(t.folderPath, state.excludedFolders) &&
                    !MediaStoreScanner.isTrackAllowed(t.contentUri, t.mediaId, t.filePath, state.allowedTracks)
                ) return false
                return true
            }
            val visibleAll = state.allTracks.filter(::isVisible)
            val visibleFiltered = state.filteredTracks.filter(::isVisible)
            val visibleFavs = state.favoriteTracks.filter(::isVisible)
            val visiblePlaylists = state.playlists.map { pl ->
                pl.copy(items = pl.items.filter { (_, t) -> isVisible(t) })
            }
            state.copy(
                allTracks = visibleAll,
                filteredTracks = visibleFiltered,
                albums = groupAlbums(visibleAll),
                artists = groupArtists(visibleAll),
                folders = groupFolders(visibleAll),
                favoriteTracks = visibleFavs,
                playlists = visiblePlaylists,
                excludedTracks = hiddenTracks,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MusicLibraryUiState(
            hasAudioPermission = MediaStoreScanner.hasAudioPermission(application),
        ),
    )

    init {
        playerController.connect()
        observeEffectsSync()
        observeSleepTimerUi()
        observeRestoreLastPlayback()

        viewModelScope.launch {
            // Wait for real essential local state (preferences + initial Room cache)
            runCatching { preferences.settings.first() }
            runCatching { repository.getExcludedTracksOnce() }
            if (MediaStoreScanner.hasAudioPermission(application)) {
                refreshLibraryInternal(showSuccessMessage = false)
            }
            _isInitialized.value = true
        }
    }

    private fun observeEffectsSync() {
        viewModelScope.launch {
            BalamMediaService.audioSessionIdFlow.collect { sessionId ->
                if (sessionId > 0) {
                    effectsController.attachAudioSession(sessionId)
                }
            }
        }
        viewModelScope.launch {
            playerController.state.collect { ps ->
                effectsController.setPlayingState(ps.isPlaying)
            }
        }
        viewModelScope.launch {
            preferences.settings.collect { s ->
                effectsController.setVisualizerEnabled(s.visualizerEnabled)
                val bands = if (s.eqPreset == EqPreset.CUSTOM) s.eqCustomBandsMb else s.eqPreset.bandLevelsMb
                effectsController.applyEqualizerConfig(s.eqEnabled, bands)
            }
        }
    }

    private fun observeSleepTimerUi() {
        viewModelScope.launch {
            preferences.settings.collect { s ->
                localTimerJob?.cancel()
                val endMs = s.sleepTimerEndEpochMs
                if (endMs <= 0L) {
                    _sleepTimerRemainingMs.value = 0L
                    return@collect
                }
                localTimerJob = viewModelScope.launch {
                    while (true) {
                        val remaining = endMs - System.currentTimeMillis()
                        if (remaining <= 0L) {
                            _sleepTimerRemainingMs.value = 0L
                            if (!BalamMediaService.isRunning()) {
                                preferences.setSleepTimerEnd(0L)
                            }
                            break
                        }
                        _sleepTimerRemainingMs.value = remaining
                        delay(1000L)
                    }
                }
            }
        }
    }

    private fun observeRestoreLastPlayback() {
        viewModelScope.launch {
            combine(
                repository.allTracks,
                repository.excludedTracks,
                preferences.settings,
            ) { tracks, excluded, prefs ->
                Triple(tracks, excluded, prefs)
            }.collect { (tracks, excluded, prefs) ->
                if (didAttemptRestore || tracks.isEmpty()) return@collect
                val visibleTracks = if (excluded.isEmpty()) tracks else tracks.filterNot { t ->
                    MediaStoreScanner.isTrackExcluded(t.contentUri, t.mediaId, t.filePath, excluded)
                }
                if (visibleTracks.isEmpty()) return@collect
                val lastUri = prefs.lastTrackUri ?: return@collect
                didAttemptRestore = true
                val map = visibleTracks.associateBy { it.contentUri }
                val restoredQueue = prefs.lastQueueUris
                    .mapNotNull { map[it] }
                    .ifEmpty { visibleTracks }
                val idx = restoredQueue.indexOfFirst { it.contentUri == lastUri }
                if (idx >= 0) {
                    playerController.restoreLastSession(
                        tracks = restoredQueue,
                        startIndex = idx,
                        positionMs = prefs.lastPositionMs,
                        playlistId = prefs.lastPlaylistId,
                        shuffle = prefs.shuffleEnabled,
                        repeatMode = prefs.repeatMode,
                    )
                }
            }
        }
    }

    fun onAudioPermissionResult(granted: Boolean) {
        _metaState.update { it.copy(hasAudioPermission = granted) }
        if (granted) {
            refreshLibrary(showSuccessMessage = true)
        } else {
            _metaState.update {
                it.copy(message = "Se necesita permiso de audio para detectar tu música local.")
            }
        }
    }

    fun onRecordAudioPermissionResult(granted: Boolean) {
        effectsController.onPermissionChanged()
        viewModelScope.launch {
            if (granted) {
                preferences.setVisualizerEnabled(true)
            } else {
                preferences.setVisualizerEnabled(false)
                _metaState.update {
                    it.copy(message = "El visualizador requiere permiso de audio para analizar la reproducción real.")
                }
            }
        }
    }

    fun refreshLibrary(showSuccessMessage: Boolean = true) {
        viewModelScope.launch {
            refreshLibraryInternal(showSuccessMessage = showSuccessMessage)
        }
    }

    private suspend fun refreshLibraryInternal(showSuccessMessage: Boolean) {
        val ctx = getApplication<Application>()
        val granted = MediaStoreScanner.hasAudioPermission(ctx)
        _metaState.update { it.copy(hasAudioPermission = granted) }
        if (!granted) return

        _metaState.update { it.copy(isScanning = true) }
        val excludedFolders = repository.getExcludedFoldersOnce()
        val excludedTracks = repository.getExcludedTracksOnce()
        val allowedTracks = repository.getAllowedTracksOnce()
        val result = MediaStoreScanner.scanDeviceAudio(
            context = ctx,
            excludedFolders = emptySet(),
            excludedTracks = excludedTracks,
            excludedFolderEntities = excludedFolders,
            allowedTracks = allowedTracks,
        )
        if (result.permissionGranted && result.errorMessage == null) {
            repository.syncScannedTracks(result.tracks)
            AlbumArtLoader.clearCache()
            _metaState.update {
                it.copy(
                    isScanning = false,
                    hasScannedOnce = true,
                    message = if (showSuccessMessage) {
                        "Biblioteca actualizada (${result.tracks.size} canciones)."
                    } else it.message,
                )
            }
        } else {
            _metaState.update {
                it.copy(
                    hasAudioPermission = result.permissionGranted,
                    isScanning = false,
                    hasScannedOnce = true,
                    message = result.errorMessage ?: "No se pudo actualizar la biblioteca.",
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _metaState.update { it.copy(searchQuery = query) }
    }

    fun updateSortOrder(order: MusicSortOrder) {
        _metaState.update { it.copy(sortOrder = order) }
    }

    fun playTracks(
        tracks: List<MusicTrackEntity>,
        startIndex: Int = 0,
        playlistId: Long? = null,
        shuffleOverride: Boolean? = null,
    ) {
        if (tracks.isEmpty()) return
        val shuffle = shuffleOverride ?: settings.value.shuffleEnabled
        if (shuffleOverride != null) {
            viewModelScope.launch { preferences.setShuffleEnabled(shuffleOverride) }
        }
        playerController.playQueue(
            tracks = tracks,
            startIndex = startIndex,
            playlistId = playlistId,
            shuffle = shuffle,
            repeatMode = settings.value.repeatMode,
        )
    }

    fun togglePlayPause() = playerController.togglePlayPause()
    fun playNext() = playerController.playNext()
    fun playPrevious() = playerController.playPrevious()
    fun seekTo(posMs: Long) = playerController.seekTo(posMs)
    fun setVolume(fraction: Float) = playerController.setSystemVolumeFraction(fraction)
    fun refreshVolume() = playerController.refreshVolumeFraction()

    fun toggleShuffle() {
        val next = !playbackState.value.shuffleEnabled
        playerController.setShuffleEnabled(next)
        viewModelScope.launch { preferences.setShuffleEnabled(next) }
    }

    fun cycleRepeatMode() {
        val next = playerController.cycleRepeatMode()
        viewModelScope.launch { preferences.setRepeatMode(next) }
    }

    fun toggleFavorite(track: MusicTrackEntity) {
        val currentlyFav = track.contentUri in libraryState.value.favoriteUris
        viewModelScope.launch {
            repository.toggleFavorite(track.contentUri, currentlyFav)
        }
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.createPlaylist(trimmed)
            _metaState.update { it.copy(message = "Lista «$trimmed» creada.") }
        }
    }

    fun createPlaylistAndAddTrack(name: String, trackUri: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val id = repository.createPlaylist(trimmed)
            repository.addTrackToPlaylist(id, trackUri)
            _metaState.update { it.copy(message = "Lista «$trimmed» creada y canción añadida.") }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, trimmed)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _metaState.update { it.copy(message = "Lista eliminada (los archivos originales se conservan).") }
        }
    }

    fun addTrackToPlaylist(playlistId: Long, trackUri: String) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, trackUri)
            _metaState.update { it.copy(message = "Canción añadida a la lista.") }
        }
    }

    fun removePlaylistItem(playlistId: Long, itemId: Long) {
        viewModelScope.launch {
            repository.removePlaylistItem(playlistId, itemId)
        }
    }

    fun movePlaylistItem(playlistId: Long, itemId: Long, moveUp: Boolean) {
        val pl = libraryState.value.playlists.firstOrNull { it.playlist.id == playlistId } ?: return
        val ids = pl.items.map { it.first.id }.toMutableList()
        val idx = ids.indexOf(itemId)
        if (idx < 0) return
        val target = if (moveUp) idx - 1 else idx + 1
        if (target !in ids.indices) return
        val temp = ids[idx]
        ids[idx] = ids[target]
        ids[target] = temp
        viewModelScope.launch {
            repository.reorderPlaylist(playlistId, ids)
        }
    }

    fun computeFolderOmitStats(folderPath: String, folderName: String? = null): FolderOmitStats {
        val tracks = libraryState.value.allTracks
        val direct = tracks.count { MediaStoreScanner.isTrackInFolder(it.folderPath, folderPath, includeSubfolders = false) }
        val withSubs = tracks.count { MediaStoreScanner.isTrackInFolder(it.folderPath, folderPath, includeSubfolders = true) }
        val resolvedName = folderName?.takeIf { it.isNotBlank() }
            ?: folderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Carpeta" }
        return FolderOmitStats(
            folderPath = folderPath,
            folderName = resolvedName,
            directCount = direct,
            subfolderCount = (withSubs - direct).coerceAtLeast(0),
            totalWithSubfolders = withSubs,
        )
    }

    fun excludeFolder(
        folderPath: String,
        folderName: String? = null,
        includeSubfolders: Boolean = false,
    ) {
        viewModelScope.launch {
            val resolvedName = folderName?.takeIf { it.isNotBlank() }
                ?: folderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Carpeta" }
            val removedUris = repository.excludeFolder(folderPath, resolvedName, includeSubfolders)
            if (removedUris.isNotEmpty()) {
                playerController.removeTracksFromQueue(removedUris)
            }
            val msg = if (includeSubfolders) {
                "Carpeta «$resolvedName» y sus subcarpetas omitidas del reproductor."
            } else {
                "Carpeta «$resolvedName» omitida del reproductor."
            }
            _metaState.update { it.copy(message = msg) }
        }
    }

    fun restoreFolder(folderPath: String) {
        viewModelScope.launch {
            repository.restoreFolder(folderPath)
            refreshLibraryInternal(showSuccessMessage = false)
            _metaState.update { it.copy(message = "Carpeta restaurada a la biblioteca.") }
        }
    }

    fun restoreSingleTrackFromFolder(contentUri: String) {
        viewModelScope.launch {
            repository.restoreSingleTrackFromOmittedFolder(contentUri)
            refreshLibraryInternal(showSuccessMessage = false)
            _metaState.update { it.copy(message = "Canción restaurada sin restaurar toda la carpeta.") }
        }
    }

    fun hideTrackFromPlayer(track: MusicTrackEntity) {
        viewModelScope.launch {
            repository.excludeTrack(track)
            playerController.removeTrackFromQueue(track.contentUri)
            _metaState.update {
                it.copy(message = "Canción omitida del reproductor (el archivo original sigue en tu teléfono).")
            }
        }
    }

    fun restoreHiddenTracks(contentUris: List<String>) {
        if (contentUris.isEmpty()) return
        viewModelScope.launch {
            repository.restoreTracks(contentUris)
            refreshLibraryInternal(showSuccessMessage = false)
            _metaState.update {
                val count = contentUris.size
                it.copy(
                    message = if (count == 1) "Canción restaurada a la biblioteca."
                    else "$count canciones restauradas a la biblioteca.",
                )
            }
        }
    }

    fun restoreSelectedOmitted(folderPaths: List<String>, trackUris: List<String>) {
        if (folderPaths.isEmpty() && trackUris.isEmpty()) return
        viewModelScope.launch {
            folderPaths.forEach { repository.restoreFolder(it) }
            if (trackUris.isNotEmpty()) repository.restoreTracks(trackUris)
            refreshLibraryInternal(showSuccessMessage = false)
            val total = folderPaths.size + trackUris.size
            _metaState.update {
                it.copy(message = if (total == 1) "Elemento restaurado a la biblioteca." else "$total elementos restaurados.")
            }
        }
    }

    fun restoreAllOmitted() {
        viewModelScope.launch {
            repository.restoreAllOmitted()
            refreshLibraryInternal(showSuccessMessage = false)
            _metaState.update { it.copy(message = "Todos los elementos omitidos fueron restaurados.") }
        }
    }

    fun setThemePreset(preset: PlayerThemePreset) {
        viewModelScope.launch { preferences.setThemePreset(preset) }
    }

    fun setCustomAccentArgb(argb: Int?) {
        viewModelScope.launch { preferences.setCustomAccent(argb) }
    }

    fun setVisualizerEnabled(enabled: Boolean) {
        if (enabled && !effectsController.hasRecordAudioPermission()) {
            _metaState.update {
                it.copy(message = "Concede el permiso de audio para activar el visualizador real.")
            }
            return
        }
        viewModelScope.launch { preferences.setVisualizerEnabled(enabled) }
    }

    fun hasRecordAudioPermission(): Boolean = effectsController.hasRecordAudioPermission()

    fun setVisualizerStyle(style: VisualizerStyle) {
        viewModelScope.launch { preferences.setVisualizerStyle(style) }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val s = preferences.settings.first()
            preferences.setEqualizerState(enabled, s.eqPreset, s.eqCustomBandsMb)
        }
    }

    fun selectEqPreset(preset: EqPreset) {
        viewModelScope.launch {
            val s = preferences.settings.first()
            val bands = if (preset == EqPreset.CUSTOM) s.eqCustomBandsMb else preset.bandLevelsMb
            preferences.setEqualizerState(s.eqEnabled, preset, bands)
        }
    }

    fun updateEqBand(bandIndex: Int, levelMb: Int) {
        if (bandIndex !in 0..4) return
        viewModelScope.launch {
            val s = preferences.settings.first()
            val current = if (s.eqPreset == EqPreset.CUSTOM) {
                s.eqCustomBandsMb.toMutableList()
            } else {
                s.eqPreset.bandLevelsMb.toMutableList()
            }
            while (current.size < 5) current.add(0)
            current[bandIndex] = levelMb
            preferences.setEqualizerState(s.eqEnabled, EqPreset.CUSTOM, current)
        }
    }

    fun startSleepTimer(minutes: Int) {
        val safeMin = minutes.coerceIn(1, 720)
        val endMs = System.currentTimeMillis() + safeMin * 60_000L
        viewModelScope.launch {
            preferences.setSleepTimerEnd(endMs)
            _metaState.update { it.copy(message = "Temporizador configurado: $safeMin min.") }
        }
    }

    fun cancelSleepTimer() {
        viewModelScope.launch {
            preferences.setSleepTimerEnd(0L)
            _sleepTimerRemainingMs.value = 0L
            _metaState.update { it.copy(message = "Temporizador cancelado.") }
        }
    }

    fun clearMessage() {
        _metaState.update { it.copy(message = null) }
        playerController.clearError()
    }

    override fun onCleared() {
        effectsController.release()
        playerController.release()
        super.onCleared()
    }

    companion object {
        fun filterTracks(tracks: List<MusicTrackEntity>, query: String): List<MusicTrackEntity> {
            val q = query.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) return tracks
            return tracks.filter { t ->
                t.title.lowercase(Locale.ROOT).contains(q) ||
                    t.artist.lowercase(Locale.ROOT).contains(q) ||
                    t.album.lowercase(Locale.ROOT).contains(q) ||
                    t.fileName.lowercase(Locale.ROOT).contains(q)
            }
        }

        fun sortTracks(tracks: List<MusicTrackEntity>, order: MusicSortOrder): List<MusicTrackEntity> {
            return when (order) {
                MusicSortOrder.TITLE -> tracks.sortedBy { it.title.lowercase(Locale.ROOT) }
                MusicSortOrder.ARTIST -> tracks.sortedWith(
                    compareBy({ it.artist.lowercase(Locale.ROOT) }, { it.title.lowercase(Locale.ROOT) }),
                )
                MusicSortOrder.ALBUM -> tracks.sortedWith(
                    compareBy({ it.album.lowercase(Locale.ROOT) }, { it.title.lowercase(Locale.ROOT) }),
                )
                MusicSortOrder.DATE_ADDED -> tracks.sortedByDescending { it.dateAddedSec }
                MusicSortOrder.DURATION -> tracks.sortedByDescending { it.durationMs }
            }
        }

        fun groupAlbums(tracks: List<MusicTrackEntity>): List<AlbumSummary> {
            return tracks.groupBy { it.album }
                .map { (album, list) ->
                    val first = list.first()
                    AlbumSummary(
                        album = album,
                        artist = first.artist,
                        albumId = first.albumId,
                        sampleTrackUri = first.contentUri,
                        trackCount = list.size,
                    )
                }
                .sortedBy { it.album.lowercase(Locale.ROOT) }
        }

        fun groupArtists(tracks: List<MusicTrackEntity>): List<ArtistSummary> {
            return tracks.groupBy { it.artist }
                .map { (artist, list) ->
                    ArtistSummary(
                        artist = artist,
                        albumCount = list.map { it.album }.distinct().size,
                        trackCount = list.size,
                    )
                }
                .sortedBy { it.artist.lowercase(Locale.ROOT) }
        }

        fun groupFolders(tracks: List<MusicTrackEntity>): List<FolderSummary> {
            return tracks.groupBy { it.folderPath }
                .map { (path, list) ->
                    FolderSummary(
                        folderPath = path,
                        folderName = list.first().folderName,
                        trackCount = list.size,
                    )
                }
                .sortedBy { it.folderName.lowercase(Locale.ROOT) }
        }
    }
}
