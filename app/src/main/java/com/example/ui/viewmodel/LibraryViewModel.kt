package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.storage.SafFileHelper
import com.example.data.db.ProcessedWavEntity
import com.example.data.db.WavHistoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class LibraryViewModel(
    application: Application,
    private val repository: WavHistoryRepository,
) : AndroidViewModel(application) {
    private val appContext get() = getApplication<Application>()

    val allItems: StateFlow<List<ProcessedWavEntity>> = repository.allItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    val recentItems: StateFlow<List<ProcessedWavEntity>> = repository.recentItems(4)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun deleteItem(item: ProcessedWavEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.delete(item, deleteLocalCopy = true)
            _message.value = "'${item.fileName}' eliminado de Mis Archivos."
        }
    }

    fun exportItem(item: ProcessedWavEntity, destUri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val file = File(item.localFilePath)
                    if (!file.exists()) error("El archivo local ya no existe.")
                    SafFileHelper.copyFileToUri(appContext, file, destUri)
                }
            }.onSuccess {
                _message.value = "'${item.fileName}' exportado correctamente."
            }.onFailure { err ->
                _message.value = "Error al exportar: ${err.message}"
            }
        }
    }

    fun shareItem(item: ProcessedWavEntity) {
        val file = File(item.localFilePath)
        if (!file.exists()) {
            _message.value = "El archivo ya no está disponible para compartir."
            return
        }
        runCatching {
            SafFileHelper.shareAudioFile(appContext, Uri.fromFile(file), item.fileName)
        }.onFailure { err ->
            _message.value = "No se pudo compartir: ${err.message}"
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
