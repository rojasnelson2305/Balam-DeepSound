package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.audio.AudioPlayerManager
import com.example.core.storage.SafFileHelper
import com.example.core.wav.WavFileEngine
import com.example.core.wav.WavInfo
import com.example.data.db.BalamDatabase
import com.example.data.db.ProcessedWavEntity
import com.example.data.db.WavHistoryRepository
import com.example.ui.components.AudioPlayerDetailSheet
import com.example.ui.components.MiniAudioPlayerBar
import com.example.music.theme.MusicPlayerTheme
import com.example.music.ui.BalamSplashScreen
import com.example.music.ui.MusicPlayerShell
import com.example.music.viewmodel.MusicPlayerViewModel
import com.example.ui.screens.ConvertScreen
import com.example.ui.screens.ExtractScreen
import com.example.ui.screens.HideScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PrivateSettingsScreen
import com.example.ui.state.AppTab
import com.example.ui.theme.BalamDeepSoundTheme
import com.example.ui.theme.CharcoalBase
import com.example.ui.theme.IrisTint
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PureMist
import com.example.ui.theme.SoftLavender
import com.example.ui.viewmodel.ConvertViewModel
import com.example.ui.viewmodel.ExtractViewModel
import com.example.ui.viewmodel.HideViewModel
import com.example.ui.viewmodel.LibraryViewModel
import java.io.File

private data class NavItemSpec(
    val tab: AppTab,
    val label: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
)

private val privateNavItems = listOf(
    NavItemSpec(AppTab.PRIVATE_SETTINGS, "Privado", Icons.Rounded.Shield, Icons.Outlined.Shield),
    NavItemSpec(AppTab.CONVERT, "Convertir", Icons.Rounded.SwapHoriz, Icons.Outlined.SwapHoriz),
    NavItemSpec(AppTab.HIDE, "Ocultar", Icons.Rounded.Lock, Icons.Outlined.Lock),
    NavItemSpec(AppTab.EXTRACT, "Extraer", Icons.Rounded.LockOpen, Icons.Outlined.LockOpen),
    NavItemSpec(AppTab.FILES, "Archivos", Icons.Rounded.FolderZip, Icons.Outlined.FolderZip),
)

@Composable
fun BalamApp(
    initialPrivateMode: Boolean = false,
    showSplashOnStart: Boolean = !initialPrivateMode,
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application

    val repository = remember {
        WavHistoryRepository(BalamDatabase.getInstance(application).processedWavDao())
    }
    val playerManager = remember { AudioPlayerManager(application) }
    DisposableEffect(Unit) {
        onDispose { playerManager.release() }
    }

    // ViewModels live at root scope so toggling Private Mode never interrupts ongoing operations or loses history.
    val convertVm: ConvertViewModel = viewModel(
        factory = simpleFactory { ConvertViewModel(application, repository) },
    )
    val hideVm: HideViewModel = viewModel(
        factory = simpleFactory { HideViewModel(application, repository) },
    )
    val extractVm: ExtractViewModel = viewModel(
        factory = simpleFactory { ExtractViewModel(application) },
    )
    val libraryVm: LibraryViewModel = viewModel(
        factory = simpleFactory { LibraryViewModel(application, repository) },
    )
    val musicPlayerVm: MusicPlayerViewModel = viewModel(
        factory = simpleFactory { MusicPlayerViewModel(application) },
    )

    val convertState by convertVm.uiState.collectAsStateWithLifecycle()
    val hideState by hideVm.uiState.collectAsStateWithLifecycle()
    val extractState by extractVm.uiState.collectAsStateWithLifecycle()
    val extractThumbnails by extractVm.thumbnails.collectAsStateWithLifecycle()
    val extractFullPreview by extractVm.fullPreview.collectAsStateWithLifecycle()
    val allLibraryItems by libraryVm.allItems.collectAsStateWithLifecycle()
    val libraryMessage by libraryVm.message.collectAsStateWithLifecycle()
    val playerState by playerManager.state.collectAsStateWithLifecycle()
    val musicSettings by musicPlayerVm.settings.collectAsStateWithLifecycle()
    val isMusicAppReady by musicPlayerVm.isInitialized.collectAsStateWithLifecycle()

    // Intentionally NOT rememberSaveable across cold starts: reopening the app always starts with splash -> music player.
    var isSplashActive by remember { mutableStateOf(showSplashOnStart) }
    var isPrivateMode by remember { mutableStateOf(initialPrivateMode) }
    var showPlayerSheet by remember { mutableStateOf(false) }
    var activePlayerWavInfo by remember { mutableStateOf<WavInfo?>(null) }

    fun playLocalFile(processed: File, title: String, compareOriginal: File? = null, openSheet: Boolean = false) {
        if (!processed.exists()) return
        activePlayerWavInfo = runCatching { WavFileEngine.parse(processed) }.getOrNull()
        playerManager.loadTrack(
            uri = Uri.fromFile(processed),
            title = title,
            compareOriginalUri = compareOriginal?.takeIf { it.exists() }?.let(Uri::fromFile),
            autoPlay = true,
        )
        if (openSheet) showPlayerSheet = true
    }

    fun playEntity(item: ProcessedWavEntity, openSheet: Boolean = true) {
        val file = File(item.localFilePath)
        val compare = item.originalComparePath?.let(::File)
        playLocalFile(file, item.fileName, compare, openSheet = openSheet)
    }

    fun playPublicUri(uri: Uri) {
        SafFileHelper.takePersistableReadPermission(application, uri)
        val title = SafFileHelper.queryDisplayName(application, uri)
        activePlayerWavInfo = null
        playerManager.loadTrack(uri = uri, title = title, autoPlay = true)
    }

    val ambientModifier = Modifier
        .fillMaxSize()
        .background(ObsidianVoid)
        .drawBehind {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x286D28D9), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                    radius = size.maxDimension * 0.55f,
                ),
                center = Offset(size.width * 0.85f, size.height * 0.08f),
                radius = size.maxDimension * 0.55f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x188B5CF6), Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height * 0.9f),
                    radius = size.maxDimension * 0.5f,
                ),
                center = Offset(size.width * 0.1f, size.height * 0.9f),
                radius = size.maxDimension * 0.5f,
            )
        }

    if (isSplashActive) {
        BalamSplashScreen(
            isAppReady = isMusicAppReady,
            onFinished = { isSplashActive = false },
        )
        return
    }

    if (!isPrivateMode) {
        MusicPlayerTheme(
            preset = musicSettings.themePreset,
            customPrimaryArgb = musicSettings.customAccentArgb,
        ) {
            MusicPlayerShell(
                viewModel = musicPlayerVm,
                onUnlockPrivateMode = { isPrivateMode = true },
            )
        }
    } else {
        BalamDeepSoundTheme {
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route ?: AppTab.PRIVATE_SETTINGS.route

        fun navigateTo(tab: AppTab) {
            navController.navigate(tab.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        // Pressing Back on Private Settings returns cleanly to the conventional player.
        BackHandler(enabled = currentRoute == AppTab.PRIVATE_SETTINGS.route) {
            isPrivateMode = false
        }

        BoxWithConstraints(modifier = ambientModifier) {
            val useRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(
                        containerColor = CharcoalBase.copy(alpha = 0.92f),
                        contentColor = PureMist,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                    ) {
                        Spacer(Modifier.weight(1f))
                        privateNavItems.forEach { spec ->
                            val selected = currentRoute == spec.tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(spec.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) spec.activeIcon else spec.inactiveIcon,
                                        contentDescription = spec.label,
                                    )
                                },
                                label = { Text(spec.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = SoftLavender,
                                    selectedTextColor = SoftLavender,
                                    indicatorColor = IrisTint,
                                    unselectedIconColor = MutedSlate,
                                    unselectedTextColor = MutedSlate,
                                ),
                                modifier = Modifier.testTag("nav_${spec.tab.route}"),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (useRail) Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                                    else Modifier,
                                ),
                        ) {
                            AnimatedVisibility(
                                visible = playerState.hasTrack,
                                enter = fadeIn(),
                                exit = fadeOut(),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MiniAudioPlayerBar(
                                        state = playerState,
                                        onTogglePlayPause = playerManager::togglePlayPause,
                                        onExpand = { showPlayerSheet = true },
                                        onClose = playerManager::stopAndClear,
                                        modifier = Modifier.widthIn(max = 680.dp),
                                    )
                                }
                            }

                            if (!useRail) {
                                NavigationBar(
                                    containerColor = CharcoalBase.copy(alpha = 0.96f),
                                    contentColor = PureMist,
                                    tonalElevation = 0.dp,
                                    windowInsets = WindowInsets.navigationBars,
                                ) {
                                    privateNavItems.forEach { spec ->
                                        val selected = currentRoute == spec.tab.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateTo(spec.tab) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) spec.activeIcon else spec.inactiveIcon,
                                                    contentDescription = spec.label,
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = spec.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = SoftLavender,
                                                selectedTextColor = PureMist,
                                                indicatorColor = IrisTint,
                                                unselectedIconColor = MutedSlate,
                                                unselectedTextColor = MutedSlate,
                                            ),
                                            modifier = Modifier.testTag("nav_${spec.tab.route}"),
                                        )
                                    }
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = innerPadding.calculateTopPadding()),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        val contentBottomPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
                        NavHost(
                            navController = navController,
                            startDestination = AppTab.PRIVATE_SETTINGS.route,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 760.dp),
                        ) {
                            composable(AppTab.PRIVATE_SETTINGS.route) {
                                PrivateSettingsScreen(
                                    processedCount = allLibraryItems.size,
                                    onNavigateModule = ::navigateTo,
                                    onExitToPlayer = { isPrivateMode = false },
                                    bottomContentPadding = contentBottomPadding,
                                )
                            }
                            composable(AppTab.CONVERT.route) {
                                ConvertScreen(
                                    uiState = convertState,
                                    onSelectSource = convertVm::onSourceSelected,
                                    onSampleRateChange = { sr -> convertVm.updateOptions { it.copy(targetSampleRate = sr) } },
                                    onBitDepthChange = { bd -> convertVm.updateOptions { it.copy(targetBitDepth = bd) } },
                                    onChannelsChange = { ch -> convertVm.updateOptions { it.copy(targetChannels = ch) } },
                                    onStartConversion = convertVm::startConversion,
                                    onCancelConversion = convertVm::cancelConversion,
                                    onExportWav = convertVm::exportResultToUri,
                                    onSendToHide = { wavFile, displayName ->
                                        hideVm.loadLocalCarrierWav(wavFile, displayName)
                                        navigateTo(AppTab.HIDE)
                                    },
                                    onPlayFile = { wavFile, name ->
                                        playLocalFile(wavFile, name, openSheet = true)
                                    },
                                    onDismissMessages = convertVm::clearMessages,
                                    suggestedFileName = convertVm.suggestedOutputFileName(),
                                    bottomContentPadding = contentBottomPadding,
                                )
                            }
                            composable(AppTab.HIDE.route) {
                                HideScreen(
                                    uiState = hideState,
                                    onSelectCarrier = hideVm::onCarrierUriSelected,
                                    onAddFiles = hideVm::onAddFiles,
                                    onAddFolder = hideVm::onAddFolder,
                                    onRemoveFile = hideVm::removeFile,
                                    onClearFiles = hideVm::clearSelectedFiles,
                                    onPasswordChange = hideVm::updatePassword,
                                    onPasswordConfirmChange = hideVm::updatePasswordConfirm,
                                    onToggleCompression = hideVm::toggleCompression,
                                    onSelectLsbDepth = hideVm::selectLsbDepth,
                                    onStartEmbed = hideVm::startEmbedding,
                                    onCancelEmbed = hideVm::cancelEmbedding,
                                    onExportWav = hideVm::exportResultToUri,
                                    onCompareAB = { processed, original, title ->
                                        playLocalFile(processed, title, original, openSheet = true)
                                    },
                                    onDismissMessages = hideVm::clearMessages,
                                    suggestedFileName = hideVm.suggestedOutputFileName(),
                                    bottomContentPadding = contentBottomPadding,
                                )
                            }
                            composable(AppTab.EXTRACT.route) {
                                ExtractScreen(
                                    uiState = extractState,
                                    thumbnails = extractThumbnails,
                                    fullPreview = extractFullPreview,
                                    onSelectWav = extractVm::onWavSelected,
                                    onPasswordChange = extractVm::updatePasswordInput,
                                    onUnlock = extractVm::unlockEncryptedContainer,
                                    onToggleEntry = extractVm::toggleEntrySelection,
                                    onSelectAll = extractVm::selectAllEntries,
                                    onExtractSelectedToFolder = extractVm::extractSelectedToTreeUri,
                                    onExtractAllToFolder = extractVm::extractAllToTreeUri,
                                    onOpenImagePreview = extractVm::openImagePreview,
                                    onCloseImagePreview = extractVm::closeImagePreview,
                                    onCancel = extractVm::cancelOperation,
                                    onDismissMessages = extractVm::clearMessages,
                                    bottomContentPadding = contentBottomPadding,
                                )
                            }
                            composable(AppTab.FILES.route) {
                                LibraryScreen(
                                    items = allLibraryItems,
                                    message = libraryMessage,
                                    onPlay = { item -> playEntity(item, openSheet = true) },
                                    onShare = libraryVm::shareItem,
                                    onExport = libraryVm::exportItem,
                                    onDelete = libraryVm::deleteItem,
                                    onSendToHide = { file, name ->
                                        hideVm.loadLocalCarrierWav(file, name)
                                        navigateTo(AppTab.HIDE)
                                    },
                                    onSendToExtract = { file, name ->
                                        extractVm.loadLocalWavForExtraction(file, name)
                                        navigateTo(AppTab.EXTRACT)
                                    },
                                    onDismissMessage = libraryVm::clearMessage,
                                    bottomContentPadding = contentBottomPadding,
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showPlayerSheet && playerState.hasTrack) {
        AudioPlayerDetailSheet(
            state = playerState,
            technicalInfo = activePlayerWavInfo,
            onTogglePlayPause = playerManager::togglePlayPause,
            onSeek = playerManager::seekTo,
            onVolumeChange = playerManager::setVolume,
            onSwitchSlot = playerManager::switchCompareSlot,
            onDismiss = { showPlayerSheet = false },
        )
    }
}

private inline fun <reified T : ViewModel> simpleFactory(
    crossinline creator: () -> T,
): ViewModelProvider.Factory {
    return object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM {
            return creator() as VM
        }
    }
}
