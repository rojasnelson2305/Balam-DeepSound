package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.audio.AudioPlayerState
import com.example.core.util.FormatUtils
import com.example.data.db.ProcessedWavEntity
import com.example.ui.components.BalamGlassCard
import com.example.ui.components.BalamSecondaryButton
import com.example.ui.components.WaveformBarVisualizer
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.DeepAmethyst
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IrisTint
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PureMist
import com.example.ui.theme.SilverHaze
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.VioletBorderGlow

/**
 * Conventional dark audio player entry screen.
 * Shows zero steganography/hide/extract affordances.
 * Holding strictly on the app name "Balam DeepSound" for ~3 seconds activates Private Mode.
 */
@Composable
fun PlayerHomeScreen(
    playerState: AudioPlayerState,
    tracks: List<ProcessedWavEntity>,
    onOpenAudioUri: (Uri) -> Unit,
    onPlayTrack: (ProcessedWavEntity) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Int) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onUnlockPrivateMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var titleActivatedPulse by remember { mutableStateOf(false) }

    val openSongLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(onOpenAudioUri) }

    val titleColor by animateColorAsState(
        targetValue = if (titleActivatedPulse) SoftLavender else PureMist,
        animationSpec = tween(durationMillis = 220),
        label = "title_pulse",
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("public_player_screen"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Minimal music player top bar with discrete 3s long-press strictly on the app name
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_balam_emblem),
                        contentDescription = stringResource(R.string.cd_app_emblem),
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = titleColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val pointerId = down.id
                                    val abortedEarly = withTimeoutOrNull(3000L) {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                            if (change == null || !change.pressed || change.isConsumed) {
                                                return@withTimeoutOrNull true
                                            }
                                            val dragDist = (change.position - down.position).getDistance()
                                            if (dragDist > viewConfiguration.touchSlop * 2f) {
                                                return@withTimeoutOrNull true
                                            }
                                        }
                                    }
                                    if (abortedEarly == null) {
                                        titleActivatedPulse = true
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onUnlockPrivateMode()
                                    }
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("app_title_secret_trigger"),
                    )
                }

                IconButton(
                    onClick = { openSongLauncher.launch(arrayOf("audio/*")) },
                    modifier = Modifier.testTag("player_open_audio_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "Abrir canción",
                        tint = SoftLavender,
                    )
                }
            }
        }

        // Album Art & Spectrum Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(ObsidianVoid),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.bg_balam_wave),
                    contentDescription = stringResource(R.string.cd_hero_wave),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    ObsidianVoid.copy(alpha = 0.25f),
                                    ObsidianVoid.copy(alpha = 0.78f),
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(IrisTint.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playerState.isPlaying) {
                            WaveformBarVisualizer(
                                isAnimating = true,
                                barCount = 9,
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(40.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = null,
                                tint = SoftLavender,
                                modifier = Modifier.size(54.dp),
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (playerState.hasTrack) playerState.title else "Sin pista seleccionada",
                            style = MaterialTheme.typography.titleLarge,
                            color = PureMist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (playerState.hasTrack) "Audio local de alta fidelidad" else "Abre una canción desde tu dispositivo",
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftLavender,
                        )
                    }
                }
            }
        }

        // Player Controls
        item {
            BalamGlassCard(highlighted = playerState.hasTrack) {
                val maxDur = playerState.durationMs.coerceAtLeast(1).toFloat()
                Slider(
                    value = playerState.currentPositionMs.toFloat().coerceIn(0f, maxDur),
                    onValueChange = { onSeekTo(it.toInt()) },
                    valueRange = 0f..maxDur,
                    enabled = playerState.hasTrack,
                    colors = SliderDefaults.colors(
                        thumbColor = SoftLavender,
                        activeTrackColor = ElectricViolet,
                        inactiveTrackColor = CharcoalElevated,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = FormatUtils.formatDurationMs(playerState.currentPositionMs.toLong()),
                        style = MaterialTheme.typography.labelMedium,
                        color = SilverHaze,
                    )
                    Text(
                        text = FormatUtils.formatDurationMs(playerState.durationMs.toLong()),
                        style = MaterialTheme.typography.labelMedium,
                        color = SilverHaze,
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { onSeekTo((playerState.currentPositionMs - 10_000).coerceAtLeast(0)) },
                        enabled = playerState.hasTrack,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Retroceder 10 segundos",
                            tint = SilverHaze,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(Modifier.width(18.dp))
                    Surface(
                        onClick = {
                            if (playerState.hasTrack) {
                                onTogglePlayPause()
                            } else {
                                openSongLauncher.launch(arrayOf("audio/*"))
                            }
                        },
                        shape = CircleShape,
                        color = DeepAmethyst,
                        border = BorderStroke(1.5.dp, VioletBorderGlow),
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("player_home_play_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playerState.isPlaying) "Pausar" else "Reproducir",
                                tint = PureMist,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(18.dp))
                    IconButton(
                        onClick = {
                            onSeekTo((playerState.currentPositionMs + 10_000).coerceAtMost(playerState.durationMs))
                        },
                        enabled = playerState.hasTrack,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Adelantar 10 segundos",
                            tint = SilverHaze,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.VolumeDown,
                        contentDescription = null,
                        tint = SilverHaze,
                        modifier = Modifier.size(20.dp),
                    )
                    Slider(
                        value = playerState.volume,
                        onValueChange = onVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = SoftLavender,
                            activeTrackColor = ElectricViolet,
                            inactiveTrackColor = CharcoalElevated,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Control de volumen",
                        tint = SoftLavender,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "${(playerState.volume * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = PureMist,
                        modifier = Modifier.width(38.dp),
                    )
                }

                if (playerState.errorMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = playerState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorCrimson,
                    )
                }
            }
        }

        // Open audio CTA
        item {
            BalamSecondaryButton(
                text = "Elegir canción del teléfono",
                icon = Icons.Rounded.FolderOpen,
                testTag = "player_pick_song_button",
                modifier = Modifier.fillMaxWidth(),
                onClick = { openSongLauncher.launch(arrayOf("audio/*")) },
            )
        }

        // Plain local tracks list (no hidden/encryption indicators on public facade)
        if (tracks.isNotEmpty()) {
            item {
                Text(
                    text = "Pistas recientes",
                    style = MaterialTheme.typography.titleMedium,
                    color = PureMist,
                )
            }
            items(tracks, key = { it.id }) { track ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CharcoalElevated.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayTrack(track) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(IrisTint),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = SoftLavender,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                color = PureMist,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${FormatUtils.formatDurationMs(track.durationMs)} · ${FormatUtils.formatSampleRate(track.sampleRate)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SilverHaze,
                            )
                        }
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "Reproducir",
                            tint = SoftLavender,
                        )
                    }
                }
            }
        }
    }
}
