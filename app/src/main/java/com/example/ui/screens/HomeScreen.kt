package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.util.FormatUtils
import com.example.data.db.OperationTypes
import com.example.data.db.ProcessedWavEntity
import com.example.ui.components.BalamEmptyState
import com.example.ui.components.BalamGlassCard
import com.example.ui.components.BalamSectionHeader
import com.example.ui.components.TechBadge
import com.example.ui.state.AppTab
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalGlass
import com.example.ui.theme.DeepAmethyst
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.IntegrityTeal
import com.example.ui.theme.IntegrityTealDark
import com.example.ui.theme.IrisTint
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PureMist
import com.example.ui.theme.SilverHaze
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.VioletBorderGlow

@Composable
fun HomeScreen(
    recentItems: List<ProcessedWavEntity>,
    onNavigate: (AppTab) -> Unit,
    onPlayItem: (ProcessedWavEntity) -> Unit,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Atmospheric Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(24.dp))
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
                                    ObsidianVoid.copy(alpha = 0.2f),
                                    ObsidianVoid.copy(alpha = 0.72f),
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TechBadge(
                            text = stringResource(R.string.badge_local_only),
                            icon = Icons.Rounded.Shield,
                            tint = IntegrityTeal,
                            background = IntegrityTealDark.copy(alpha = 0.85f),
                        )
                        Image(
                            painter = painterResource(id = R.drawable.ic_balam_emblem),
                            contentDescription = stringResource(R.string.cd_app_emblem),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = PureMist,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SoftLavender,
                        )
                    }
                }
            }
        }

        // Four Main Actions (2x2 Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PrimaryActionTile(
                        title = stringResource(R.string.action_convert_title),
                        subtitle = stringResource(R.string.action_convert_subtitle),
                        icon = Icons.Rounded.SwapHoriz,
                        accent = SoftLavender,
                        highlightBorder = false,
                        testTag = "home_action_convert",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppTab.CONVERT) },
                    )
                    PrimaryActionTile(
                        title = stringResource(R.string.action_hide_title),
                        subtitle = stringResource(R.string.action_hide_subtitle),
                        icon = Icons.Rounded.Lock,
                        accent = ElectricViolet,
                        highlightBorder = true,
                        testTag = "home_action_hide",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppTab.HIDE) },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PrimaryActionTile(
                        title = stringResource(R.string.action_extract_title),
                        subtitle = stringResource(R.string.action_extract_subtitle),
                        icon = Icons.Rounded.LockOpen,
                        accent = IntegrityTeal,
                        highlightBorder = false,
                        testTag = "home_action_extract",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppTab.EXTRACT) },
                    )
                    PrimaryActionTile(
                        title = stringResource(R.string.action_files_title),
                        subtitle = stringResource(R.string.action_files_subtitle),
                        icon = Icons.Rounded.FolderZip,
                        accent = SoftLavender,
                        highlightBorder = false,
                        testTag = "home_action_files",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppTab.FILES) },
                    )
                }
            }
        }

        // Security architecture quick line
        item {
            BalamGlassCard(contentPadding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TechBadge(text = "WAV PCM 16/24b", icon = Icons.Rounded.GraphicEq)
                    TechBadge(text = "LSB 1–4 bits")
                    TechBadge(
                        text = "AES-256-GCM",
                        tint = IntegrityTeal,
                        background = IntegrityTealDark.copy(alpha = 0.7f),
                    )
                }
            }
        }

        // Recent Activity
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BalamSectionHeader(
                    title = stringResource(R.string.section_recent_activity),
                    modifier = Modifier.weight(1f),
                )
                if (recentItems.isNotEmpty()) {
                    Text(
                        text = "Ver todo",
                        style = MaterialTheme.typography.labelLarge,
                        color = SoftLavender,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onNavigate(AppTab.FILES) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }

        if (recentItems.isEmpty()) {
            item {
                BalamEmptyState(
                    icon = Icons.Rounded.AudioFile,
                    title = stringResource(R.string.empty_recent_title),
                    subtitle = stringResource(R.string.empty_recent_subtitle),
                )
            }
        } else {
            items(recentItems, key = { it.id }) { item ->
                RecentActivityRow(
                    item = item,
                    onPlay = { onPlayItem(item) },
                    onOpenLibrary = { onNavigate(AppTab.FILES) },
                )
            }
        }
    }
}

@Composable
private fun PrimaryActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    highlightBorder: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (highlightBorder) DeepAmethyst.copy(alpha = 0.28f) else CharcoalGlass,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlightBorder) VioletBorderGlow else CharcoalBorder,
        ),
        modifier = modifier
            .height(150.dp)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = PureMist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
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

@Composable
private fun RecentActivityRow(
    item: ProcessedWavEntity,
    onPlay: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    val isHidden = item.operationType == OperationTypes.HIDDEN
    BalamGlassCard(
        modifier = Modifier.clickable(onClick = onOpenLibrary),
        contentPadding = 12.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (isHidden) IrisTint else CharcoalBorder.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isHidden) Icons.Rounded.Lock else Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = if (isHidden) ElectricViolet else SoftLavender,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = PureMist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                val meta = if (isHidden) {
                    val enc = if (item.isEncrypted) "AES-256" else "Sin clave"
                    "${item.hiddenFileCount} archivo(s) · $enc · ${FormatUtils.formatBytes(item.fileSizeBytes)}"
                } else {
                    "WAV ${FormatUtils.formatSampleRate(item.sampleRate)} · ${item.bitDepth}b · ${FormatUtils.formatBytes(item.fileSizeBytes)}"
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverHaze,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onPlay) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.cd_play),
                    tint = SoftLavender,
                )
            }
        }
    }
}
