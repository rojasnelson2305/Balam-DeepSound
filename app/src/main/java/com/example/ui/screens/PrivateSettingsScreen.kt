package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.BalamGlassCard
import com.example.ui.components.BalamSecondaryButton
import com.example.ui.components.TechBadge
import com.example.ui.state.AppTab
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalGlass
import com.example.ui.theme.DeepAmethyst
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.IntegrityTeal
import com.example.ui.theme.IntegrityTealDark
import com.example.ui.theme.PureMist
import com.example.ui.theme.SilverHaze
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.VioletBorderGlow

/**
 * Private Settings Hub reached via the discrete 3-second long-press on the app title.
 * Links directly to the existing Convert, Hide, Extract, and Processed Files modules.
 */
@Composable
fun PrivateSettingsScreen(
    processedCount: Int,
    onNavigateModule: (AppTab) -> Unit,
    onExitToPlayer: () -> Unit,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("private_settings_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            BalamGlassCard(highlighted = true, contentPadding = 18.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TechBadge(
                        text = "Modo privado · 100% local",
                        icon = Icons.Rounded.Shield,
                        tint = IntegrityTeal,
                        background = IntegrityTealDark,
                    )
                    TechBadge(text = "$processedCount archivo(s)")
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Ajustes privados",
                    style = MaterialTheme.typography.headlineMedium,
                    color = PureMist,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Accede a las herramientas de procesamiento local. Al cerrar la aplicación se abrirá nuevamente el reproductor convencional.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverHaze,
                )
            }
        }

        item {
            PrivateModuleCard(
                title = "Ocultar archivos",
                subtitle = "Inserta imágenes, documentos o carpetas dentro de canciones WAV PCM con cifrado opcional AES-256-GCM.",
                icon = Icons.Rounded.Lock,
                accent = ElectricViolet,
                highlight = true,
                testTag = "private_open_hide",
                onClick = { onNavigateModule(AppTab.HIDE) },
            )
        }

        item {
            PrivateModuleCard(
                title = "Extraer archivos",
                subtitle = "Detecta contenedores, visualiza miniaturas reales, elige archivos individuales y verifica integridad SHA-256.",
                icon = Icons.Rounded.LockOpen,
                accent = IntegrityTeal,
                highlight = false,
                testTag = "private_open_extract",
                onClick = { onNavigateModule(AppTab.EXTRACT) },
            )
        }

        item {
            PrivateModuleCard(
                title = "Convertir audio",
                subtitle = "Convierte MP3, FLAC, M4A, AAC, OGG u OPUS a WAV PCM sin compresión (44.1/48 kHz, 16/24 bits).",
                icon = Icons.Rounded.SwapHoriz,
                accent = SoftLavender,
                highlight = false,
                testTag = "private_open_convert",
                onClick = { onNavigateModule(AppTab.CONVERT) },
            )
        }

        item {
            PrivateModuleCard(
                title = "Archivos procesados",
                subtitle = "Consulta tu biblioteca local, compara audio original y procesado, comparte, exporta o elimina registros.",
                icon = Icons.Rounded.FolderZip,
                accent = SoftLavender,
                highlight = false,
                testTag = "private_open_files",
                onClick = { onNavigateModule(AppTab.FILES) },
            )
        }

        item {
            Spacer(Modifier.height(6.dp))
            BalamSecondaryButton(
                text = "Volver al reproductor",
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                testTag = "private_exit_to_player_button",
                modifier = Modifier.fillMaxWidth(),
                onClick = onExitToPlayer,
            )
        }
    }
}

@Composable
private fun PrivateModuleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    highlight: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (highlight) DeepAmethyst.copy(alpha = 0.25f) else CharcoalGlass,
        border = BorderStroke(1.dp, if (highlight) VioletBorderGlow else CharcoalBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = PureMist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverHaze,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
