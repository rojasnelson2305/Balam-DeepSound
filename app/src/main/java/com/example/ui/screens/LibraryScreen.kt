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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.util.FormatUtils
import com.example.data.db.OperationTypes
import com.example.data.db.ProcessedWavEntity
import com.example.ui.components.BalamEmptyState
import com.example.ui.components.BalamGlassCard
import com.example.ui.components.BalamOptionPill
import com.example.ui.components.BalamSectionHeader
import com.example.ui.components.MessageBanner
import com.example.ui.components.TechBadge
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IntegrityTeal
import com.example.ui.theme.IntegrityTealDark
import com.example.ui.theme.PureMist
import com.example.ui.theme.SilverHaze
import com.example.ui.theme.SoftLavender
import java.io.File

private enum class LibraryFilter(val label: String) {
    ALL("Todos"),
    HIDDEN("Ocultos"),
    CONVERTED("Convertidos"),
    ENCRYPTED("Cifrados"),
}

@Composable
fun LibraryScreen(
    items: List<ProcessedWavEntity>,
    message: String?,
    onPlay: (ProcessedWavEntity) -> Unit,
    onShare: (ProcessedWavEntity) -> Unit,
    onExport: (ProcessedWavEntity, android.net.Uri) -> Unit,
    onDelete: (ProcessedWavEntity) -> Unit,
    onSendToHide: (File, String) -> Unit,
    onSendToExtract: (File, String) -> Unit,
    onDismissMessage: () -> Unit,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier,
) {
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var pendingDelete by remember { mutableStateOf<ProcessedWavEntity?>(null) }
    var pendingExport by remember { mutableStateOf<ProcessedWavEntity?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav"),
    ) { uri ->
        val item = pendingExport
        pendingExport = null
        if (uri != null && item != null) {
            onExport(item, uri)
        }
    }

    val filtered = remember(items, filter) {
        when (filter) {
            LibraryFilter.ALL -> items
            LibraryFilter.HIDDEN -> items.filter { it.operationType == OperationTypes.HIDDEN }
            LibraryFilter.CONVERTED -> items.filter { it.operationType == OperationTypes.CONVERTED }
            LibraryFilter.ENCRYPTED -> items.filter { it.isEncrypted }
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
                title = "Mis archivos WAV",
                subtitle = "${items.size} archivo(s) almacenados localmente en tu biblioteca.",
            )
        }

        if (message != null) {
            item {
                MessageBanner(text = message, isError = false, onDismiss = onDismissMessage)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibraryFilter.entries.forEach { f ->
                    BalamOptionPill(
                        label = f.label,
                        selected = filter == f,
                        testTag = "library_filter_${f.name.lowercase()}",
                        modifier = Modifier.weight(1f),
                        onClick = { filter = f },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                BalamEmptyState(
                    icon = Icons.Rounded.FolderZip,
                    title = "Biblioteca vacía",
                    subtitle = if (items.isEmpty()) {
                        "Las canciones que conviertas o proceses aparecerán aquí para reproducirlas, compararlas, compartirlas o exportarlas."
                    } else {
                        "Ningún archivo coincide con el filtro seleccionado."
                    },
                )
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                LibraryItemCard(
                    item = item,
                    onPlay = { onPlay(item) },
                    onShare = { onShare(item) },
                    onExport = {
                        pendingExport = item
                        exportLauncher.launch(item.fileName)
                    },
                    onDelete = { pendingDelete = item },
                    onSendToHide = {
                        val f = File(item.localFilePath)
                        if (f.exists()) onSendToHide(f, item.fileName)
                    },
                    onSendToExtract = {
                        val f = File(item.localFilePath)
                        if (f.exists()) onSendToExtract(f, item.fileName)
                    },
                )
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = CharcoalElevated,
            titleContentColor = PureMist,
            textContentColor = SilverHaze,
            title = { Text("Eliminar archivo") },
            text = { Text("¿Seguro que deseas eliminar '${item.fileName}' de Mis Archivos y borrar la copia local interna?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(item)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_button"),
                ) {
                    Text("Eliminar", color = ErrorCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancelar", color = SoftLavender)
                }
            },
        )
    }
}

@Composable
private fun LibraryItemCard(
    item: ProcessedWavEntity,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onSendToHide: () -> Unit,
    onSendToExtract: () -> Unit,
) {
    val isHidden = item.operationType == OperationTypes.HIDDEN
    val hasCompare = !item.originalComparePath.isNullOrBlank() && File(item.originalComparePath).exists()

    BalamGlassCard(highlighted = isHidden, contentPadding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (isHidden) Icons.Rounded.Lock else Icons.Rounded.SwapHoriz,
                contentDescription = null,
                tint = if (isHidden) SoftLavender else IntegrityTeal,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = PureMist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${FormatUtils.formatDateTime(item.createdAt)} · ${FormatUtils.formatBytes(item.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverHaze,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TechBadge("${FormatUtils.formatSampleRate(item.sampleRate)} · ${item.bitDepth}b")
            if (isHidden) {
                TechBadge("${item.hiddenFileCount} archivo(s)")
                TechBadge(
                    text = if (item.isEncrypted) "AES-256" else "Sin clave",
                    tint = if (item.isEncrypted) IntegrityTeal else SilverHaze,
                    background = if (item.isEncrypted) IntegrityTealDark else CharcoalBorder.copy(alpha = 0.5f),
                )
            } else {
                TechBadge("WAV PCM", tint = IntegrityTeal, background = IntegrityTealDark)
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = CharcoalBorder)
        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPlay, modifier = Modifier.testTag("lib_play_${item.id}")) {
                    Icon(
                        imageVector = if (hasCompare) Icons.Rounded.CompareArrows else Icons.Rounded.PlayArrow,
                        contentDescription = if (hasCompare) "Reproducir y comparar A/B" else "Reproducir",
                        tint = SoftLavender,
                    )
                }
                IconButton(
                    onClick = if (isHidden) onSendToExtract else onSendToHide,
                    modifier = Modifier.testTag("lib_action_${item.id}"),
                ) {
                    Icon(
                        imageVector = if (isHidden) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = if (isHidden) "Enviar a extraer" else "Enviar a ocultar",
                        tint = IntegrityTeal,
                    )
                }
                IconButton(onClick = onExport, modifier = Modifier.testTag("lib_export_${item.id}")) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Exportar WAV",
                        tint = SilverHaze,
                    )
                }
                IconButton(onClick = onShare, modifier = Modifier.testTag("lib_share_${item.id}")) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Compartir WAV",
                        tint = SilverHaze,
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.testTag("lib_delete_${item.id}")) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Eliminar",
                    tint = ErrorCrimson.copy(alpha = 0.85f),
                )
            }
        }
    }
}
