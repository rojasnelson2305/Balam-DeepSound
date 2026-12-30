package com.example.music.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.util.FormatUtils
import com.example.music.data.AlbumArtLoader
import com.example.music.data.MusicTrackEntity
import com.example.music.data.VisualizerStyle
import com.example.music.service.AudioEffectsState
import com.example.music.theme.colorToHex
import com.example.music.theme.hsvToColorArgb
import com.example.music.viewmodel.FolderOmitStats
import com.example.music.viewmodel.PlaylistWithItems
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AlbumArtView(
    trackUri: String?,
    albumId: Long = 0L,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    iconSize: Dp = 32.dp,
    isPlaying: Boolean = false,
) {
    val context = LocalContext.current
    val cacheKey = remember(trackUri, albumId) {
        if (albumId > 0L) "album:$albumId" else "uri:${trackUri.orEmpty()}"
    }
    var bitmap by remember(cacheKey) { mutableStateOf<Bitmap?>(AlbumArtLoader.getCached(cacheKey)) }

    LaunchedEffect(cacheKey, trackUri, albumId) {
        if (!trackUri.isNullOrBlank() && bitmap == null) {
            bitmap = AlbumArtLoader.loadAlbumArt(context, trackUri, albumId)
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    val border = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.28f),
                        container,
                        primary.copy(alpha = 0.14f),
                    ),
                ),
            )
            .border(1.dp, border, RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension * 0.36f
                drawCircle(
                    color = primary.copy(alpha = 0.12f),
                    radius = r * 1.25f,
                    center = c,
                )
                drawCircle(
                    color = primary.copy(alpha = 0.22f),
                    radius = r,
                    center = c,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Equalizer else Icons.Rounded.MusicNote,
                contentDescription = contentDescription,
                tint = primary,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
fun AudioVisualizerView(
    style: VisualizerStyle,
    effectsState: AudioEffectsState,
    isPlaying: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val bars = effectsState.spectrumBars
    val wave = effectsState.waveformSamples

    val hasLiveData = enabled && isPlaying && (bars.isNotEmpty() || wave.isNotEmpty())

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
        ) {
            val w = size.width
            val h = size.height
            val midY = h / 2f

            if (!hasLiveData) {
                drawLine(
                    color = trackColor,
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                return@Canvas
            }

            when (style) {
                VisualizerStyle.SPECTRUM_BARS -> {
                    val data = if (bars.isNotEmpty()) bars else wave.map { kotlin.math.abs(it) }
                    val count = data.size.coerceAtLeast(1)
                    val gap = 4.dp.toPx()
                    val barW = ((w - gap * (count - 1)) / count).coerceAtLeast(2f)
                    data.forEachIndexed { idx, value ->
                        val v = value.coerceIn(0.05f, 1f)
                        val barH = (v * h * 0.9f).coerceAtLeast(4.dp.toPx())
                        val x = idx * (barW + gap)
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(primary, secondary.copy(alpha = 0.65f)),
                            ),
                            topLeft = Offset(x, h - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                        )
                    }
                }

                VisualizerStyle.WAVEFORM -> {
                    val data = if (wave.isNotEmpty()) wave else bars.mapIndexed { i, v -> if (i % 2 == 0) v else -v }
                    if (data.size >= 2) {
                        val path = Path()
                        val stepX = w / (data.size - 1).coerceAtLeast(1)
                        data.forEachIndexed { idx, sample ->
                            val x = idx * stepX
                            val y = midY + sample.coerceIn(-1f, 1f) * (h * 0.44f)
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = primary,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }

                VisualizerStyle.CIRCULAR -> {
                    val data = if (bars.isNotEmpty()) bars else wave.map { kotlin.math.abs(it) }
                    val center = Offset(w / 2f, h / 2f)
                    val baseR = (h * 0.28f).coerceAtLeast(10f)
                    val maxExtra = h * 0.2f
                    drawCircle(
                        color = primary.copy(alpha = 0.22f),
                        radius = baseR,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    val count = data.size.coerceAtLeast(1)
                    data.forEachIndexed { idx, v ->
                        val angle = (idx.toFloat() / count) * 2.0 * PI
                        val len = v.coerceIn(0.08f, 1f) * maxExtra
                        val x1 = center.x + (baseR * cos(angle)).toFloat()
                        val y1 = center.y + (baseR * sin(angle)).toFloat()
                        val x2 = center.x + ((baseR + len) * cos(angle)).toFloat()
                        val y2 = center.y + ((baseR + len) * sin(angle)).toFloat()
                        drawLine(
                            color = primary,
                            start = Offset(x1, y1),
                            end = Offset(x2, y2),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }

                VisualizerStyle.FREQUENCY_LINES -> {
                    val data = if (bars.isNotEmpty()) bars else wave.map { kotlin.math.abs(it) }
                    val count = data.size.coerceAtLeast(1)
                    val stepX = w / count.coerceAtLeast(1)
                    data.forEachIndexed { idx, v ->
                        val halfH = (v.coerceIn(0.06f, 1f) * h * 0.45f).coerceAtLeast(3.dp.toPx())
                        val x = idx * stepX + stepX / 2f
                        drawLine(
                            brush = Brush.verticalGradient(
                                colors = listOf(secondary, primary, secondary),
                            ),
                            start = Offset(x, midY - halfH),
                            end = Offset(x, midY + halfH),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }

        val hint = if (enabled && !hasLiveData) effectsState.visualizerStatusMessage else null
        if (!hint.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MusicTrackRow(
    track: MusicTrackEntity,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onOpenSourceFolder: (() -> Unit)? = null,
    onHideFromPlayer: (() -> Unit)? = null,
    onOmitFolder: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val hasContextMenu = onHideFromPlayer != null || onAddToPlaylist != null ||
        onOpenSourceFolder != null || onOmitFolder != null
    val bgColor = if (isCurrent) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (hasContextMenu) {
                    { menuExpanded = true }
                } else null,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArtView(
            trackUri = track.contentUri,
            albumId = track.albumId,
            contentDescription = "Carátula de ${track.title}",
            isPlaying = isCurrent && isPlaying,
            cornerRadius = 10.dp,
            iconSize = 22.dp,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${track.artist} · ${track.format} · ${FormatUtils.formatDurationMs(track.durationMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos",
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (hasContextMenu) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("track_options_${track.mediaId}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Opciones de ${track.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Reproducir") },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos") },
                        leadingIcon = {
                            Icon(
                                if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleFavorite()
                        },
                    )
                    if (onAddToPlaylist != null) {
                        DropdownMenuItem(
                            text = { Text("Agregar a lista") },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onAddToPlaylist()
                            },
                        )
                    }
                    if (onOpenSourceFolder != null) {
                        DropdownMenuItem(
                            text = { Text("Abrir carpeta de origen") },
                            leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenSourceFolder()
                            },
                            modifier = Modifier.testTag("open_folder_option_${track.mediaId}"),
                        )
                    }
                    if (onHideFromPlayer != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DropdownMenuItem(
                            text = { Text("Omitir canción") },
                            leadingIcon = { Icon(Icons.Rounded.DoNotDisturbOn, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onHideFromPlayer()
                            },
                            modifier = Modifier.testTag("omit_track_option_${track.mediaId}"),
                        )
                    }
                    if (onOmitFolder != null) {
                        DropdownMenuItem(
                            text = { Text("Omitir carpeta completa") },
                            leadingIcon = { Icon(Icons.Rounded.FolderOff, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOmitFolder()
                            },
                            modifier = Modifier.testTag("omit_folder_option_${track.mediaId}"),
                        )
                    }
                }
            }
        }
        if (trailingContent != null) {
            trailingContent()
        }
    }
}

@Composable
fun OmitFolderConfirmDialog(
    stats: FolderOmitStats,
    onConfirm: (includeSubfolders: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var includeSubfolders by remember(stats.folderPath) { mutableStateOf(stats.subfolderCount > 0) }
    val countToOmit = if (includeSubfolders) stats.totalWithSubfolders else stats.directCount

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.FolderOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text("¿Quieres omitir toda esta carpeta del reproductor?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stats.folderName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    text = stats.folderPath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "$countToOmit archivos de audio se omitirán del reproductor.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { includeSubfolders = !includeSubfolders }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = includeSubfolders,
                        onCheckedChange = { includeSubfolders = it },
                        modifier = Modifier.testTag("omit_include_subfolders_checkbox"),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Incluir también sus subcarpetas",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        )
                        if (stats.subfolderCount > 0) {
                            Text(
                                text = "+${stats.subfolderCount} audios en subcarpetas",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    text = "Los archivos originales no se eliminarán ni moverán de tu teléfono.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(includeSubfolders) },
                modifier = Modifier.testTag("confirm_omit_folder_button"),
            ) {
                Text("Omitir carpeta")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<PlaylistWithItems>,
    trackTitle: String,
    onSelectPlaylist: (Long) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Añadir a lista",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = trackTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (playlists.isEmpty() || showCreate) {
                    androidx.compose.material3.OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Nombre de la nueva lista") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height((playlists.size * 56).coerceAtMost(240).dp),
                    ) {
                        items(playlists, key = { it.playlist.id }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelectPlaylist(pl.playlist.id)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.playlist.name,
                                        style = MaterialTheme.typography.bodyLarge,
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
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    TextButton(
                        onClick = { showCreate = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Crear nueva lista")
                    }
                }
            }
        },
        confirmButton = {
            if (playlists.isEmpty() || showCreate) {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onCreateAndAdd(newName.trim())
                            onDismiss()
                        }
                    },
                    enabled = newName.isNotBlank(),
                ) {
                    Text("Crear y añadir")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
    )
}

@Composable
fun CustomColorPickerDialog(
    initialColorArgb: Int,
    onConfirm: (Int) -> Unit,
    onResetPreset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val initHsv = remember(initialColorArgb) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialColorArgb, it) }
    }
    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1].coerceAtLeast(0.25f)) }
    var value by remember { mutableFloatStateOf(initHsv[2].coerceAtLeast(0.35f)) }
    val selectedArgb = hsvToColorArgb(hue, sat, value)
    val selectedColor = Color(selectedArgb)

    val quickSwatches = listOf(
        Color(0xFF8B5CF6),
        Color(0xFF3B82F6),
        Color(0xFF10B981),
        Color(0xFFEF4444),
        Color(0xFFF59E0B),
        Color(0xFFEC4899),
        Color(0xFF06B6D4),
        Color(0xFFE4E4E7),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Color principal personalizado") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(selectedColor)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
                    )
                    Column {
                        Text(
                            text = colorToHex(selectedArgb),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Solo cambia el reproductor musical",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    quickSwatches.take(6).forEach { swatch ->
                        Surface(
                            onClick = {
                                val arr = FloatArray(3)
                                android.graphics.Color.colorToHSV(swatch.toArgb(), arr)
                                hue = arr[0]
                                sat = arr[1].coerceAtLeast(0.2f)
                                value = arr[2].coerceAtLeast(0.35f)
                            },
                            shape = CircleShape,
                            color = swatch,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(32.dp),
                        ) {}
                    }
                }

                Column {
                    Text("Tono (${hue.toInt()}°)", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = hue,
                        onValueChange = { hue = it },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = selectedColor,
                            activeTrackColor = selectedColor,
                        ),
                    )
                    Text("Saturación (${(sat * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = sat,
                        onValueChange = { sat = it },
                        valueRange = 0.05f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = selectedColor,
                            activeTrackColor = selectedColor,
                        ),
                    )
                    Text("Brillo (${(value * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = value,
                        onValueChange = { value = it },
                        valueRange = 0.25f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = selectedColor,
                            activeTrackColor = selectedColor,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(selectedArgb)
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_custom_color_button"),
            ) {
                Text("Aplicar")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onResetPreset()
                        onDismiss()
                    },
                ) {
                    Text("Predeterminado")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
            }
        },
    )
}
