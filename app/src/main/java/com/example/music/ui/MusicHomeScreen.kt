package com.example.music.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.util.FormatUtils
import com.example.music.data.MusicTrackEntity
import com.example.music.data.PlayerSettingsData
import com.example.music.data.RepeatModeOption
import com.example.music.service.AudioEffectsState
import com.example.music.service.MusicPlaybackState
import com.example.music.viewmodel.MusicLibraryUiState
import com.example.music.viewmodel.PlaylistWithItems

private const val PRIVATE_UNLOCK_HOLD_MS = 3000L

@Composable
fun MusicHomeScreen(
    playbackState: MusicPlaybackState,
    libraryState: MusicLibraryUiState,
    settings: PlayerSettingsData,
    effectsState: AudioEffectsState,
    sleepTimerRemainingMs: Long,
    onTogglePlayPause: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleFavorite: (MusicTrackEntity) -> Unit,
    onPlayTracks: (List<MusicTrackEntity>, Int, Long?) -> Unit,
    onHideTrack: (MusicTrackEntity) -> Unit,
    onOpenSourceFolder: (String, String) -> Unit,
    onRequestOmitFolder: (String, String) -> Unit,
    onRequestAudioPermission: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onUnlockPrivateMode: () -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var isPressingTitle by remember { mutableStateOf(false) }
    val titleScale by animateFloatAsState(
        targetValue = if (isPressingTitle) 0.96f else 1f,
        label = "titleHoldScale",
    )

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val activeTrack = playbackState.currentTrack
    val progressFraction = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val displayFraction = if (isScrubbing) scrubFraction else progressFraction
    val displayPositionMs = if (isScrubbing) (scrubFraction * playbackState.durationMs).toLong() else playbackState.positionMs

    val recentTracks = remember(libraryState.allTracks) {
        libraryState.allTracks.sortedByDescending { it.dateAddedSec }.take(8)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("public_player_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header with emblem and the discrete 3s long-press trigger strictly on "Balam DeepSound"
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_balam_emblem),
                        contentDescription = "Balam DeepSound",
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Balam DeepSound",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .scale(titleScale)
                            .testTag("app_title_secret_trigger")
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    isPressingTitle = true
                                    val aborted = withTimeoutOrNull(PRIVATE_UNLOCK_HOLD_MS) {
                                        waitForUpOrCancellation()
                                    }
                                    isPressingTitle = false
                                    if (aborted == null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onUnlockPrivateMode()
                                    }
                                }
                            }
                            .padding(vertical = 8.dp),
                    )
                }

                if (sleepTimerRemainingMs > 0L) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = "Temporizador activo",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = FormatUtils.formatDurationMs(sleepTimerRemainingMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }

        // Main Now Playing Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AlbumArtView(
                        trackUri = activeTrack?.contentUri,
                        albumId = activeTrack?.albumId ?: 0L,
                        contentDescription = activeTrack?.title ?: "Portada de reproducción",
                        isPlaying = playbackState.isPlaying,
                        cornerRadius = 20.dp,
                        iconSize = 56.dp,
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .aspectRatio(1f)
                            .clickable(enabled = activeTrack != null, onClick = onOpenNowPlaying),
                    )

                    Spacer(Modifier.height(16.dp))

                    // Title + Favorite
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeTrack?.title ?: "Listo para reproducir",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = activeTrack?.let { "${it.artist} · ${it.album}" }
                                    ?: "Selecciona una canción de tu biblioteca local",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (activeTrack != null) {
                            val isFav = activeTrack.contentUri in libraryState.favoriteUris
                            IconButton(
                                onClick = { onToggleFavorite(activeTrack) },
                                modifier = Modifier.testTag("home_favorite_button"),
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = if (isFav) "Quitar de favoritos" else "Añadir a favoritos",
                                    tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (activeTrack != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = activeTrack.format,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = "${playbackState.currentIndex + 1} / ${playbackState.queue.size.coerceAtLeast(1)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    if (settings.visualizerEnabled) {
                        Spacer(Modifier.height(12.dp))
                        AudioVisualizerView(
                            style = settings.visualizerStyle,
                            effectsState = effectsState,
                            isPlaying = playbackState.isPlaying,
                            enabled = settings.visualizerEnabled,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // Seek bar
                    Slider(
                        value = displayFraction,
                        onValueChange = {
                            isScrubbing = true
                            scrubFraction = it
                        },
                        onValueChangeFinished = {
                            isScrubbing = false
                            if (playbackState.durationMs > 0L) {
                                onSeekTo((scrubFraction * playbackState.durationMs).toLong())
                            }
                        },
                        enabled = activeTrack != null && playbackState.durationMs > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_seek_slider"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = FormatUtils.formatDurationMs(displayPositionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = FormatUtils.formatDurationMs(playbackState.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onToggleShuffle,
                            modifier = Modifier.testTag("home_shuffle_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Reproducción aleatoria",
                                tint = if (playbackState.shuffleEnabled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        IconButton(
                            onClick = onPlayPrevious,
                            enabled = activeTrack != null,
                            modifier = Modifier.testTag("home_prev_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Canción anterior",
                                modifier = Modifier.size(32.dp),
                            )
                        }

                        Surface(
                            onClick = {
                                if (activeTrack != null) {
                                    onTogglePlayPause()
                                } else if (libraryState.allTracks.isNotEmpty()) {
                                    onPlayTracks(libraryState.allTracks, 0, null)
                                } else {
                                    onOpenLibrary()
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .size(64.dp)
                                .testTag("home_play_pause_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pausar" else "Reproducir",
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = onPlayNext,
                            enabled = activeTrack != null,
                            modifier = Modifier.testTag("home_next_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Siguiente canción",
                                modifier = Modifier.size(32.dp),
                            )
                        }

                        IconButton(
                            onClick = onCycleRepeat,
                            modifier = Modifier.testTag("home_repeat_button"),
                        ) {
                            Icon(
                                imageVector = if (playbackState.repeatMode == RepeatModeOption.ONE) {
                                    Icons.Rounded.RepeatOne
                                } else {
                                    Icons.Rounded.Repeat
                                },
                                contentDescription = playbackState.repeatMode.displayName,
                                tint = if (playbackState.repeatMode != RepeatModeOption.OFF) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Volume Slider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
                            contentDescription = "Bajar volumen",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Slider(
                            value = playbackState.volumeFraction,
                            onValueChange = onVolumeChange,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp)
                                .testTag("home_volume_slider"),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Subir volumen",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Permission Prompt if library permission not granted
        if (!libraryState.hasAudioPermission) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Detecta tu música automáticamente",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "Permite el acceso a los archivos de audio de tu dispositivo para mostrar canciones, álbumes, artistas y carpetas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                        Button(
                            onClick = onRequestAudioPermission,
                            modifier = Modifier.testTag("home_grant_permission_button"),
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Permitir acceso a música")
                        }
                    }
                }
            }
        }

        // Quick Playlists Carousel
        if (libraryState.playlists.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Tus listas",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    TextButton(onClick = onOpenPlaylists) {
                        Text("Ver todas")
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(libraryState.playlists.take(6), key = { it.playlist.id }) { pl: PlaylistWithItems ->
                        Surface(
                            onClick = {
                                val tracks = pl.items.map { it.second }
                                if (tracks.isNotEmpty()) {
                                    onPlayTracks(tracks, 0, pl.playlist.id)
                                } else {
                                    onOpenPlaylists()
                                }
                            },
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .width(156.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = pl.playlist.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${pl.trackCount} canciones",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Tracks
        if (recentTracks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Agregadas recientemente",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    TextButton(onClick = onOpenLibrary) {
                        Text("Biblioteca")
                    }
                }
            }
            itemsIndexed(recentTracks, key = { _, t -> t.contentUri }) { idx, track ->
                MusicTrackRow(
                    track = track,
                    isCurrent = activeTrack?.contentUri == track.contentUri,
                    isPlaying = playbackState.isPlaying,
                    isFavorite = track.contentUri in libraryState.favoriteUris,
                    onClick = { onPlayTracks(recentTracks, idx, null) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onOpenSourceFolder = { onOpenSourceFolder(track.folderPath, track.folderName) },
                    onHideFromPlayer = { onHideTrack(track) },
                    onOmitFolder = { onRequestOmitFolder(track.folderPath, track.folderName) },
                )
            }
        }
    }
}
