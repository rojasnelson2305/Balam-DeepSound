package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.audio.AudioPlayerState
import com.example.core.audio.PlayerSourceSlot
import com.example.core.util.FormatUtils
import com.example.core.wav.WavInfo
import com.example.ui.theme.CharcoalBase
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.DeepAmethyst
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IntegrityTeal
import com.example.ui.theme.IrisTint
import com.example.ui.theme.PureMist
import com.example.ui.theme.SilverHaze
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.VioletBorderGlow

@Composable
fun MiniAudioPlayerBar(
    state: AudioPlayerState,
    onTogglePlayPause: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.hasTrack) return
    val progress = if (state.durationMs > 0) {
        (state.currentPositionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .testTag("mini_player_bar"),
        shape = RoundedCornerShape(18.dp),
        color = CharcoalElevated.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, VioletBorderGlow),
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(IrisTint),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isPlaying) {
                        WaveformBarVisualizer(
                            isAnimating = true,
                            barCount = 5,
                            modifier = Modifier
                                .width(22.dp)
                                .height(18.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = SoftLavender,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = PureMist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val slotLabel = when {
                        state.canCompareAB && state.activeSlot == PlayerSourceSlot.COMPARE_ORIGINAL -> "Original · "
                        state.canCompareAB -> "Procesada · "
                        else -> ""
                    }
                    Text(
                        text = "$slotLabel${FormatUtils.formatDurationMs(state.currentPositionMs.toLong())} / ${FormatUtils.formatDurationMs(state.durationMs.toLong())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.canCompareAB && state.activeSlot == PlayerSourceSlot.PRIMARY) {
                            IntegrityTeal
                        } else {
                            SilverHaze
                        },
                        maxLines = 1,
                    )
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.testTag("mini_player_toggle"),
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
                        tint = SoftLavender,
                        modifier = Modifier.size(26.dp),
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar reproductor",
                        tint = SilverHaze,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(CharcoalBorder),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(2.dp)
                        .background(ElectricViolet),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerDetailSheet(
    state: AudioPlayerState,
    technicalInfo: WavInfo?,
    onTogglePlayPause: () -> Unit,
    onSeek: (Int) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSwitchSlot: (PlayerSourceSlot) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CharcoalBase,
        contentColor = PureMist,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(CharcoalBorder),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reproductor y comprobación",
                        style = MaterialTheme.typography.labelMedium,
                        color = SoftLavender,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = PureMist,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = SilverHaze)
                }
            }

            Spacer(Modifier.height(18.dp))

            // Visual spectrum
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(CharcoalElevated)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                WaveformBarVisualizer(
                    isAnimating = state.isPlaying,
                    barCount = 24,
                    activeColor = if (state.activeSlot == PlayerSourceSlot.PRIMARY) ElectricViolet else SoftLavender,
                    highlightColor = if (state.activeSlot == PlayerSourceSlot.PRIMARY) SoftLavender else IntegrityTeal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                )
            }

            // A/B Comparison toggle when original is available
            if (state.canCompareAB) {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CompareArrows,
                        contentDescription = null,
                        tint = SoftLavender,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Comparar audio A/B:",
                        style = MaterialTheme.typography.bodySmall,
                        color = SilverHaze,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BalamOptionPill(
                        label = "Original",
                        selected = state.activeSlot == PlayerSourceSlot.COMPARE_ORIGINAL,
                        testTag = "compare_original_tab",
                        modifier = Modifier.weight(1f),
                        onClick = { onSwitchSlot(PlayerSourceSlot.COMPARE_ORIGINAL) },
                    )
                    BalamOptionPill(
                        label = "Procesada",
                        selected = state.activeSlot == PlayerSourceSlot.PRIMARY,
                        testTag = "compare_processed_tab",
                        modifier = Modifier.weight(1f),
                        onClick = { onSwitchSlot(PlayerSourceSlot.PRIMARY) },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Seek bar
            val maxDur = state.durationMs.coerceAtLeast(1).toFloat()
            Slider(
                value = state.currentPositionMs.toFloat().coerceIn(0f, maxDur),
                onValueChange = { onSeek(it.toInt()) },
                valueRange = 0f..maxDur,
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
                    text = FormatUtils.formatDurationMs(state.currentPositionMs.toLong()),
                    style = MaterialTheme.typography.labelMedium,
                    color = SilverHaze,
                )
                Text(
                    text = FormatUtils.formatDurationMs(state.durationMs.toLong()),
                    style = MaterialTheme.typography.labelMedium,
                    color = SilverHaze,
                )
            }

            Spacer(Modifier.height(12.dp))

            // Play/Pause button centered
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = DeepAmethyst,
                    border = BorderStroke(1.5.dp, SoftLavender.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .size(64.dp)
                        .testTag("player_sheet_play_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
                            tint = PureMist,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Volume control
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
                    contentDescription = null,
                    tint = SilverHaze,
                    modifier = Modifier.size(20.dp),
                )
                Slider(
                    value = state.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = SoftLavender,
                        activeTrackColor = ElectricViolet,
                        inactiveTrackColor = CharcoalElevated,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("player_volume_slider"),
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Control de volumen",
                    tint = SoftLavender,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "${(state.volume * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = PureMist,
                    modifier = Modifier.width(38.dp),
                )
            }

            if (state.errorMessage != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorCrimson,
                )
            }

            // Technical WAV specs
            if (technicalInfo != null) {
                Spacer(Modifier.height(16.dp))
                BalamGlassCard(contentPadding = 14.dp) {
                    Text(
                        text = "Información técnica WAV PCM",
                        style = MaterialTheme.typography.titleSmall,
                        color = SoftLavender,
                    )
                    Spacer(Modifier.height(6.dp))
                    TechStatRow("Frecuencia", "${technicalInfo.sampleRate} Hz (${FormatUtils.formatSampleRate(technicalInfo.sampleRate)})")
                    TechStatRow("Profundidad", "${technicalInfo.bitsPerSample} bits por muestra")
                    TechStatRow("Canales", FormatUtils.channelsLabel(technicalInfo.channels))
                    TechStatRow("Tasa de bits", FormatUtils.formatBitrateKbps(technicalInfo.byteRate))
                    TechStatRow("Tamaño de datos PCM", FormatUtils.formatBytes(technicalInfo.dataSize))
                    TechStatRow("Tamaño total", FormatUtils.formatBytes(technicalInfo.totalFileSize))
                }
            }
        }
    }
}
