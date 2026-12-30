package com.example.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.music.data.MusicTrackEntity
import com.example.music.service.MusicPlaybackState
import com.example.music.viewmodel.PlaylistWithItems

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistWithItems>,
    allTracks: List<MusicTrackEntity>,
    favoriteUris: Set<String>,
    playbackState: MusicPlaybackState,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTrackToPlaylist: (Long, String) -> Unit,
    onRemovePlaylistItem: (Long, Long) -> Unit,
    onMovePlaylistItem: (Long, Long, Boolean) -> Unit,
    onPlayTracks: (List<MusicTrackEntity>, Int, Long?) -> Unit,
    onToggleFavorite: (MusicTrackEntity) -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var activePlaylistId by remember { mutableStateOf<Long?>(null) }
    val activePlaylist = playlists.firstOrNull { it.playlist.id == activePlaylistId }

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlaylistWithItems?>(null) }
    var deleteTarget by remember { mutableStateOf<PlaylistWithItems?>(null) }
    var showAddSongsDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = activePlaylist != null) {
        activePlaylistId = null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("playlists_screen"),
    ) {
        if (activePlaylist == null) {
            Column(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = "Listas de reproducción",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "${playlists.size} listas guardadas",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (playlists.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp),
                            )
                            Text(
                                text = "Crea tu primera lista",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Organiza tus canciones sin mover ni duplicar los archivos originales.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = { showCreateDialog = true },
                                modifier = Modifier.testTag("create_first_playlist_button"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Nueva lista")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(playlists, key = { it.playlist.id }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                    .clickable { activePlaylistId = pl.playlist.id }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.playlist.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${pl.trackCount} canciones",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { renameTarget = pl }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Renombrar lista")
                                }
                                IconButton(onClick = { deleteTarget = pl }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Eliminar lista",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = bottomPadding.calculateBottomPadding() + 20.dp)
                    .testTag("create_playlist_fab"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Crear lista")
            }
        } else {
            val playlistTracks = activePlaylist.items.map { it.second }
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { activePlaylistId = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activePlaylist.playlist.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${activePlaylist.trackCount} canciones",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { renameTarget = activePlaylist }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Renombrar")
                    }
                    IconButton(onClick = { showAddSongsDialog = true }) {
                        Icon(Icons.Rounded.LibraryAdd, contentDescription = "Añadir canciones")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            if (playlistTracks.isNotEmpty()) {
                                onPlayTracks(playlistTracks, 0, activePlaylist.playlist.id)
                            }
                        },
                        enabled = playlistTracks.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Reproducir lista")
                    }
                    OutlinedButton(
                        onClick = { showAddSongsDialog = true },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Añadir")
                    }
                }

                if (activePlaylist.items.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Esta lista está vacía. Pulsa «Añadir» para seleccionar canciones de tu biblioteca.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 8.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(activePlaylist.items, key = { _, pair -> pair.first.id }) { idx, (item, track) ->
                            MusicTrackRow(
                                track = track,
                                isCurrent = playbackState.currentTrack?.contentUri == track.contentUri,
                                isPlaying = playbackState.isPlaying,
                                isFavorite = track.contentUri in favoriteUris,
                                onClick = { onPlayTracks(playlistTracks, idx, activePlaylist.playlist.id) },
                                onToggleFavorite = { onToggleFavorite(track) },
                                trailingContent = {
                                    Row {
                                        IconButton(
                                            onClick = { onMovePlaylistItem(activePlaylist.playlist.id, item.id, true) },
                                            enabled = idx > 0,
                                        ) {
                                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir canción")
                                        }
                                        IconButton(
                                            onClick = { onMovePlaylistItem(activePlaylist.playlist.id, item.id, false) },
                                            enabled = idx < activePlaylist.items.lastIndex,
                                        ) {
                                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Bajar canción")
                                        }
                                        IconButton(
                                            onClick = { onRemovePlaylistItem(activePlaylist.playlist.id, item.id) },
                                        ) {
                                            Icon(
                                                Icons.Rounded.RemoveCircleOutline,
                                                contentDescription = "Quitar de la lista",
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Nueva lista de reproducción") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreatePlaylist(name)
                        showCreateDialog = false
                    },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.testTag("playlist_confirm_create_button"),
                ) {
                    Text("Crear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancelar") }
            },
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.playlist.id) { mutableStateOf(target.playlist.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Renombrar lista") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Nuevo nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenamePlaylist(target.playlist.id, newName)
                        renameTarget = null
                    },
                    enabled = newName.isNotBlank(),
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancelar") }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Eliminar lista") },
            text = {
                Text("¿Eliminar «${target.playlist.name}»? Tus archivos de música originales no se borrarán.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (activePlaylistId == target.playlist.id) activePlaylistId = null
                        onDeletePlaylist(target.playlist.id)
                        deleteTarget = null
                    },
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancelar") }
            },
        )
    }

    if (showAddSongsDialog && activePlaylist != null) {
        val existingUris = activePlaylist.items.map { it.second.contentUri }.toSet()
        val available = allTracks.filter { it.contentUri !in existingUris }
        AlertDialog(
            onDismissRequest = { showAddSongsDialog = false },
            title = { Text("Añadir canciones") },
            text = {
                if (available.isEmpty()) {
                    Text("Todas las canciones detectadas ya están en esta lista.")
                } else {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(available, key = { it.contentUri }) { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAddTrackToPlaylist(activePlaylist.playlist.id, track.contentUri) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${track.artist} · ${track.format}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.Rounded.Add, contentDescription = "Añadir", tint = MaterialTheme.colorScheme.primary)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddSongsDialog = false }) { Text("Listo") }
            },
        )
    }
}
