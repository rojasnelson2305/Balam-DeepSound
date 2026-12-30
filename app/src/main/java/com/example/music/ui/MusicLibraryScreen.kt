package com.example.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.music.data.MusicSortOrder
import com.example.music.data.MusicTrackEntity
import com.example.music.service.MusicPlaybackState
import com.example.music.viewmodel.LibraryCategoryTab
import com.example.music.viewmodel.MusicLibraryUiState

private sealed class LibraryDrillDown {
    data class Album(val name: String) : LibraryDrillDown()
    data class Artist(val name: String) : LibraryDrillDown()
    data class Folder(val path: String, val name: String) : LibraryDrillDown()
}

@Composable
fun MusicLibraryScreen(
    libraryState: MusicLibraryUiState,
    playbackState: MusicPlaybackState,
    onSearchChange: (String) -> Unit,
    onSortOrderChange: (MusicSortOrder) -> Unit,
    onRefreshLibrary: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onPlayTracks: (List<MusicTrackEntity>, Int, Long?) -> Unit,
    onToggleFavorite: (MusicTrackEntity) -> Unit,
    onAddToPlaylistRequest: (MusicTrackEntity) -> Unit,
    onHideTrack: (MusicTrackEntity) -> Unit,
    onOpenSourceFolder: (String, String) -> Unit,
    onRequestOmitFolder: (String, String) -> Unit,
    initialFolderTarget: Pair<String, String>? = null,
    onConsumeInitialFolder: () -> Unit = {},
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableStateOf(LibraryCategoryTab.SONGS) }
    var drillDown by remember { mutableStateOf<LibraryDrillDown?>(null) }

    LaunchedEffect(initialFolderTarget) {
        if (initialFolderTarget != null) {
            selectedTab = LibraryCategoryTab.FOLDERS
            drillDown = LibraryDrillDown.Folder(initialFolderTarget.first, initialFolderTarget.second)
            onConsumeInitialFolder()
        }
    }

    BackHandler(enabled = drillDown != null) {
        drillDown = null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("music_library_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (drillDown != null) {
                    IconButton(onClick = { drillDown = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                }
                val title = when (val d = drillDown) {
                    is LibraryDrillDown.Album -> d.name
                    is LibraryDrillDown.Artist -> d.name
                    is LibraryDrillDown.Folder -> d.name
                    null -> "Biblioteca"
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (libraryState.isScanning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                IconButton(
                    onClick = onRefreshLibrary,
                    modifier = Modifier.testTag("library_refresh_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar biblioteca")
                }
            }
        }

        // Permission Gate
        if (!libraryState.hasAudioPermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text = "Acceso a música local",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Concede el permiso de almacenamiento de audio para escanear tus archivos MP3, WAV, FLAC, M4A, AAC, OGG, OPUS y WMA.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onRequestAudioPermission,
                            modifier = Modifier.testTag("library_grant_permission_button"),
                        ) {
                            Text("Conceder permiso")
                        }
                    }
                }
            }
            return@Column
        }

        // Live instant search bar
        OutlinedTextField(
            value = libraryState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Buscar canción, artista, álbum o archivo") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Buscar") },
            trailingIcon = {
                if (libraryState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("library_search_input"),
        )

        Spacer(Modifier.height(8.dp))

        if (drillDown == null) {
            // 4 category tabs
            ScrollableTabRow(
                selectedTabIndex = selectedTab.ordinal,
                edgePadding = 16.dp,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                LibraryCategoryTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = { Text(tab.displayName) },
                        modifier = Modifier.testTag("library_tab_${tab.name.lowercase()}"),
                    )
                }
            }

            when (selectedTab) {
                LibraryCategoryTab.SONGS -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MusicSortOrder.entries.forEach { order ->
                            FilterChip(
                                selected = libraryState.sortOrder == order,
                                onClick = { onSortOrderChange(order) },
                                label = { Text(order.displayName) },
                            )
                        }
                    }

                    TrackListBody(
                        tracks = libraryState.filteredTracks,
                        playbackState = playbackState,
                        favoriteUris = libraryState.favoriteUris,
                        emptyText = if (libraryState.searchQuery.isNotBlank()) {
                            "No se encontraron canciones para «${libraryState.searchQuery}»."
                        } else {
                            "No se encontraron archivos de audio compatibles en el dispositivo."
                        },
                        onPlayTracks = onPlayTracks,
                        onToggleFavorite = onToggleFavorite,
                        onAddToPlaylistRequest = onAddToPlaylistRequest,
                        onOpenSourceFolder = onOpenSourceFolder,
                        onHideTrack = onHideTrack,
                        onRequestOmitFolder = onRequestOmitFolder,
                        bottomPadding = bottomPadding,
                    )
                }

                LibraryCategoryTab.ALBUMS -> {
                    val q = libraryState.searchQuery.trim().lowercase()
                    val filteredAlbums = remember(libraryState.albums, q) {
                        if (q.isEmpty()) libraryState.albums
                        else libraryState.albums.filter {
                            it.album.lowercase().contains(q) || it.artist.lowercase().contains(q)
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filteredAlbums, key = { it.album }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                    .clickable { drillDown = LibraryDrillDown.Album(album.album) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AlbumArtView(
                                    trackUri = album.sampleTrackUri,
                                    albumId = album.albumId,
                                    contentDescription = album.album,
                                    modifier = Modifier.size(52.dp),
                                    cornerRadius = 10.dp,
                                    iconSize = 24.dp,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = album.album,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${album.artist} · ${album.trackCount} canciones",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.Rounded.Album, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                LibraryCategoryTab.ARTISTS -> {
                    val q = libraryState.searchQuery.trim().lowercase()
                    val filteredArtists = remember(libraryState.artists, q) {
                        if (q.isEmpty()) libraryState.artists
                        else libraryState.artists.filter { it.artist.lowercase().contains(q) }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filteredArtists, key = { it.artist }) { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                    .clickable { drillDown = LibraryDrillDown.Artist(artist.artist) }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.artist,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${artist.albumCount} álbumes · ${artist.trackCount} canciones",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                LibraryCategoryTab.FOLDERS -> {
                    val q = libraryState.searchQuery.trim().lowercase()
                    val filteredFolders = remember(libraryState.folders, q) {
                        if (q.isEmpty()) libraryState.folders
                        else libraryState.folders.filter {
                            it.folderName.lowercase().contains(q) || it.folderPath.lowercase().contains(q)
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filteredFolders, key = { it.folderPath }) { folder ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                    .clickable {
                                        drillDown = LibraryDrillDown.Folder(folder.folderPath, folder.folderName)
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.folderName,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${folder.trackCount} canciones · ${folder.folderPath}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = { onRequestOmitFolder(folder.folderPath, folder.folderName) },
                                    modifier = Modifier.testTag("library_omit_folder_${folder.folderName}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOff,
                                        contentDescription = "Omitir carpeta ${folder.folderName}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val detailTracks = remember(libraryState.filteredTracks, drillDown) {
                when (val d = drillDown) {
                    is LibraryDrillDown.Album -> libraryState.filteredTracks.filter { it.album == d.name }
                    is LibraryDrillDown.Artist -> libraryState.filteredTracks.filter { it.artist == d.name }
                    is LibraryDrillDown.Folder -> libraryState.filteredTracks.filter { it.folderPath == d.path }
                    null -> emptyList()
                }
            }
            TrackListBody(
                tracks = detailTracks,
                playbackState = playbackState,
                favoriteUris = libraryState.favoriteUris,
                emptyText = "No hay canciones que coincidan en esta sección.",
                onPlayTracks = onPlayTracks,
                onToggleFavorite = onToggleFavorite,
                onAddToPlaylistRequest = onAddToPlaylistRequest,
                onOpenSourceFolder = onOpenSourceFolder,
                onHideTrack = onHideTrack,
                onRequestOmitFolder = onRequestOmitFolder,
                bottomPadding = bottomPadding,
            )
        }
    }
}

@Composable
private fun TrackListBody(
    tracks: List<MusicTrackEntity>,
    playbackState: MusicPlaybackState,
    favoriteUris: Set<String>,
    emptyText: String,
    onPlayTracks: (List<MusicTrackEntity>, Int, Long?) -> Unit,
    onToggleFavorite: (MusicTrackEntity) -> Unit,
    onAddToPlaylistRequest: (MusicTrackEntity) -> Unit,
    onOpenSourceFolder: (String, String) -> Unit,
    onHideTrack: (MusicTrackEntity) -> Unit,
    onRequestOmitFolder: (String, String) -> Unit,
    bottomPadding: PaddingValues,
) {
    if (tracks.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 4.dp,
                bottom = bottomPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(tracks, key = { _, t -> t.contentUri }) { idx, track ->
                MusicTrackRow(
                    track = track,
                    isCurrent = playbackState.currentTrack?.contentUri == track.contentUri,
                    isPlaying = playbackState.isPlaying,
                    isFavorite = track.contentUri in favoriteUris,
                    onClick = { onPlayTracks(tracks, idx, null) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onAddToPlaylist = { onAddToPlaylistRequest(track) },
                    onOpenSourceFolder = { onOpenSourceFolder(track.folderPath, track.folderName) },
                    onHideFromPlayer = { onHideTrack(track) },
                    onOmitFolder = { onRequestOmitFolder(track.folderPath, track.folderName) },
                )
            }
        }
    }
}
