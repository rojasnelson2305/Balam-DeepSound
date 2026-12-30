package com.example.music.ui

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.music.data.MusicTrackEntity
import com.example.music.service.MusicPlaybackState

@Composable
fun FavoritesScreen(
    favoriteTracks: List<MusicTrackEntity>,
    playbackState: MusicPlaybackState,
    onPlayTracks: (List<MusicTrackEntity>, Int, Boolean?) -> Unit,
    onToggleFavorite: (MusicTrackEntity) -> Unit,
    onAddToPlaylistRequest: (MusicTrackEntity) -> Unit,
    onHideTrack: (MusicTrackEntity) -> Unit,
    onOpenSourceFolder: (String, String) -> Unit,
    onRequestOmitFolder: (String, String) -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("favorites_screen"),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = "Favoritos",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                text = "${favoriteTracks.size} canciones guardadas",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (favoriteTracks.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { onPlayTracks(favoriteTracks, 0, false) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Reproducir")
                    }
                    OutlinedButton(
                        onClick = {
                            val randomIdx = favoriteTracks.indices.random()
                            onPlayTracks(favoriteTracks, randomIdx, true)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Aleatorio")
                    }
                }
            }
        }

        if (favoriteTracks.isEmpty()) {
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
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(52.dp),
                    )
                    Text(
                        text = "Aún no tienes favoritos",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = "Pulsa el corazón en cualquier canción para guardarla aquí.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    bottom = bottomPadding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(favoriteTracks, key = { _, t -> t.contentUri }) { idx, track ->
                    MusicTrackRow(
                        track = track,
                        isCurrent = playbackState.currentTrack?.contentUri == track.contentUri,
                        isPlaying = playbackState.isPlaying,
                        isFavorite = true,
                        onClick = { onPlayTracks(favoriteTracks, idx, null) },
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
}
