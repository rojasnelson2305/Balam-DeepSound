package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.stego.BalamStegoEngine
import com.example.core.stego.InputPayloadSource
import com.example.core.storage.SafFileHelper
import com.example.core.storage.SelectedSafFile
import com.example.core.util.FormatUtils
import com.example.core.wav.WavFileEngine
import com.example.data.db.OperationTypes
import com.example.data.db.ProcessedWavEntity
import com.example.data.db.WavHistoryRepository
import com.example.ui.state.HideUiState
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
import java.io.FileNotFoundException
import java.util.concurrent.atomic.AtomicBoolean

class HideViewModel(
    application: Application,
    private val repository: WavHistoryRepository,
) : AndroidViewModel(application) {

    private val appContext get() = getApplication<Application>()
    private val _uiState = MutableStateFlow(HideUiState())
    val uiState: StateFlow<HideUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private val cancelFlag = AtomicBoolean(false)

    fun onCarrierUriSelected(uri: Uri) {
        SafFileHelper.takePersistableReadPermission(appContext, uri)
        val fileName = SafFileHelper.queryDisplayName(appContext, uri)
        _uiState.update {
            it.copy(
                carrierUri = uri,
                carrierFileName = fileName,
                carrierWavInfo = null,
                result = null,
                savedHistoryId = null,
                errorMessage = null,
                statusMessage = "Validando archivo WAV…",
            )
        }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val tempFile = File.createTempFile("balam_carrier_", ".wav", appContext.cacheDir)
                    try {
                        SafFileHelper.copyUriToFile(appContext, uri, tempFile)
                        val wavInfo = WavFileEngine.parse(tempFile)
                        tempFile to wavInfo
                    } catch (e: Throwable) {
                        tempFile.delete()
                        throw e
                    }
                }
            }.onSuccess { (file, info) ->
                _uiState.update {
                    it.copy(
                        carrierLocalFile = file,
                        carrierWavInfo = info,
                        statusMessage = "WAV PCM válido: ${FormatUtils.formatSampleRate(info.sampleRate)} · ${info.bitsPerSample}-bit · ${FormatUtils.channelsLabel(info.channels)}",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        carrierLocalFile = null,
                        carrierWavInfo = null,
                        statusMessage = null,
                        errorMessage = err.message ?: "El archivo seleccionado no es un WAV PCM válido.",
                    )
                }
            }
        }
    }

    /**
     * Direct handoff from Convert module or Library without making the user pick the WAV again.
     */
    fun loadLocalCarrierWav(file: File, displayName: String) {
        if (!file.exists()) {
            _uiState.update { it.copy(errorMessage = "El archivo WAV no está disponible localmente.") }
            return
        }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { WavFileEngine.parse(file) }
            }.onSuccess { info ->
                _uiState.update {
                    it.copy(
                        carrierUri = Uri.fromFile(file),
                        carrierLocalFile = file,
                        carrierFileName = displayName,
                        carrierWavInfo = info,
                        result = null,
                        savedHistoryId = null,
                        errorMessage = null,
                        statusMessage = "Canción lista desde el convertidor (${FormatUtils.formatBytes(info.capacityBytes(2))} estimados en 2 LSB).",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "WAV PCM inválido.") }
            }
        }
    }

    fun onAddFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val described = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    SafFileHelper.takePersistableReadPermission(appContext, uri)
                    SafFileHelper.describeUri(appContext, uri)
                }
            }
            _uiState.update { state ->
                val merged = (state.selectedFiles + described).distinctBy { it.relativePath + "|" + it.uri }
                state.copy(selectedFiles = merged, result = null, errorMessage = null)
            }
        }
    }

    fun onAddFolder(treeUri: Uri) {
        SafFileHelper.takePersistableReadPermission(appContext, treeUri)
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Leyendo estructura de carpeta…", errorMessage = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    SafFileHelper.collectFilesFromTree(appContext, treeUri)
                }
            }.onSuccess { files ->
                if (files.isEmpty()) {
                    _uiState.update {
                        it.copy(statusMessage = null, errorMessage = "La carpeta seleccionada no contiene archivos.")
                    }
                } else {
                    _uiState.update { state ->
                        val merged = (state.selectedFiles + files).distinctBy { it.relativePath + "|" + it.uri }
                        state.copy(
                            selectedFiles = merged,
                            result = null,
                            statusMessage = "Se agregaron ${files.size} archivos conservando la estructura de carpetas.",
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = null, errorMessage = "Error al leer carpeta: ${err.message}")
                }
            }
        }
    }

    fun removeFile(item: SelectedSafFile) {
        _uiState.update { state ->
            state.copy(selectedFiles = state.selectedFiles.filterNot { it == item }, result = null)
        }
    }

    fun clearSelectedFiles() {
        _uiState.update { it.copy(selectedFiles = emptyList(), result = null) }
    }

    fun updatePassword(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun updatePasswordConfirm(value: String) {
        _uiState.update { it.copy(passwordConfirm = value, errorMessage = null) }
    }

    fun toggleCompression(enabled: Boolean) {
        _uiState.update { it.copy(compressWhenBeneficial = enabled) }
    }

    fun selectLsbDepth(depth: Int?) {
        _uiState.update { it.copy(requestedLsbDepth = depth, errorMessage = null) }
    }

    fun startEmbedding() {
        val state = _uiState.value
        val carrierFile = state.carrierLocalFile ?: run {
            _uiState.update { it.copy(errorMessage = "Selecciona primero una canción WAV PCM válida.") }
            return
        }
        if (state.selectedFiles.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Agrega al menos un archivo o carpeta para ocultar.") }
            return
        }
        if (state.password.isNotEmpty() && state.password != state.passwordConfirm) {
            _uiState.update { it.copy(errorMessage = "Las contraseñas no coinciden.") }
            return
        }
        if (state.isProcessing) return

        cancelFlag.set(false)
        _uiState.update {
            it.copy(
                isProcessing = true,
                progressStage = "Iniciando ocultamiento…",
                progressValue = 0.02f,
                result = null,
                errorMessage = null,
                statusMessage = null,
            )
        }

        activeJob = viewModelScope.launch {
            try {
                val (embedRes, historyId) = withContext(Dispatchers.IO) {
                    val base = FormatUtils.stripExtension(state.carrierFileName)
                        .ifBlank { "audio" }
                        .replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val outputName = "${base}_balam.wav"
                    val outputFile = File(
                        SafFileHelper.getAppLibraryDir(appContext),
                        "${System.currentTimeMillis()}_$outputName",
                    )

                    // Also keep a private copy of the original carrier for reliable A/B playback comparison
                    val compareOriginalCopy = File(
                        SafFileHelper.getAppLibraryDir(appContext),
                        "${System.currentTimeMillis()}_orig_${base}.wav",
                    )
                    carrierFile.copyTo(compareOriginalCopy, overwrite = true)

                    val sources = state.selectedFiles.map { saf ->
                        InputPayloadSource(
                            relativePath = saf.relativePath,
                            sizeBytes = saf.sizeBytes,
                            openStream = {
                                appContext.contentResolver.openInputStream(saf.uri)
                                    ?: throw FileNotFoundException("No se pudo leer '${saf.displayName}'.")
                            },
                        )
                    }

                    val res = BalamStegoEngine.embedFiles(
                        carrierWav = carrierFile,
                        outputWav = outputFile,
                        sources = sources,
                        password = state.password.ifEmpty { null },
                        compressWhenBeneficial = state.compressWhenBeneficial,
                        requestedLsbDepth = state.requestedLsbDepth,
                        cacheDir = appContext.cacheDir,
                        isCancelled = { cancelFlag.get() },
                        onProgress = { stage, prog ->
                            _uiState.update { it.copy(progressStage = stage, progressValue = prog) }
                        },
                    )

                    val entity = ProcessedWavEntity(
                        fileName = outputName,
                        localFilePath = outputFile.absolutePath,
                        originalComparePath = compareOriginalCopy.absolutePath,
                        fileSizeBytes = outputFile.length(),
                        originalSizeBytes = carrierFile.length(),
                        sampleRate = res.wavInfo.sampleRate,
                        bitDepth = res.wavInfo.bitsPerSample,
                        channels = res.wavInfo.channels,
                        durationMs = res.wavInfo.durationMs,
                        operationType = OperationTypes.HIDDEN,
                        isEncrypted = res.isEncrypted,
                        isCompressed = res.wasCompressed,
                        hiddenFileCount = res.fileCount,
                        hiddenPayloadBytes = res.finalEmbeddedBytes,
                        lsbDepth = res.lsbDepthUsed,
                        sha256Signature = res.outputSha256Hex,
                    )
                    val id = repository.insert(entity)
                    res to id
                }

                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressStage = "Ocultamiento completado",
                        progressValue = 1f,
                        result = embedRes,
                        savedHistoryId = historyId,
                        password = "",
                        passwordConfirm = "",
                        statusMessage = "Se ocultaron ${embedRes.fileCount} archivo(s) con ${embedRes.lsbDepthUsed} LSB. Guardado en Mis Archivos.",
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 0f,
                        statusMessage = "Proceso cancelado.",
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 0f,
                        errorMessage = t.message ?: "No se pudieron ocultar los archivos.",
                    )
                }
            }
        }
    }

    fun cancelEmbedding() {
        cancelFlag.set(true)
        activeJob?.cancel()
        _uiState.update {
            it.copy(
                isProcessing = false,
                progressStage = "",
                progressValue = 0f,
                statusMessage = "Ocultamiento cancelado por el usuario.",
            )
        }
    }

    fun exportResultToUri(destUri: Uri) {
        val outputFile = _uiState.value.result?.outputFile ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    SafFileHelper.copyFileToUri(appContext, outputFile, destUri)
                }
            }.onSuccess {
                _uiState.update { it.copy(statusMessage = "WAV con datos ocultos exportado correctamente.") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = "Error al exportar: ${err.message}") }
            }
        }
    }

    fun suggestedOutputFileName(): String {
        val base = FormatUtils.stripExtension(_uiState.value.carrierFileName).ifBlank { "cancion" }
        return "${base}_balam.wav"
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }
}
