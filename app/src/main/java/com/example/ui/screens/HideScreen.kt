package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.storage.SelectedSafFile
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
import com.example.ui.state.HideUiState
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IntegrityTeal
import com.example.ui.theme.IntegrityTealDark
import com.example.ui.theme.PureMist
import com.example.ui.theme.SilverHaze
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.WarningAmber
import java.io.File

@Composable
fun HideScreen(
    uiState: HideUiState,
    onSelectCarrier: (android.net.Uri) -> Unit,
    onAddFiles: (List<android.net.Uri>) -> Unit,
    onAddFolder: (android.net.Uri) -> Unit,
    onRemoveFile: (SelectedSafFile) -> Unit,
    onClearFiles: () -> Unit,
    onPasswordChange: (String) -> Unit,
    onPasswordConfirmChange: (String) -> Unit,
    onToggleCompression: (Boolean) -> Unit,
    onSelectLsbDepth: (Int?) -> Unit,
    onStartEmbed: () -> Unit,
    onCancelEmbed: () -> Unit,
    onExportWav: (android.net.Uri) -> Unit,
    onCompareAB: (processedFile: File, originalFile: File?, title: String) -> Unit,
    onDismissMessages: () -> Unit,
    suggestedFileName: String,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier,
) {
    var showPassword by rememberSaveable { mutableStateOf(false) }

    val pickWavLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(onSelectCarrier) }

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> if (uris.isNotEmpty()) onAddFiles(uris) }

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let(onAddFolder) }

    val saveWavLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav"),
    ) { uri -> uri?.let(onExportWav) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ElectricViolet,
        unfocusedBorderColor = CharcoalBorder,
        focusedTextColor = PureMist,
        unfocusedTextColor = PureMist,
        focusedLabelColor = SoftLavender,
        unfocusedLabelColor = SilverHaze,
        cursorColor = SoftLavender,
        focusedContainerColor = CharcoalElevated.copy(alpha = 0.5f),
        unfocusedContainerColor = CharcoalElevated.copy(alpha = 0.35f),
    )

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
                title = "Ocultar archivos en WAV",
                subtitle = "Inserta imágenes, PDF, ZIP, APK, videos o carpetas completas mediante esteganografía LSB reversible.",
            )
        }

        if (uiState.errorMessage != null) {
            item {
                MessageBanner(uiState.errorMessage, isError = true, onDismiss = onDismissMessages)
            }
        }
        if (uiState.statusMessage != null) {
            item {
                MessageBanner(uiState.statusMessage, isError = false, onDismiss = onDismissMessages)
            }
        }

        // Step 1: Carrier WAV
        item {
            BalamGlassCard(highlighted = uiState.carrierWavInfo != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ElectricViolet)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.carrierFileName.isBlank()) {
                                "1. Canción portadora (WAV PCM)"
                            } else {
                                uiState.carrierFileName
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = PureMist,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val info = uiState.carrierWavInfo
                        if (info != null) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${FormatUtils.formatSampleRate(info.sampleRate)} · ${info.bitsPerSample}-bit · ${FormatUtils.channelsLabel(info.channels)} · ${FormatUtils.formatDurationMs(info.durationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftLavender,
                            )
                        }
                    }
                }
                if (uiState.carrierWavInfo != null) {
                    val info = uiState.carrierWavInfo
                    Spacer(Modifier.height(10.dp))
                    TechStatRow("Tamaño WAV original", FormatUtils.formatBytes(info.totalFileSize))
                    TechStatRow("Capacidad 1 LSB (inaudible)", FormatUtils.formatBytes(info.capacityBytes(1)))
                    TechStatRow("Capacidad 2 LSB (equilibrio)", FormatUtils.formatBytes(info.capacityBytes(2)))
                    TechStatRow("Capacidad 4 LSB (máxima)", FormatUtils.formatBytes(info.capacityBytes(4)))
                }
                Spacer(Modifier.height(12.dp))
                BalamSecondaryButton(
                    text = if (uiState.carrierWavInfo == null) "Seleccionar canción WAV" else "Cambiar WAV",
                    icon = Icons.Rounded.FolderOpen,
                    enabled = !uiState.isProcessing,
                    testTag = "hide_pick_wav_button",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { pickWavLauncher.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*")) },
                )
            }
        }

        // Step 2: Files & Folder to hide
        item {
            BalamGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "2. Archivos a ocultar (${uiState.selectedFiles.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = PureMist,
                    )
                    if (uiState.selectedFiles.isNotEmpty()) {
                        TextButton(onClick = onClearFiles, enabled = !uiState.isProcessing) {
                            Text("Limpiar", color = ErrorCrimson)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Se conservan nombres, extensiones y estructura de carpetas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverHaze,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BalamSecondaryButton(
                        text = "Archivos",
                        icon = Icons.Rounded.Add,
                        enabled = !uiState.isProcessing,
                        testTag = "hide_add_files_button",
                        modifier = Modifier.weight(1f),
                        onClick = { pickFilesLauncher.launch(arrayOf("*/*")) },
                    )
                    BalamSecondaryButton(
                        text = "Carpeta",
                        icon = Icons.Rounded.CreateNewFolder,
                        enabled = !uiState.isProcessing,
                        testTag = "hide_add_folder_button",
                        modifier = Modifier.weight(1f),
                        onClick = { pickFolderLauncher.launch(null) },
                    )
                }

                if (uiState.selectedFiles.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = CharcoalBorder)
                    Spacer(Modifier.height(6.dp))
                    val previewLimit = 8
                    uiState.selectedFiles.take(previewLimit).forEach { file ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.InsertDriveFile,
                                contentDescription = null,
                                tint = SoftLavender,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.relativePath,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMist,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = FormatUtils.formatBytes(file.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SilverHaze,
                                )
                            }
                            IconButton(
                                onClick = { onRemoveFile(file) },
                                enabled = !uiState.isProcessing,
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Quitar archivo",
                                    tint = SilverHaze,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    if (uiState.selectedFiles.size > previewLimit) {
                        Text(
                            text = "+ ${uiState.selectedFiles.size - previewLimit} archivo(s) más incluidos",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLavender,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }

        // Capacity Meter
        if (uiState.carrierWavInfo != null) {
            item {
                val cap = uiState.availableCapacityBytes.coerceAtLeast(1L)
                val used = uiState.estimatedContainerBytes
                val ratio = (used.toFloat() / cap.toFloat()).coerceIn(0f, 1f)
                val fits = uiState.fitsInCarrier
                BalamGlassCard(highlighted = !fits) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Uso de espacio (${uiState.effectiveLsbDepth} LSB)", style = MaterialTheme.typography.titleSmall, color = PureMist)
                        TechBadge(
                            text = if (fits) "${(ratio * 100).toInt()}%" else "Excede",
                            tint = if (fits) IntegrityTeal else ErrorCrimson,
                            background = if (fits) IntegrityTealDark else ErrorCrimson.copy(alpha = 0.2f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = when {
                            !fits -> ErrorCrimson
                            ratio > 0.85f -> WarningAmber
                            else -> ElectricViolet
                        },
                        trackColor = CharcoalElevated,
                        strokeCap = StrokeCap.Round,
                    )
                    Spacer(Modifier.height(10.dp))
                    TechStatRow("Tamaño total archivos", FormatUtils.formatBytes(uiState.totalPayloadBytes))
                    TechStatRow("Espacio disponible", FormatUtils.formatBytes(uiState.availableCapacityBytes))
                    TechStatRow("Tamaño estimado final WAV", FormatUtils.formatBytes(uiState.carrierWavInfo.totalFileSize), valueColor = SoftLavender)
                }
            }
        }

        // Step 3: LSB Depth, Compression & Password AES-256-GCM
        item {
            BalamGlassCard {
                Text("3. Opciones y cifrado", style = MaterialTheme.typography.titleMedium, color = PureMist)
                Spacer(Modifier.height(10.dp))
                Text("Densidad LSB", style = MaterialTheme.typography.labelLarge, color = SoftLavender)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BalamOptionPill(
                        label = "Auto",
                        selected = uiState.requestedLsbDepth == null,
                        testTag = "hide_lsb_auto",
                        modifier = Modifier.weight(1.2f),
                        onClick = { onSelectLsbDepth(null) },
                    )
                    for (d in 1..4) {
                        BalamOptionPill(
                            label = "$d",
                            selected = uiState.requestedLsbDepth == d,
                            testTag = "hide_lsb_$d",
                            modifier = Modifier.weight(0.8f),
                            onClick = { onSelectLsbDepth(d) },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Comprimir antes de insertar", style = MaterialTheme.typography.titleSmall, color = PureMist)
                        Text(
                            "Aplica Deflate automáticamente cuando reduce el tamaño.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SilverHaze,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = uiState.compressWhenBeneficial,
                        onCheckedChange = onToggleCompression,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureMist,
                            checkedTrackColor = ElectricViolet,
                        ),
                        modifier = Modifier.testTag("hide_compress_switch"),
                    )
                }
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = CharcoalBorder)
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = SoftLavender, modifier = Modifier.size(18.dp))
                    Text("Contraseña opcional (AES-256-GCM)", style = MaterialTheme.typography.titleSmall, color = PureMist)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Derivación PBKDF2-HMAC-SHA256 con salt e IV únicos. Nunca se almacena en texto plano.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverHaze,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = uiState.password,
                    onValueChange = onPasswordChange,
                    label = { Text("Contraseña (dejar vacío sin cifrar)") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Mostrar u ocultar contraseña",
                                tint = SilverHaze,
                            )
                        }
                    },
                    colors = textFieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hide_password_input"),
                )
                if (uiState.password.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = uiState.passwordConfirm,
                        onValueChange = onPasswordConfirmChange,
                        label = { Text("Confirmar contraseña") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        isError = uiState.passwordConfirm.isNotEmpty() && uiState.password != uiState.passwordConfirm,
                        colors = textFieldColors,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hide_password_confirm_input"),
                    )
                }
            }
        }

        // Embed CTA or Progress
        item {
            if (uiState.isProcessing) {
                OperationProgressCard(
                    stage = uiState.progressStage,
                    progress = uiState.progressValue,
                    onCancel = onCancelEmbed,
                )
            } else {
                val canStart = uiState.carrierWavInfo != null &&
                    uiState.selectedFiles.isNotEmpty() &&
                    (uiState.password.isEmpty() || uiState.password == uiState.passwordConfirm)
                BalamPrimaryButton(
                    text = "Ocultar archivos en WAV",
                    icon = Icons.Rounded.Lock,
                    enabled = canStart,
                    testTag = "hide_start_button",
                    onClick = onStartEmbed,
                )
            }
        }

        // Result Card
        uiState.result?.let { res ->
            item {
                BalamGlassCard(highlighted = true) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = IntegrityTeal)
                        Text("Ocultamiento completado", style = MaterialTheme.typography.titleMedium, color = IntegrityTeal)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TechBadge("${res.fileCount} archivo(s)")
                        TechBadge("${res.lsbDepthUsed} LSB")
                        if (res.isEncrypted) {
                            TechBadge("AES-256-GCM", tint = IntegrityTeal, background = IntegrityTealDark)
                        }
                        if (res.wasCompressed) {
                            TechBadge("Comprimido")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    TechStatRow("Audio original", FormatUtils.formatBytes(uiState.carrierWavInfo?.totalFileSize ?: 0L))
                    TechStatRow("Datos insertados", FormatUtils.formatBytes(res.finalEmbeddedBytes))
                    TechStatRow("WAV final", FormatUtils.formatBytes(res.outputFile.length()), valueColor = SoftLavender)
                    TechStatRow("SHA-256 final", FormatUtils.shortHash(res.outputSha256Hex, 16), valueColor = IntegrityTeal)

                    Spacer(Modifier.height(14.dp))
                    BalamPrimaryButton(
                        text = "Guardar WAV en ubicación elegida",
                        icon = Icons.Rounded.Download,
                        testTag = "hide_export_result_button",
                        onClick = { saveWavLauncher.launch(suggestedFileName) },
                    )
                    Spacer(Modifier.height(10.dp))
                    BalamSecondaryButton(
                        text = "Comparar Original vs Procesada",
                        icon = Icons.Rounded.CompareArrows,
                        testTag = "hide_compare_ab_button",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            onCompareAB(res.outputFile, uiState.carrierLocalFile, suggestedFileName)
                        },
                    )
                }
            }
        }
    }
}
