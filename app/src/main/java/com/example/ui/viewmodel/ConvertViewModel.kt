package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.AudioConverterEngine
import com.example.core.audio.ConversionOptions
import com.example.core.crypto.BalamCrypto
import com.example.core.storage.SafFileHelper
import com.example.core.util.FormatUtils
import com.example.data.db.OperationTypes
import com.example.data.db.ProcessedWavEntity
import com.example.data.db.WavHistoryRepository
import com.example.ui.state.ConvertUiState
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

class ConvertViewModel(
    application: Application,
    private val repository: WavHistoryRepository,
) : AndroidViewModel(application) {

    private val appContext get() = getApplication<Application>()
    private val _uiState = MutableStateFlow(ConvertUiState())
    val uiState: StateFlow<ConvertUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private val cancelFlag = AtomicBoolean(false)
    private var cachedInputFile: File? = null

    fun onSourceSelected(uri: Uri) {
        SafFileHelper.takePersistableReadPermission(appContext, uri)
        val fileName = SafFileHelper.queryDisplayName(appContext, uri)
        val fileSize = SafFileHelper.queryFileSize(appContext, uri)
        val mime = SafFileHelper.queryMimeType(appContext, uri, fileName)

        _uiState.update {
            it.copy(
                sourceUri = uri,
                sourceFileName = fileName,
                sourceSizeBytes = fileSize,
                sourceMimeType = mime,
                sourceDurationMs = 0L,
                sourceSampleRate = 0,
                sourceChannels = 0,
                result = null,
                savedHistoryId = null,
                errorMessage = null,
                statusMessage = null,
            )
        }

        // Probe metadata in background
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val temp = File.createTempFile("balam_probe_", ".audio", appContext.cacheDir)
                try {
                    SafFileHelper.copyUriToFile(appContext, uri, temp)
                    val (probedMime, durationMs, srCh) = AudioConverterEngine.probeAudioInfo(temp)
                    cachedInputFile?.delete()
                    cachedInputFile = temp
                    _uiState.update {
                        it.copy(
                            sourceSizeBytes = temp.length(),
                            sourceMimeType = probedMime,
                            sourceDurationMs = durationMs,
                            sourceSampleRate = srCh.first,
                            sourceChannels = srCh.second,
                        )
                    }
                } catch (e: Exception) {
                    temp.delete()
                    throw e
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        errorMessage = err.message
                            ?: "No se pudieron leer los metadatos del archivo de audio.",
                    )
                }
            }
        }
    }

    fun updateOptions(transform: (ConversionOptions) -> ConversionOptions) {
        _uiState.update { it.copy(options = transform(it.options), errorMessage = null) }
    }

    fun startConversion() {
        val current = _uiState.value
        val sourceUri = current.sourceUri ?: run {
            _uiState.update { it.copy(errorMessage = "Selecciona primero un archivo de audio.") }
            return
        }
        if (current.isProcessing) return

        cancelFlag.set(false)
        _uiState.update {
            it.copy(
                isProcessing = true,
                progressStage = "Preparando audio…",
                progressValue = 0.02f,
                result = null,
                errorMessage = null,
                statusMessage = null,
            )
        }

        activeJob = viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    val inputFile = cachedInputFile?.takeIf { it.exists() && it.length() > 0L }
                        ?: File.createTempFile("balam_conv_in_", ".audio", appContext.cacheDir).also { tmp ->
                            SafFileHelper.copyUriToFile(appContext, sourceUri, tmp) { cancelFlag.get() }
                            cachedInputFile?.delete()
                            cachedInputFile = tmp
                        }

                    val baseName = FormatUtils.stripExtension(current.sourceFileName)
                        .ifBlank { "audio_balam" }
                        .replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val outputName = "${baseName}_${current.options.targetSampleRate / 1000}k_${current.options.targetBitDepth}b.wav"
                    val outputFile = File(
                        SafFileHelper.getAppLibraryDir(appContext),
                        "${System.currentTimeMillis()}_$outputName",
                    )

                    val conversion = AudioConverterEngine.convertToWav(
                        inputFile = inputFile,
                        outputFile = outputFile,
                        options = current.options,
                        isCancelled = { cancelFlag.get() },
                        onProgress = { stage, prog ->
                            _uiState.update {
                                it.copy(progressStage = stage, progressValue = prog)
                            }
                        },
                    )

                    val sha = BalamCrypto.sha256FileHex(conversion.outputFile)
                    val entity = ProcessedWavEntity(
                        fileName = outputName,
                        localFilePath = conversion.outputFile.absolutePath,
                        originalSizeBytes = conversion.originalSizeBytes,
                        fileSizeBytes = conversion.convertedSizeBytes,
                        sampleRate = conversion.outputSampleRate,
                        bitDepth = conversion.outputBitDepth,
                        channels = conversion.outputChannels,
                        durationMs = conversion.durationMs,
                        operationType = OperationTypes.CONVERTED,
                        sha256Signature = sha,
                    )
                    val historyId = repository.insert(entity)
                    conversion to historyId
                }

                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 1f,
                        progressStage = "Conversión completada",
                        result = res.first,
                        savedHistoryId = res.second,
                        statusMessage = "Audio convertido a WAV PCM sin compresión y guardado en Mis Archivos.",
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 0f,
                        statusMessage = "Conversión cancelada.",
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progressValue = 0f,
                        errorMessage = t.message ?: "Error inesperado durante la conversión.",
                    )
                }
            }
        }
    }

    fun cancelConversion() {
        cancelFlag.set(true)
        activeJob?.cancel()
        _uiState.update {
            it.copy(
                isProcessing = false,
                progressStage = "",
                progressValue = 0f,
                statusMessage = "Conversión cancelada por el usuario.",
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
                _uiState.update { it.copy(statusMessage = "WAV exportado en la ubicación seleccionada.") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = "No se pudo exportar el WAV: ${err.message}") }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun suggestedOutputFileName(): String {
        val base = FormatUtils.stripExtension(_uiState.value.sourceFileName).ifBlank { "audio_convertido" }
        val opts = _uiState.value.options
        return "${base}_${opts.targetSampleRate / 1000}k_${opts.targetBitDepth}b.wav"
    }

    override fun onCleared() {
        super.onCleared()
        cancelFlag.set(true)
        cachedInputFile?.delete()
    }
}
