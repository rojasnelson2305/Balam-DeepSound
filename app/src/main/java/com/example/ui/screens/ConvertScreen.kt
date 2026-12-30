package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.FormatUtils
import com.example.ui.components.BalamGlassCard
import com.example.ui.components.BalamOptionPill
import com.example.ui.components.BalamPrimaryButton
import com.example.ui.components.BalamSecondaryButton
import com.example.ui.components.BalamSectionHeader
import com.example.ui.components.MessageBanner
import com.example.ui.components.OperationProgressCard
import com.example.ui.components.TechBadge
import com.example.ui.components.TechStatRow
import com.example.ui.state.ConvertUiState
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.IntegrityTeal
import com.example.ui.theme.IntegrityTealDark
import com.example.ui.theme.PureMist
import com.example.ui.theme.SilverHaze
import com.example.ui.theme.SoftLavender
import java.io.File

@Composable
fun ConvertScreen(
    uiState: ConvertUiState,
    onSelectSource: (android.net.Uri) -> Unit,
    onSampleRateChange: (Int) -> Unit,
    onBitDepthChange: (Int) -> Unit,
    onChannelsChange: (Int) -> Unit,
    onStartConversion: () -> Unit,
    onCancelConversion: () -> Unit,
    onExportWav: (android.net.Uri) -> Unit,
    onSendToHide: (File, String) -> Unit,
    onPlayFile: (File, String) -> Unit,
    onDismissMessages: () -> Unit,
    suggestedFileName: String,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier,
) {
    val openAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(onSelectSource) }

    val saveWavLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav"),
    ) { uri -> uri?.let(onExportWav) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            BalamSectionHeader(
                title = "Convertir audio a WAV PCM",
                subtitle = "Entrada: MP3, M4A, AAC, FLAC, OGG, OPUS, WAV (y WMA si tu dispositivo tiene códec).",
            )
        }

        if (uiState.errorMessage != null) {
            item {
                MessageBanner(
                    text = uiState.errorMessage,
                    isError = true,
                    onDismiss = onDismissMessages,
                )
            }
        }
        if (uiState.statusMessage != null) {
            item {
                MessageBanner(
                    text = uiState.statusMessage,
                    isError = false,
                    onDismiss = onDismissMessages,
                )
            }
        }

        // Source Picker Card
        item {
            BalamGlassCard(highlighted = uiState.sourceUri != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AudioFile,
                        contentDescription = null,
                        tint = SoftLavender,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.sourceUri == null) {
                                "1. Selecciona una canción"
                            } else {
                                uiState.sourceFileName
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = PureMist,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (uiState.sourceUri != null && uiState.sourceSizeBytes > 0L) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Tamaño original: ${FormatUtils.formatBytes(uiState.sourceSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SilverHaze,
                            )
                        }
                    }
                }

                if (uiState.sourceDurationMs > 0L || uiState.sourceSampleRate > 0) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = CharcoalBorder)
                    Spacer(Modifier.height(8.dp))
                    if (uiState.sourceDurationMs > 0L) {
                        TechStatRow("Duración", FormatUtils.formatDurationMs(uiState.sourceDurationMs))
                    }
                    if (uiState.sourceSampleRate > 0) {
                        TechStatRow("Frecuencia original", FormatUtils.formatSampleRate(uiState.sourceSampleRate))
                    }
                    if (uiState.sourceChannels > 0) {
                        TechStatRow("Canales originales", FormatUtils.channelsLabel(uiState.sourceChannels))
                    }
                    if (uiState.sourceMimeType.isNotBlank()) {
                        TechStatRow("Códec detectado", uiState.sourceMimeType)
                    }
                }

                Spacer(Modifier.height(14.dp))
                BalamSecondaryButton(
                    text = if (uiState.sourceUri == null) "Importar audio" else "Cambiar canción",
                    icon = Icons.Rounded.FolderOpen,
                    enabled = !uiState.isProcessing,
                    testTag = "convert_pick_audio_button",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        openAudioLauncher.launch(
                            arrayOf(
                                "audio/*",
                                "application/ogg",
                                "application/octet-stream",
                            ),
                        )
                    },
                )
            }
        }

        // Conversion options
        item {
            BalamGlassCard {
                Text(
                    text = "2. Parámetros de salida WAV PCM",
                    style = MaterialTheme.typography.titleMedium,
                    color = PureMist,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Salida sin compresión para máxima capacidad y calidad de ocultamiento.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverHaze,
                )

                Spacer(Modifier.height(14.dp))
                Text("Frecuencia de muestreo", style = MaterialTheme.typography.labelLarge, color = SoftLavender)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BalamOptionPill(
                        label = "44.1 kHz",
                        selected = uiState.options.targetSampleRate == 44100,
                        testTag = "convert_sr_44100",
                        modifier = Modifier.weight(1f),
                        onClick = { onSampleRateChange(44100) },
                    )
                    BalamOptionPill(
                        label = "48 kHz",
                        selected = uiState.options.targetSampleRate == 48000,
                        testTag = "convert_sr_48000",
                        modifier = Modifier.weight(1f),
                        onClick = { onSampleRateChange(48000) },
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text("Profundidad de bits", style = MaterialTheme.typography.labelLarge, color = SoftLavender)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BalamOptionPill(
                        label = "16 bits",
                        selected = uiState.options.targetBitDepth == 16,
                        testTag = "convert_bit_16",
                        modifier = Modifier.weight(1f),
                        onClick = { onBitDepthChange(16) },
                    )
                    BalamOptionPill(
                        label = "24 bits",
                        selected = uiState.options.targetBitDepth == 24,
                        testTag = "convert_bit_24",
                        modifier = Modifier.weight(1f),
                        onClick = { onBitDepthChange(24) },
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text("Canales", style = MaterialTheme.typography.labelLarge, color = SoftLavender)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BalamOptionPill(
                        label = "Mono",
                        selected = uiState.options.targetChannels == 1,
                        testTag = "convert_ch_mono",
                        modifier = Modifier.weight(1f),
                        onClick = { onChannelsChange(1) },
                    )
                    BalamOptionPill(
                        label = "Estéreo",
                        selected = uiState.options.targetChannels == 2,
                        testTag = "convert_ch_stereo",
                        modifier = Modifier.weight(1f),
                        onClick = { onChannelsChange(2) },
                    )
                }
            }
        }

        // Convert Button or Progress
        item {
            if (uiState.isProcessing) {
                OperationProgressCard(
                    stage = uiState.progressStage,
                    progress = uiState.progressValue,
                    onCancel = onCancelConversion,
                )
            } else {
                BalamPrimaryButton(
                    text = "Convertir a WAV PCM",
                    icon = Icons.Rounded.SwapHoriz,
                    enabled = uiState.sourceUri != null,
                    testTag = "convert_start_button",
                    onClick = onStartConversion,
                )
            }
        }

        // Result Card with Direct Handoff
        uiState.result?.let { result ->
            item {
                BalamGlassCard(highlighted = true) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = IntegrityTeal,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "WAV listo para usar",
                            style = MaterialTheme.typography.titleMedium,
                            color = IntegrityTeal,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TechBadge(
                            text = "${FormatUtils.formatSampleRate(result.outputSampleRate)} · ${result.outputBitDepth}b",
                            tint = IntegrityTeal,
                            background = IntegrityTealDark,
                        )
                        TechBadge(text = FormatUtils.channelsLabel(result.outputChannels))
                    }
                    Spacer(Modifier.height(10.dp))
                    TechStatRow("Duración", FormatUtils.formatDurationMs(result.durationMs))
                    TechStatRow("Tamaño original", FormatUtils.formatBytes(result.originalSizeBytes))
                    TechStatRow("Tamaño convertido", FormatUtils.formatBytes(result.convertedSizeBytes), valueColor = SoftLavender)

                    Spacer(Modifier.height(14.dp))
                    BalamPrimaryButton(
                        text = "Enviar directo a Ocultar archivos",
                        icon = Icons.Rounded.Lock,
                        testTag = "convert_send_to_hide_button",
                        onClick = { onSendToHide(result.outputFile, suggestedFileName) },
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BalamSecondaryButton(
                            text = "Reproducir",
                            icon = Icons.Rounded.PlayArrow,
                            testTag = "convert_play_result_button",
                            modifier = Modifier.weight(1f),
                            onClick = { onPlayFile(result.outputFile, suggestedFileName) },
                        )
                        BalamSecondaryButton(
                            text = "Guardar WAV",
                            icon = Icons.Rounded.Download,
                            testTag = "convert_export_result_button",
                            modifier = Modifier.weight(1f),
                            onClick = { saveWavLauncher.launch(suggestedFileName) },
                        )
                    }
                }
            }
        }
    }
}
