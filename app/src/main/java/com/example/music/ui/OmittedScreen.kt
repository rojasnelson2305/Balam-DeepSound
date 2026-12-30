package com.example.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.music.data.ExcludedFolderEntity
import com.example.music.data.ExcludedTrackEntity
import com.example.music.data.OmittedFolderTrackEntity

@Composable
fun OmittedScreen(
    omittedFolders: List<ExcludedFolderEntity>,
    omittedFolderTracks: Map<String, List<OmittedFolderTrackEntity>>,
    omittedTracks: List<ExcludedTrackEntity>,
    onRestoreFolder: (String) -> Unit,
    onRestoreSingleTrackFromFolder: (String) -> Unit,
    onRestoreIndividualTrack: (String) -> Unit,
    onRestoreSelected: (folderPaths: List<String>, trackUris: List<String>) -> Unit,
    onRestoreAll: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    var expandedFolders by remember { mutableStateOf(emptySet<String>()) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedFolderPaths by remember(omittedFolders) { mutableStateOf(emptySet<String>()) }
    var selectedTrackUris by remember(omittedTracks) { mutableStateOf(emptySet<String>()) }
    var confirmRestoreAll by remember { mutableStateOf(false) }

    val totalCount = omittedFolders.size + omittedTracks.size
    val selectedCount = selectedFolderPaths.size + selectedTrackUris.size

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("omitted_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("omitted_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver a Ajustes")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Omitidos",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = "$totalCount elementos excluidos del reproductor",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (totalCount > 0) {
                IconButton(
                    onClick = {
                        selectionMode = !selectionMode
                        if (!selectionMode) {
                            selectedFolderPaths = emptySet()
                            selectedTrackUris = emptySet()
                        }
                    },
                    modifier = Modifier.testTag("omitted_toggle_select_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SelectAll,
                        contentDescription = if (selectionMode) "Cancelar selección" else "Seleccionar varios",
                        tint = if (selectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // General Actions Bar
        if (totalCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (selectionMode) {
                    val allSelected = selectedCount == totalCount
                    OutlinedButton(
                        onClick = {
                            if (allSelected) {
                                selectedFolderPaths = emptySet()
                                selectedTrackUris = emptySet()
                            } else {
                                selectedFolderPaths = omittedFolders.map { it.folderPath }.toSet()
                                selectedTrackUris = omittedTracks.map { it.contentUri }.toSet()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (allSelected) "Ninguno" else "Todos")
                    }
                    Button(
                        onClick = {
                            onRestoreSelected(selectedFolderPaths.toList(), selectedTrackUris.toList())
                            selectedFolderPaths = emptySet()
                            selectedTrackUris = emptySet()
                            selectionMode = false
                        },
                        enabled = selectedCount > 0,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("omitted_restore_selected_button"),
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restaurar ($selectedCount)")
                    }
                } else {
                    OutlinedButton(
                        onClick = { selectionMode = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Seleccionar varios")
                    }
                    Button(
                        onClick = { confirmRestoreAll = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("omitted_restore_all_button"),
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restaurar todos")
                    }
                }
            }
        }

        if (totalCount == 0) {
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
                        imageVector = Icons.Rounded.DoNotDisturbOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(52.dp),
                    )
                    Text(
                        text = "No hay elementos omitidos",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "Mantén presionada cualquier canción en la biblioteca o abre su menú para omitir la canción o su carpeta completa sin borrar archivos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.testTag("omitted_lazy_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomPadding.calculateBottomPadding() + 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Category 1: Carpetas omitidas (expandable/collapsible cards)
                if (omittedFolders.isNotEmpty()) {
                    item {
                        Text(
                            text = "Carpetas omitidas (${omittedFolders.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                        )
                    }
                    items(omittedFolders, key = { "folder:${it.folderPath}" }) { folder ->
                        val isExpanded = folder.folderPath in expandedFolders
                        val isSelected = folder.folderPath in selectedFolderPaths
                        val folderTracks = omittedFolderTracks[folder.folderPath].orEmpty()
                        val displayName = folder.folderName.ifBlank {
                            folder.folderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Carpeta" }
                        }
                        val displayCount = if (folderTracks.isNotEmpty()) folderTracks.size else folder.audioCount

                        OmittedFolderCard(
                            folder = folder,
                            displayName = displayName,
                            displayCount = displayCount,
                            tracks = folderTracks,
                            isExpanded = isExpanded,
                            selectionMode = selectionMode,
                            isSelected = isSelected,
                            onToggleExpand = {
                                expandedFolders = if (isExpanded) {
                                    expandedFolders - folder.folderPath
                                } else {
                                    expandedFolders + folder.folderPath
                                }
                            },
                            onToggleSelect = {
                                selectedFolderPaths = if (isSelected) {
                                    selectedFolderPaths - folder.folderPath
                                } else {
                                    selectedFolderPaths + folder.folderPath
                                }
                            },
                            onRestoreFolder = { onRestoreFolder(folder.folderPath) },
                            onRestoreSingleTrack = onRestoreSingleTrackFromFolder,
                        )
                    }
                }

                // Category 2: Audios omitidos individualmente
                if (omittedTracks.isNotEmpty()) {
                    item {
                        Text(
                            text = "Audios omitidos individualmente (${omittedTracks.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        )
                    }
                    items(omittedTracks, key = { "track:${it.contentUri}" }) { track ->
                        val isSelected = track.contentUri in selectedTrackUris
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .clickable(enabled = selectionMode) {
                                    selectedTrackUris = if (isSelected) {
                                        selectedTrackUris - track.contentUri
                                    } else {
                                        selectedTrackUris + track.contentUri
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedTrackUris = if (checked) {
                                                selectedTrackUris + track.contentUri
                                            } else {
                                                selectedTrackUris - track.contentUri
                                            }
                                        },
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AudioFile,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.fileName.ifBlank { track.title },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = track.filePath.ifBlank { track.folderName },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = RoundedCornerShape(6.dp),
                                    ) {
                                        Text(
                                            text = track.format,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }

                                if (!selectionMode) {
                                    Spacer(Modifier.width(6.dp))
                                    OutlinedButton(
                                        onClick = { onRestoreIndividualTrack(track.contentUri) },
                                        modifier = Modifier.testTag("restore_omitted_track_${track.mediaId}"),
                                    ) {
                                        Text("Restaurar")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmRestoreAll) {
        AlertDialog(
            onDismissRequest = { confirmRestoreAll = false },
            title = { Text("Restaurar todos los omitidos") },
            text = {
                Text("Se volverán a mostrar todas las carpetas y canciones omitidas en tu biblioteca musical.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreAll()
                        confirmRestoreAll = false
                    },
                ) {
                    Text("Restaurar todos")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestoreAll = false }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun OmittedFolderCard(
    folder: ExcludedFolderEntity,
    displayName: String,
    displayCount: Int,
    tracks: List<OmittedFolderTrackEntity>,
    isExpanded: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onToggleExpand: () -> Unit,
    onToggleSelect: () -> Unit,
    onRestoreFolder: () -> Unit,
    onRestoreSingleTrack: (String) -> Unit,
) {
    val chevronAngle by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "folderExpandChevron",
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .testTag("omitted_folder_card_$displayName"),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = if (selectionMode) onToggleSelect else onToggleExpand)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() },
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = folder.folderPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    val subNote = if (folder.includeSubfolders) " · incluye subcarpetas" else ""
                    Text(
                        text = "$displayCount audios omitidos$subNote",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                if (!selectionMode) {
                    IconButton(onClick = onToggleExpand) {
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = if (isExpanded) "Contraer carpeta" else "Expandir carpeta",
                            modifier = Modifier.rotate(chevronAngle),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded && !selectionMode,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onRestoreFolder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_omitted_folder_$displayName"),
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restaurar carpeta completa")
                    }

                    if (tracks.isEmpty()) {
                        Text(
                            text = "No se guardaron vistas previas de audio. Al restaurar la carpeta se volverán a escanear sus archivos.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        tracks.forEachIndexed { idx, snap ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = snap.fileName.ifBlank { snap.title },
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${snap.folderName} · ${snap.format}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                TextButton(
                                    onClick = { onRestoreSingleTrack(snap.contentUri) },
                                    modifier = Modifier.testTag("restore_folder_single_track_${snap.mediaId}"),
                                ) {
                                    Text("Restaurar")
                                }
                            }
                            if (idx < tracks.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
