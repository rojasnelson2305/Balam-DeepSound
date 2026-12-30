package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.WrongPasswordOrCorruptedException
import com.example.core.stego.BalamStegoEngine
import com.example.core.stego.EntryPreviewLoader
import com.example.core.stego.ExtractionIntegrityResult
import com.example.core.stego.HiddenFileEntry
import com.example.core.stego.StegoInspection
import com.example.core.storage.SafFileHelper
import com.example.ui.state.ExtractContainerState
import com.example.ui.state.ExtractUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class ExtractViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext get() = getApplication<Application>()
    private val _uiState = MutableStateFlow(ExtractUiState())
    val uiState: StateFlow<ExtractUiState> = _uiState.asStateFlow()

    private val _thumbnails = MutableStateFlow<Map<Int, Bitmap>>(emptyMap())
    val thumbnails: StateFlow<Map<Int, Bitmap>> = _thumbnails.asStateFlow()

    private val _fullPreview = MutableStateFlow<Pair<HiddenFileEntry, Bitmap>?>(null)
    val fullPreview: StateFlow<Pair<HiddenFileEntry, Bitmap>?> = _fullPreview.asStateFlow()

    private var activeJob: Job? = null
    private var previewJob: Job? = null
    private val cancelFlag = AtomicBoolean(false)

    fun onWavSelected(uri: Uri) {
        cleanupCurrentTempFiles()
        SafFileHelper.takePersistableReadPermission(appContext, uri)
        val fileName = SafFileHelper.queryDisplayName(appContext, uri)

        _uiState.update {
            ExtractUiState(
                sourceUri = uri,
                sourceFileName = fileName,
                isProcessing = true,
                progressStage = "Analizando contenedor oculto…",
                progressValue = 0.1f,
            )
        }

        activeJob = viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val tempWav = File.createTempFile("balam_inspect_", ".wav", appContext.cacheDir)
                    SafFileHelper.copyUriToFile(appContext, uri, tempWav)
                    val inspection = BalamStegoEngine.inspectWav(
                        wavFile = tempWav,
                        cacheDir = appContext.cacheDir,
                        onProgress = { stage, prog ->
                            _uiState.update { it.copy(progressStage = stage, progressValue = prog) }
                        },
                    )
                    tempWav to inspection
                }
            }.onSuccess { (tempWav, inspection) ->
                applyInspectionResult(tempWav, inspection)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 0f,
                        containerState = ExtractContainerState.Idle,
                        errorMessage = err.message ?: "No se pudo analizar el archivo WAV.",
                    )
                }
            }
        }
    }

    fun loadLocalWavForExtraction(file: File, displayName: String) {
        if (!file.exists()) {
            _uiState.update { it.copy(errorMessage = "El archivo WAV no existe en almacenamiento local.") }
            return
        }
        cleanupCurrentTempFiles()
        _uiState.update {
            ExtractUiState(
                sourceUri = Uri.fromFile(file),
                sourceLocalFile = file,
                sourceFileName = displayName,
                isProcessing = true,
                progressStage = "Detectando contenedor Balam…",
                progressValue = 0.1f,
            )
        }
        activeJob = viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    BalamStegoEngine.inspectWav(
                        wavFile = file,
                        cacheDir = appContext.cacheDir,
                        onProgress = { stage, prog ->
                            _uiState.update { it.copy(progressStage = stage, progressValue = prog) }
                        },
                    )
                }
            }.onSuccess { inspection ->
                applyInspectionResult(file, inspection)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 0f,
                        errorMessage = err.message ?: "Error al inspeccionar WAV.",
                    )
                }
            }
        }
    }

    private fun applyInspectionResult(wavFile: File, inspection: StegoInspection) {
        when (inspection) {
            is StegoInspection.NoContainer -> {
                _uiState.update {
                    it.copy(
                        sourceLocalFile = wavFile,
                        wavInfo = inspection.wavInfo,
                        containerState = ExtractContainerState.NotDetected,
                        isProcessing = false,
                        progressValue = 0f,
                        statusMessage = "Este WAV PCM es válido, pero no contiene un contenedor Balam DeepSound.",
                    )
                }
            }

            is StegoInspection.EncryptedContainer -> {
                _uiState.update {
                    it.copy(
                        sourceLocalFile = wavFile,
                        wavInfo = inspection.wavInfo,
                        containerState = ExtractContainerState.LockedEncrypted(inspection.header),
                        isProcessing = false,
                        progressValue = 0f,
                        statusMessage = "Contenedor detectado (${inspection.header.lsbDepth} LSB). Protegido con AES-256-GCM.",
                    )
                }
            }

            is StegoInspection.ReadyContainer -> {
                _uiState.update {
                    it.copy(
                        sourceLocalFile = wavFile,
                        wavInfo = inspection.wavInfo,
                        containerState = ExtractContainerState.UnlockedReady(
                            header = inspection.header,
                            entries = inspection.entries,
                            manifestTempFile = inspection.manifestTempFile,
                            selectedIndices = inspection.entries.map { e -> e.index }.toSet(),
                        ),
                        isProcessing = false,
                        progressValue = 1f,
                        statusMessage = "Contenedor detectado con ${inspection.entries.size} archivo(s) listos para extraer.",
                    )
                }
                loadPreviewsForContainer(inspection.manifestTempFile, inspection.entries)
            }
        }
    }

    fun updatePasswordInput(value: String) {
        _uiState.update { it.copy(passwordInput = value, errorMessage = null) }
    }

    fun unlockEncryptedContainer() {
        val state = _uiState.value
        val locked = state.containerState as? ExtractContainerState.LockedEncrypted ?: return
        val wavFile = state.sourceLocalFile ?: return
        if (state.passwordInput.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Introduce la contraseña para descifrar.") }
            return
        }
        if (state.isProcessing) return

        cancelFlag.set(false)
        _uiState.update {
            it.copy(
                isProcessing = true,
                progressStage = "Descifrando con AES-256-GCM…",
                progressValue = 0.05f,
                errorMessage = null,
                statusMessage = null,
            )
        }

        activeJob = viewModelScope.launch {
            try {
                val ready = withContext(Dispatchers.IO) {
                    BalamStegoEngine.unlockEncryptedWav(
                        wavFile = wavFile,
                        header = locked.header,
                        password = state.passwordInput,
                        cacheDir = appContext.cacheDir,
                        isCancelled = { cancelFlag.get() },
                        onProgress = { stage, prog ->
                            _uiState.update { it.copy(progressStage = stage, progressValue = prog) }
                        },
                    )
                }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 1f,
                        passwordInput = "",
                        containerState = ExtractContainerState.UnlockedReady(
                            header = ready.header,
                            entries = ready.entries,
                            manifestTempFile = ready.manifestTempFile,
                            selectedIndices = ready.entries.map { e -> e.index }.toSet(),
                        ),
                        statusMessage = "Contraseña verificada. ${ready.entries.size} archivo(s) encontrados.",
                    )
                }
                loadPreviewsForContainer(ready.manifestTempFile, ready.entries)
            } catch (e: WrongPasswordOrCorruptedException) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 0f,
                        errorMessage = e.message ?: "Contraseña incorrecta.",
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(isProcessing = false, progressValue = 0f, statusMessage = "Descifrado cancelado.")
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 0f,
                        errorMessage = t.message ?: "No se pudo descifrar el archivo.",
                    )
                }
            }
        }
    }

    fun toggleEntrySelection(index: Int) {
        _uiState.update { state ->
            val ready = state.containerState as? ExtractContainerState.UnlockedReady ?: return@update state
            val updated = if (index in ready.selectedIndices) {
                ready.selectedIndices - index
            } else {
                ready.selectedIndices + index
            }
            state.copy(containerState = ready.copy(selectedIndices = updated))
        }
    }

    fun selectAllEntries(selectAll: Boolean) {
        _uiState.update { state ->
            val ready = state.containerState as? ExtractContainerState.UnlockedReady ?: return@update state
            val updated = if (selectAll) ready.entries.map { it.index }.toSet() else emptySet()
            state.copy(containerState = ready.copy(selectedIndices = updated))
        }
    }

    fun extractSelectedToTreeUri(treeUri: Uri) {
        extractToTreeUri(treeUri = treeUri, onlySelected = true)
    }

    fun extractAllToTreeUri(treeUri: Uri) {
        extractToTreeUri(treeUri = treeUri, onlySelected = false)
    }

    fun extractToTreeUri(treeUri: Uri, onlySelected: Boolean) {
        val state = _uiState.value
        val ready = state.containerState as? ExtractContainerState.UnlockedReady ?: return
        val selected = if (onlySelected && ready.entries.size > 1) {
            ready.entries.filter { it.index in ready.selectedIndices }
        } else {
            ready.entries
        }
        if (selected.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Selecciona al menos un archivo para extraer.") }
            return
        }

        SafFileHelper.takePersistableReadWritePermission(appContext, treeUri)
        cancelFlag.set(false)
        _uiState.update {
            it.copy(
                isProcessing = true,
                progressStage = "Extrayendo y verificando SHA-256…",
                progressValue = 0.05f,
                extractionResults = emptyList(),
                errorMessage = null,
                statusMessage = null,
            )
        }

        activeJob = viewModelScope.launch {
            try {
                val results = withContext(Dispatchers.IO) {
                    val list = mutableListOf<ExtractionIntegrityResult>()
                    selected.forEachIndexed { idx, entry ->
                        if (cancelFlag.get()) throw CancellationException()
                        _uiState.update {
                            it.copy(
                                progressStage = "Extrayendo ${entry.displayName}…",
                                progressValue = idx.toFloat() / selected.size.toFloat(),
                            )
                        }
                        val (_, os) = SafFileHelper.openTreeOutputStream(
                            context = appContext,
                            treeUri = treeUri,
                            relativePath = entry.relativePath,
                        )
                        val res = os.use { out ->
                            BalamStegoEngine.extractEntryToStream(
                                manifestTempFile = ready.manifestTempFile,
                                entry = entry,
                                outputStream = out,
                                isCancelled = { cancelFlag.get() },
                            )
                        }
                        list.add(res)
                    }
                    list
                }

                val verifiedCount = results.count { it.verified }
                val allOk = verifiedCount == results.size
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 1f,
                        extractionResults = results,
                        statusMessage = if (allOk) {
                            "$verifiedCount/${results.size} archivo(s) recuperados y verificados con SHA-256."
                        } else {
                            "Atención: $verifiedCount/${results.size} coincidieron con su hash SHA-256."
                        },
                        errorMessage = if (!allOk) "Uno o más archivos fallaron la verificación SHA-256." else null,
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(isProcessing = false, progressValue = 0f, statusMessage = "Extracción cancelada.")
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 0f,
                        errorMessage = t.message ?: "Error al extraer los archivos.",
                    )
                }
            }
        }
    }

    fun cancelOperation() {
        cancelFlag.set(true)
        activeJob?.cancel()
        _uiState.update { it.copy(isProcessing = false, progressValue = 0f) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun openImagePreview(entry: HiddenFileEntry) {
        val ready = _uiState.value.containerState as? ExtractContainerState.UnlockedReady ?: return
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                EntryPreviewLoader.loadFullImage(
                    manifestTempFile = ready.manifestTempFile,
                    entry = entry,
                    cacheDir = appContext.cacheDir,
                    maxDimensionPx = 1600,
                )
            }
            if (bitmap != null) {
                _fullPreview.value = entry to bitmap
            }
        }
    }

    fun closeImagePreview() {
        _fullPreview.value = null
    }

    private fun loadPreviewsForContainer(manifestTempFile: File, entries: List<HiddenFileEntry>) {
        previewJob?.cancel()
        _thumbnails.value = emptyMap()
        _fullPreview.value = null
        previewJob = viewModelScope.launch(Dispatchers.IO) {
            val loaded = mutableMapOf<Int, Bitmap>()
            for (entry in entries) {
                val bmp = EntryPreviewLoader.loadThumbnail(
                    manifestTempFile = manifestTempFile,
                    entry = entry,
                    cacheDir = appContext.cacheDir,
                    maxDimensionPx = 220,
                )
                if (bmp != null) {
                    loaded[entry.index] = bmp
                    _thumbnails.value = loaded.toMap()
                }
            }
        }
    }

    private fun cleanupCurrentTempFiles() {
        previewJob?.cancel()
        _thumbnails.value = emptyMap()
        _fullPreview.value = null
        val current = _uiState.value
        (current.containerState as? ExtractContainerState.UnlockedReady)?.manifestTempFile?.delete()
        current.sourceLocalFile?.let { f ->
            if (f.absolutePath.startsWith(appContext.cacheDir.absolutePath)) {
                f.delete()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cancelFlag.set(true)
        cleanupCurrentTempFiles()
    }
}
