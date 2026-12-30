package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.stego.EntryPreviewLoader
import com.example.core.stego.HiddenFileCategory
import com.example.core.stego.HiddenFileEntry
import com.example.core.util.FormatUtils
import com.example.ui.components.BalamGlassCard
import com.example.ui.components.BalamPrimaryButton
import com.example.ui.components.BalamSecondaryButton
import com.example.ui.components.BalamSectionHeader
import com.example.ui.components.MessageBanner
import com.example.ui.components.OperationProgressCard
import com.example.ui.components.TechBadge
import com.example.ui.components.TechStatRow
import com.example.ui.state.ExtractContainerState
import com.example.ui.state.ExtractUiState
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IntegrityTeal
import com.example.ui.theme.IntegrityTealDark
import com.example.ui.theme.IrisTint
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PureMist
import com.example.ui.theme.SilverHaze
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.WarningAmber

@Composable
fun ExtractScreen(
    uiState: ExtractUiState,
    thumbnails: Map<Int, Bitmap> = emptyMap(),
    fullPreview: Pair<HiddenFileEntry, Bitmap>? = null,
    onSelectWav: (android.net.Uri) -> Unit,
    onPasswordChange: (String) -> Unit,
    onUnlock: () -> Unit,
    onToggleEntry: (Int) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onExtractSelectedToFolder: (android.net.Uri) -> Unit,
    onExtractAllToFolder: (android.net.Uri) -> Unit,
    onOpenImagePreview: (HiddenFileEntry) -> Unit = {},
    onCloseImagePreview: () -> Unit = {},
    onCancel: () -> Unit,
    onDismissMessages: () -> Unit,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier,
) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var pendingExtractOnlySelected by rememberSaveable { mutableStateOf(true) }

    val openWavLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(onSelectWav) }

    val pickDestFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            if (pendingExtractOnlySelected) {
                onExtractSelectedToFolder(uri)
            } else {
                onExtractAllToFolder(uri)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            BalamSectionHeader(
                title = "Extraer archivos ocultos",
                subtitle = "Vista previa real, descifrado AES-256-GCM y verificación SHA-256.",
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

        // Source WAV Selector
        item {
            BalamGlassCard(highlighted = uiState.sourceLocalFile != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = IntegrityTeal)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.sourceFileName.isBlank()) {
                                "Selecciona una canción WAV"
                            } else {
                                uiState.sourceFileName
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = PureMist,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        uiState.wavInfo?.let { info ->
                            Text(
                                text = "${FormatUtils.formatSampleRate(info.sampleRate)} · ${info.bitsPerSample}-bit · ${FormatUtils.formatBytes(info.totalFileSize)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SilverHaze,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                BalamSecondaryButton(
                    text = if (uiState.sourceLocalFile == null) "Analizar canción WAV" else "Seleccionar otro WAV",
                    icon = Icons.Rounded.FolderOpen,
                    enabled = !uiState.isProcessing,
                    testTag = "extract_pick_wav_button",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { openWavLauncher.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*")) },
                )
            }
        }

        if (uiState.isProcessing) {
            item {
                OperationProgressCard(
                    stage = uiState.progressStage,
                    progress = uiState.progressValue,
                    onCancel = onCancel,
                )
            }
        }

        when (val container = uiState.containerState) {
            ExtractContainerState.Idle -> Unit

            ExtractContainerState.NotDetected -> {
                item {
                    BalamGlassCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = WarningAmber)
                            Column {
                                Text(
                                    "Sin contenedor compatible",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = WarningAmber,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "No se encontró la cabecera BLDS en este archivo WAV. Es posible que sea un audio normal o haya sido recodificado.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SilverHaze,
                                )
                            }
                        }
                    }
                }
            }

            is ExtractContainerState.LockedEncrypted -> {
                item {
                    BalamGlassCard(highlighted = true) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = ElectricViolet)
                            Text(
                                "Contenedor cifrado detectado",
                                style = MaterialTheme.typography.titleMedium,
                                color = PureMist,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TechBadge("AES-256-GCM", tint = IntegrityTeal, background = IntegrityTealDark)
                            TechBadge("${container.header.lsbDepth} LSB")
                            TechBadge(FormatUtils.formatBytes(container.header.payloadLength))
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Introduce la contraseña para verificar y descifrar los archivos ocultos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SilverHaze,
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = uiState.passwordInput,
                            onValueChange = onPasswordChange,
                            label = { Text("Contraseña") },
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
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricViolet,
                                unfocusedBorderColor = CharcoalBorder,
                                focusedTextColor = PureMist,
                                unfocusedTextColor = PureMist,
                                focusedLabelColor = SoftLavender,
                                unfocusedLabelColor = SilverHaze,
                                cursorColor = SoftLavender,
                                focusedContainerColor = CharcoalElevated.copy(alpha = 0.5f),
                                unfocusedContainerColor = CharcoalElevated.copy(alpha = 0.35f),
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("extract_password_input"),
                        )
                        Spacer(Modifier.height(12.dp))
                        BalamPrimaryButton(
                            text = "Verificar y desbloquear",
                            icon = Icons.Rounded.LockOpen,
                            enabled = !uiState.isProcessing && uiState.passwordInput.isNotEmpty(),
                            testTag = "extract_unlock_button",
                            onClick = onUnlock,
                        )
                    }
                }
            }

            is ExtractContainerState.UnlockedReady -> {
                val totalCount = container.entries.size
                val selectedCount = container.selectedIndices.size
                val isSingleFile = totalCount == 1

                item {
                    BalamGlassCard(highlighted = true, contentPadding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = IntegrityTeal)
                                Text(
                                    "$totalCount archivo(s) encontrados",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PureMist,
                                )
                            }
                            TechBadge("${container.header.lsbDepth} LSB")
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (container.header.isEncrypted) {
                                TechBadge("AES-256-GCM", tint = IntegrityTeal, background = IntegrityTealDark)
                            }
                            if (container.header.isCompressed) {
                                TechBadge("Deflate")
                            }
                            TechBadge(
                                text = "$selectedCount de $totalCount seleccionado(s)",
                                tint = if (selectedCount > 0 || isSingleFile) SoftLavender else WarningAmber,
                            )
                        }
                        if (!isSingleFile) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = { onSelectAll(true) },
                                    modifier = Modifier.testTag("extract_select_all_button"),
                                ) {
                                    Text("Seleccionar todos", color = SoftLavender)
                                }
                                TextButton(
                                    onClick = { onSelectAll(false) },
                                    modifier = Modifier.testTag("extract_deselect_all_button"),
                                ) {
                                    Text("Deseleccionar todos", color = SilverHaze)
                                }
                            }
                        }
                    }
                }

                items(container.entries, key = { it.index }) { entry ->
                    val checked = entry.index in container.selectedIndices
                    val category = EntryPreviewLoader.classifyExtension(entry.extension)
                    val thumbnail = thumbnails[entry.index]
                    ExtractPreviewRow(
                        entry = entry,
                        category = category,
                        thumbnail = thumbnail,
                        showCheckbox = !isSingleFile,
                        checked = checked,
                        onToggle = { onToggleEntry(entry.index) },
                        onPreviewClick = {
                            if (category == HiddenFileCategory.IMAGE) {
                                onOpenImagePreview(entry)
                            }
                        },
                    )
                }

                // Flexible Extraction Actions
                item {
                    if (isSingleFile) {
                        BalamPrimaryButton(
                            text = "Extraer archivo",
                            icon = Icons.Rounded.Download,
                            enabled = !uiState.isProcessing,
                            testTag = "extract_single_button",
                            onClick = {
                                pendingExtractOnlySelected = false
                                pickDestFolderLauncher.launch(null)
                            },
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (selectedCount == 0) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(WarningAmber.copy(alpha = 0.14f))
                                        .border(1.dp, WarningAmber.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = WarningAmber,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Selecciona al menos un archivo para poder extraer.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PureMist,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                BalamSecondaryButton(
                                    text = if (selectedCount > 0) {
                                        "Extraer seleccionados ($selectedCount)"
                                    } else {
                                        "Extraer seleccionados"
                                    },
                                    icon = Icons.Rounded.CheckCircle,
                                    enabled = !uiState.isProcessing && selectedCount > 0,
                                    testTag = "extract_selected_button",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        pendingExtractOnlySelected = true
                                        pickDestFolderLauncher.launch(null)
                                    },
                                )
                                BalamPrimaryButton(
                                    text = "Extraer todos",
                                    icon = Icons.Rounded.FolderOpen,
                                    enabled = !uiState.isProcessing,
                                    testTag = "extract_all_button",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        pendingExtractOnlySelected = false
                                        pickDestFolderLauncher.launch(null)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // SHA-256 Integrity Report
        if (uiState.extractionResults.isNotEmpty()) {
            item {
                BalamGlassCard(highlighted = true) {
                    Text(
                        "Verificación de integridad SHA-256",
                        style = MaterialTheme.typography.titleMedium,
                        color = IntegrityTeal,
                    )
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = CharcoalBorder)
                    Spacer(Modifier.height(6.dp))
                    uiState.extractionResults.forEach { res ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (res.verified) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (res.verified) IntegrityTeal else ErrorCrimson,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    res.entry.relativePath,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureMist,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TechStatRow(
                                    label = if (res.verified) "Idéntico (SHA-256 OK)" else "Hash diferente",
                                    value = FormatUtils.shortHash(res.actualSha256Hex, 12),
                                    valueColor = if (res.verified) IntegrityTeal else ErrorCrimson,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-screen zoomable real image preview modal
    fullPreview?.let { (entry, bitmap) ->
        ImageZoomPreviewDialog(
            entry = entry,
            bitmap = bitmap,
            onDismiss = onCloseImagePreview,
        )
    }
}

@Composable
private fun ExtractPreviewRow(
    entry: HiddenFileEntry,
    category: HiddenFileCategory,
    thumbnail: Bitmap?,
    showCheckbox: Boolean,
    checked: Boolean,
    onToggle: () -> Unit,
    onPreviewClick: () -> Unit,
) {
    val isImage = category == HiddenFileCategory.IMAGE
    val isVideo = category == HiddenFileCategory.VIDEO
    val iconSpec = fileCategoryIcon(category)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CharcoalElevated.copy(alpha = if (checked || !showCheckbox) 0.92f else 0.56f),
        border = BorderStroke(
            1.dp,
            if (checked || !showCheckbox) ElectricViolet.copy(alpha = 0.65f) else CharcoalBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = showCheckbox, onClick = onToggle)
            .testTag("extract_entry_${entry.index}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showCheckbox) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { onToggle() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = ElectricViolet,
                        uncheckedColor = SilverHaze,
                        checkmarkColor = PureMist,
                    ),
                    modifier = Modifier.testTag("extract_checkbox_${entry.index}"),
                )
            } else {
                Spacer(Modifier.width(6.dp))
            }

            // Compact 52dp real thumbnail or format-specific icon badge
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (thumbnail != null) ObsidianVoid else IrisTint)
                    .border(
                        1.dp,
                        if (isImage && thumbnail != null) IntegrityTeal.copy(alpha = 0.55f) else CharcoalBorder,
                        RoundedCornerShape(12.dp),
                    )
                    .clickable(enabled = isImage && thumbnail != null, onClick = onPreviewClick)
                    .testTag("extract_preview_thumb_${entry.index}"),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = "Vista previa de ${entry.displayName}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isVideo) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(ObsidianVoid.copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = IntegrityTeal,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else if (isImage) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(ObsidianVoid.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ZoomIn,
                                contentDescription = "Ampliar imagen",
                                tint = PureMist,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = iconSpec.first,
                        contentDescription = category.label,
                        tint = iconSpec.second,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = PureMist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.folderPath.isNotEmpty()) {
                    Text(
                        text = entry.folderPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftLavender,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${category.label} · ${FormatUtils.formatBytes(entry.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverHaze,
                    maxLines = 1,
                )
                Text(
                    text = "SHA-256 ${FormatUtils.shortHash(entry.sha256Hex, 10)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = IntegrityTeal.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            }

            if (entry.extension.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                TechBadge(
                    text = entry.extension.uppercase(),
                    tint = if (isImage || isVideo) IntegrityTeal else SoftLavender,
                    background = if (isImage || isVideo) IntegrityTealDark else IrisTint.copy(alpha = 0.7f),
                )
            }
            Spacer(Modifier.width(4.dp))
        }
    }
}

private fun fileCategoryIcon(category: HiddenFileCategory): Pair<ImageVector, Color> = when (category) {
    HiddenFileCategory.IMAGE -> Icons.Rounded.Image to IntegrityTeal
    HiddenFileCategory.VIDEO -> Icons.Rounded.VideoFile to IntegrityTeal
    HiddenFileCategory.PDF -> Icons.Rounded.PictureAsPdf to ErrorCrimson
    HiddenFileCategory.TEXT -> Icons.Rounded.TextSnippet to SoftLavender
    HiddenFileCategory.WORD -> Icons.Rounded.Description to SoftLavender
    HiddenFileCategory.EXCEL -> Icons.Rounded.TableChart to IntegrityTeal
    HiddenFileCategory.ARCHIVE -> Icons.Rounded.FolderZip to WarningAmber
    HiddenFileCategory.AUDIO -> Icons.Rounded.AudioFile to ElectricViolet
    HiddenFileCategory.APK -> Icons.Rounded.Android to IntegrityTeal
    HiddenFileCategory.OTHER -> Icons.Rounded.InsertDriveFile to SilverHaze
}

@Composable
private fun ImageZoomPreviewDialog(
    entry: HiddenFileEntry,
    bitmap: Bitmap,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianVoid.copy(alpha = 0.96f))
                .padding(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale > 1f) offset + pan else Offset.Zero
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Imagen ampliada: ${entry.displayName}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }

            // Header bar with metadata + close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CharcoalElevated.copy(alpha = 0.85f))
                    .border(1.dp, CharcoalBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = PureMist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${entry.extension.uppercase()} · ${FormatUtils.formatBytes(entry.sizeBytes)} · Doble toque para zoom",
                        style = MaterialTheme.typography.labelSmall,
                        color = SilverHaze,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_image_preview_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar vista previa",
                        tint = PureMist,
                    )
                }
            }
        }
    }
}
