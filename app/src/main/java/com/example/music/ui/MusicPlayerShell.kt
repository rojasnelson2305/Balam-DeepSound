package com.example.music.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.music.data.MediaStoreScanner
import com.example.music.data.MusicTrackEntity
import com.example.music.viewmodel.FolderOmitStats
import com.example.music.viewmodel.MusicPlayerViewModel

enum class MusicTab(
    val route: String,
    val label: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
) {
    HOME("home", "Inicio", Icons.Rounded.Home, Icons.Outlined.Home),
    LIBRARY("library", "Biblioteca", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    FAVORITES("favorites", "Favoritos", Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder),
    PLAYLISTS("playlists", "Listas", Icons.AutoMirrored.Rounded.QueueMusic, Icons.AutoMirrored.Outlined.QueueMusic),
    SETTINGS("settings", "Ajustes", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

@Composable
fun MusicPlayerShell(
    viewModel: MusicPlayerViewModel,
    onUnlockPrivateMode: () -> Unit,
) {
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val effectsState by viewModel.effectsState.collectAsStateWithLifecycle()
    val sleepTimerRemainingMs by viewModel.sleepTimerRemainingMs.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MusicTab.HOME) }
    var showNowPlayingSheet by remember { mutableStateOf(false) }
    var showOmittedScreen by remember { mutableStateOf(false) }
    var omitFolderTarget by remember { mutableStateOf<FolderOmitStats?>(null) }
    var pendingOpenFolder by remember { mutableStateOf<Pair<String, String>?>(null) }
    var playlistPickerTrack by remember { mutableStateOf<MusicTrackEntity?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val openSourceFolder: (String, String) -> Unit = { path, name ->
        showOmittedScreen = false
        pendingOpenFolder = path to name
        currentTab = MusicTab.LIBRARY
    }
    val requestOmitFolder: (String, String) -> Unit = { path, name ->
        omitFolderTarget = viewModel.computeFolderOmitStats(path, name)
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val audioPerm = MediaStoreScanner.requiredAudioPermission()
        viewModel.onAudioPermissionResult(result[audioPerm] == true)
    }

    fun requestPermissions() {
        val perms = buildList {
            add(MediaStoreScanner.requiredAudioPermission())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionsLauncher.launch(perms.toTypedArray())
    }

    LaunchedEffect(libraryState.message, playbackState.errorMessage) {
        val msg = libraryState.message ?: playbackState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    BackHandler(enabled = currentTab != MusicTab.HOME && !(currentTab == MusicTab.SETTINGS && showOmittedScreen)) {
        currentTab = MusicTab.HOME
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    Spacer(Modifier.weight(1f))
                    MusicTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                if (tab != MusicTab.SETTINGS) showOmittedScreen = false
                                currentTab = tab
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.activeIcon else tab.inactiveIcon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.testTag("music_nav_${tab.route}"),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (useRail) Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                                else Modifier,
                            ),
                    ) {
                        AnimatedVisibility(
                            visible = currentTab != MusicTab.HOME && playbackState.hasTrack,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            val track = playbackState.currentTrack
                            if (track != null) {
                                val progress = if (playbackState.durationMs > 0L) {
                                    (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                        .clickable { showNowPlayingSheet = true }
                                        .testTag("mini_music_player_bar"),
                                ) {
                                    Column {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            AlbumArtView(
                                                trackUri = track.contentUri,
                                                albumId = track.albumId,
                                                contentDescription = track.title,
                                                isPlaying = playbackState.isPlaying,
                                                cornerRadius = 10.dp,
                                                iconSize = 20.dp,
                                                modifier = Modifier.size(44.dp),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = track.title,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = track.artist,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButton(onClick = viewModel::togglePlayPause) {
                                                Icon(
                                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = if (playbackState.isPlaying) "Pausar" else "Reproducir",
                                                )
                                            }
                                            IconButton(onClick = viewModel::playNext) {
                                                Icon(
                                                    imageVector = Icons.Rounded.SkipNext,
                                                    contentDescription = "Siguiente canción",
                                                )
                                            }
                                        }
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.outlineVariant,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(2.dp)
                                                .clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)),
                                        )
                                    }
                                }
                            }
                        }

                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                MusicTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            if (tab != MusicTab.SETTINGS) showOmittedScreen = false
                                            currentTab = tab
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.activeIcon else tab.inactiveIcon,
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                        modifier = Modifier.testTag("music_nav_${tab.route}"),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding()),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val bottomPad = PaddingValues(bottom = innerPadding.calculateBottomPadding())
                    val contentModifier = Modifier.widthIn(max = 760.dp)

                    when (currentTab) {
                        MusicTab.HOME -> MusicHomeScreen(
                            playbackState = playbackState,
                            libraryState = libraryState,
                            settings = settings,
                            effectsState = effectsState,
                            sleepTimerRemainingMs = sleepTimerRemainingMs,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onPlayNext = viewModel::playNext,
                            onPlayPrevious = viewModel::playPrevious,
                            onSeekTo = viewModel::seekTo,
                            onToggleShuffle = viewModel::toggleShuffle,
                            onCycleRepeat = viewModel::cycleRepeatMode,
                            onVolumeChange = viewModel::setVolume,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayTracks = { list, idx, plId -> viewModel.playTracks(list, idx, plId) },
                            onHideTrack = viewModel::hideTrackFromPlayer,
                            onOpenSourceFolder = openSourceFolder,
                            onRequestOmitFolder = requestOmitFolder,
                            onRequestAudioPermission = ::requestPermissions,
                            onOpenLibrary = { currentTab = MusicTab.LIBRARY },
                            onOpenPlaylists = { currentTab = MusicTab.PLAYLISTS },
                            onOpenNowPlaying = { showNowPlayingSheet = true },
                            onUnlockPrivateMode = onUnlockPrivateMode,
                            bottomPadding = bottomPad,
                            modifier = contentModifier,
                        )

                        MusicTab.LIBRARY -> MusicLibraryScreen(
                            libraryState = libraryState,
                            playbackState = playbackState,
                            onSearchChange = viewModel::updateSearchQuery,
                            onSortOrderChange = viewModel::updateSortOrder,
                            onRefreshLibrary = { viewModel.refreshLibrary(showSuccessMessage = true) },
                            onRequestAudioPermission = ::requestPermissions,
                            onPlayTracks = { list, idx, plId -> viewModel.playTracks(list, idx, plId) },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onAddToPlaylistRequest = { playlistPickerTrack = it },
                            onHideTrack = viewModel::hideTrackFromPlayer,
                            onOpenSourceFolder = openSourceFolder,
                            onRequestOmitFolder = requestOmitFolder,
                            initialFolderTarget = pendingOpenFolder,
                            onConsumeInitialFolder = { pendingOpenFolder = null },
                            bottomPadding = bottomPad,
                            modifier = contentModifier,
                        )

                        MusicTab.FAVORITES -> FavoritesScreen(
                            favoriteTracks = libraryState.favoriteTracks,
                            playbackState = playbackState,
                            onPlayTracks = { list, idx, shuffle ->
                                viewModel.playTracks(list, idx, null, shuffleOverride = shuffle)
                            },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onAddToPlaylistRequest = { playlistPickerTrack = it },
                            onHideTrack = viewModel::hideTrackFromPlayer,
                            onOpenSourceFolder = openSourceFolder,
                            onRequestOmitFolder = requestOmitFolder,
                            bottomPadding = bottomPad,
                            modifier = contentModifier,
                        )

                        MusicTab.PLAYLISTS -> PlaylistsScreen(
                            playlists = libraryState.playlists,
                            allTracks = libraryState.allTracks,
                            favoriteUris = libraryState.favoriteUris,
                            playbackState = playbackState,
                            onCreatePlaylist = viewModel::createPlaylist,
                            onRenamePlaylist = viewModel::renamePlaylist,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                            onRemovePlaylistItem = viewModel::removePlaylistItem,
                            onMovePlaylistItem = viewModel::movePlaylistItem,
                            onPlayTracks = { list, idx, plId -> viewModel.playTracks(list, idx, plId) },
                            onToggleFavorite = viewModel::toggleFavorite,
                            bottomPadding = bottomPad,
                            modifier = contentModifier,
                        )

                        MusicTab.SETTINGS -> if (showOmittedScreen) {
                            OmittedScreen(
                                omittedFolders = libraryState.excludedFolders,
                                omittedFolderTracks = libraryState.omittedFolderTracks,
                                omittedTracks = libraryState.excludedTracks,
                                onRestoreFolder = viewModel::restoreFolder,
                                onRestoreSingleTrackFromFolder = viewModel::restoreSingleTrackFromFolder,
                                onRestoreIndividualTrack = { uri -> viewModel.restoreHiddenTracks(listOf(uri)) },
                                onRestoreSelected = viewModel::restoreSelectedOmitted,
                                onRestoreAll = viewModel::restoreAllOmitted,
                                onBack = { showOmittedScreen = false },
                                bottomPadding = bottomPad,
                                modifier = contentModifier,
                            )
                        } else {
                            MusicSettingsScreen(
                                settings = settings,
                                effectsState = effectsState,
                                sleepTimerRemainingMs = sleepTimerRemainingMs,
                                omittedCount = libraryState.totalOmittedCount,
                                isPlaying = playbackState.isPlaying,
                                hasRecordAudioPermission = viewModel.hasRecordAudioPermission(),
                                onSelectThemePreset = viewModel::setThemePreset,
                                onSetCustomAccent = viewModel::setCustomAccentArgb,
                                onToggleVisualizer = viewModel::setVisualizerEnabled,
                                onRecordAudioPermissionResult = viewModel::onRecordAudioPermissionResult,
                                onSelectVisualizerStyle = viewModel::setVisualizerStyle,
                                onToggleEqualizer = viewModel::setEqualizerEnabled,
                                onSelectEqPreset = viewModel::selectEqPreset,
                                onUpdateEqBand = viewModel::updateEqBand,
                                onStartSleepTimer = viewModel::startSleepTimer,
                                onCancelSleepTimer = viewModel::cancelSleepTimer,
                                onOpenOmitted = { showOmittedScreen = true },
                                onRefreshLibrary = { viewModel.refreshLibrary(showSuccessMessage = true) },
                                bottomPadding = bottomPad,
                                modifier = contentModifier,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNowPlayingSheet && playbackState.hasTrack) {
        val currentTrack = playbackState.currentTrack
        NowPlayingSheet(
            playbackState = playbackState,
            settings = settings,
            effectsState = effectsState,
            isFavorite = currentTrack?.contentUri in libraryState.favoriteUris,
            onTogglePlayPause = viewModel::togglePlayPause,
            onPlayNext = viewModel::playNext,
            onPlayPrevious = viewModel::playPrevious,
            onSeekTo = viewModel::seekTo,
            onToggleShuffle = viewModel::toggleShuffle,
            onCycleRepeat = viewModel::cycleRepeatMode,
            onVolumeChange = viewModel::setVolume,
            onToggleFavorite = viewModel::toggleFavorite,
            onAddToPlaylistRequest = {
                showNowPlayingSheet = false
                playlistPickerTrack = it
            },
            onDismiss = { showNowPlayingSheet = false },
        )
    }

    playlistPickerTrack?.let { track ->
        AddToPlaylistDialog(
            playlists = libraryState.playlists,
            trackTitle = track.title,
            onSelectPlaylist = { plId -> viewModel.addTrackToPlaylist(plId, track.contentUri) },
            onCreateAndAdd = { newName ->
                viewModel.createPlaylistAndAddTrack(newName, track.contentUri)
            },
            onDismiss = { playlistPickerTrack = null },
        )
    }

    omitFolderTarget?.let { stats ->
        OmitFolderConfirmDialog(
            stats = stats,
            onConfirm = { includeSubfolders ->
                viewModel.excludeFolder(stats.folderPath, stats.folderName, includeSubfolders)
                omitFolderTarget = null
            },
            onDismiss = { omitFolderTarget = null },
        )
    }
}
