package com.example.music.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.util.FormatUtils
import com.example.music.data.EqPreset
import com.example.music.data.PlayerSettingsData
import com.example.music.data.VisualizerStyle
import com.example.music.service.AudioEffectsState
import com.example.music.theme.PlayerThemePreset
import com.example.music.theme.colorToHex

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicSettingsScreen(
    settings: PlayerSettingsData,
    effectsState: AudioEffectsState,
    sleepTimerRemainingMs: Long,
    omittedCount: Int,
    isPlaying: Boolean,
    hasRecordAudioPermission: Boolean,
    onSelectThemePreset: (PlayerThemePreset) -> Unit,
    onSetCustomAccent: (Int?) -> Unit,
    onToggleVisualizer: (Boolean) -> Unit,
    onRecordAudioPermissionResult: (Boolean) -> Unit,
    onSelectVisualizerStyle: (VisualizerStyle) -> Unit,
    onToggleEqualizer: (Boolean) -> Unit,
    onSelectEqPreset: (EqPreset) -> Unit,
    onUpdateEqBand: (Int, Int) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onOpenOmitted: () -> Unit,
    onRefreshLibrary: () -> Unit,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var showColorPicker by remember { mutableStateOf(false) }
    var customMinutesText by remember { mutableStateOf("25") }

    val recordAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = onRecordAudioPermissionResult,
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("music_settings_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = "Ajustes",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                text = "Personaliza el reproductor, el sonido y la biblioteca local.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // 1. Personalización (6 themes + custom color picker)
        item {
            SettingsCard(
                title = "Personalización",
                subtitle = "Elige un tema para el reproductor musical",
                icon = Icons.Rounded.Palette,
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PlayerThemePreset.entries.forEach { preset ->
                        val selected = settings.themePreset == preset
                        val swatchColor = if (selected && settings.customAccentArgb != null) {
                            Color(settings.customAccentArgb)
                        } else preset.defaultPrimary
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                )
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable { onSelectThemePreset(preset) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("theme_preset_${preset.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = if (preset.isLight && settings.customAccentArgb == null) Color.White else Color.Black,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { showColorPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_color_picker_button"),
                ) {
                    Icon(Icons.Rounded.ColorLens, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    val activeHex = colorToHex(
                        settings.customAccentArgb ?: MaterialTheme.colorScheme.primary.toArgb(),
                    )
                    Text("Color principal personalizado ($activeHex)")
                }
            }
        }

        // 2. Visualizador musical real
        item {
            SettingsCard(
                title = "Visualizador musical",
                subtitle = "Reacciona al audio real en reproducción",
                icon = Icons.Rounded.GraphicEq,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Activar visualizador", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = if (hasRecordAudioPermission) {
                                "Permiso de captura de espectro concedido"
                            } else {
                                "Requiere permiso de audio al activarse"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.visualizerEnabled,
                        onCheckedChange = { enable ->
                            if (enable && !hasRecordAudioPermission) {
                                recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                onToggleVisualizer(enable)
                            }
                        },
                        modifier = Modifier.testTag("visualizer_toggle"),
                    )
                }

                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VisualizerStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.visualizerStyle == style,
                            onClick = { onSelectVisualizerStyle(style) },
                            label = { Text(style.displayName) },
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                AudioVisualizerView(
                    style = settings.visualizerStyle,
                    effectsState = effectsState,
                    isPlaying = isPlaying,
                    enabled = settings.visualizerEnabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 3. Ecualizador real de 5 bandas
        item {
            SettingsCard(
                title = "Ecualizador de 5 bandas",
                subtitle = "Ajusta la respuesta de frecuencia del sistema de audio",
                icon = Icons.Rounded.Equalizer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Activar ecualizador", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = settings.eqEnabled,
                        onCheckedChange = onToggleEqualizer,
                        modifier = Modifier.testTag("eq_toggle"),
                    )
                }

                if (!effectsState.eqStatusMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = effectsState.eqStatusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EqPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.eqPreset == preset,
                            onClick = { onSelectEqPreset(preset) },
                            label = { Text(preset.displayName) },
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                val activeBands = if (settings.eqPreset == EqPreset.CUSTOM) {
                    settings.eqCustomBandsMb
                } else {
                    settings.eqPreset.bandLevelsMb
                }
                val minF = effectsState.eqMinLevelMb.toFloat()
                val maxF = effectsState.eqMaxLevelMb.toFloat().coerceAtLeast(minF + 1f)

                effectsState.eqBandLabels.forEachIndexed { idx, label ->
                    val currentMb = activeBands.getOrElse(idx) { 0 }.coerceIn(
                        effectsState.eqMinLevelMb,
                        effectsState.eqMaxLevelMb,
                    )
                    val db = currentMb / 100.0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(62.dp),
                        )
                        Slider(
                            value = currentMb.toFloat(),
                            onValueChange = { onUpdateEqBand(idx, it.toInt()) },
                            valueRange = minF..maxF,
                            enabled = settings.eqEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = String.format("%+.1f dB", db),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(56.dp),
                        )
                    }
                }
            }
        }

        // 4. Temporizador de apagado
        item {
            SettingsCard(
                title = "Temporizador de apagado",
                subtitle = "Detiene la reproducción automáticamente incluso con pantalla apagada",
                icon = Icons.Rounded.Bedtime,
            ) {
                if (sleepTimerRemainingMs > 0L) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Apagado programado",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = FormatUtils.formatDurationMs(sleepTimerRemainingMs),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        OutlinedButton(
                            onClick = onCancelSleepTimer,
                            modifier = Modifier.testTag("cancel_sleep_timer_button"),
                        ) {
                            Text("Cancelar")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                val presets = listOf(15, 30, 45, 60, 90, 120)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { min ->
                        FilterChip(
                            selected = false,
                            onClick = { onStartSleepTimer(min) },
                            label = { Text("$min min") },
                            modifier = Modifier.testTag("sleep_timer_${min}m"),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = customMinutesText,
                        onValueChange = { customMinutesText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Minutos personalizados") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val mins = customMinutesText.toIntOrNull()
                            if (mins != null && mins > 0) onStartSleepTimer(mins)
                        },
                        enabled = (customMinutesText.toIntOrNull() ?: 0) > 0,
                    ) {
                        Text("Activar")
                    }
                }
            }
        }

        // 5. Biblioteca y acceso compacto a Omitidos
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(onClick = onOpenOmitted)
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .testTag("settings_omitted_row"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoNotDisturbOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Omitidos",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Canciones y carpetas excluidas del reproductor",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = omittedCount.toString(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("settings_omitted_count"),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Abrir Omitidos",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Button(
                        onClick = onRefreshLibrary,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Actualizar biblioteca ahora")
                    }
                }
            }
        }

        // 7. Acerca de (créditos exactos al final de Ajustes)
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    .testTag("about_credits_card"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Acerca de:",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Aplicación creada por Nelson Rojas (Rojas Balam)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "2026",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Balam App Studio",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showColorPicker) {
        val currentArgb = settings.customAccentArgb ?: MaterialTheme.colorScheme.primary.toArgb()
        CustomColorPickerDialog(
            initialColorArgb = currentArgb,
            onConfirm = { argb -> onSetCustomAccent(argb) },
            onResetPreset = { onSetCustomAccent(null) },
            onDismiss = { showColorPicker = false },
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}
