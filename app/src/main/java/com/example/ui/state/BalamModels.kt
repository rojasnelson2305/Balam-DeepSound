package com.example.ui.state

import android.net.Uri
import com.example.core.audio.ConversionOptions
import com.example.core.audio.ConversionResult
import com.example.core.stego.BldsHeader
import com.example.core.stego.EmbedResult
import com.example.core.stego.ExtractionIntegrityResult
import com.example.core.stego.HiddenFileEntry
import com.example.core.storage.SelectedSafFile
import com.example.core.wav.WavInfo
import java.io.File

enum class AppTab(val route: String) {
    PRIVATE_SETTINGS("private_settings"),
    HOME("home"),
    CONVERT("convert"),
    HIDE("hide"),
    EXTRACT("extract"),
    FILES("files"),
}

data class ConvertUiState(
    val sourceUri: Uri? = null,
    val sourceFileName: String = "",
    val sourceSizeBytes: Long = 0L,
    val sourceMimeType: String = "",
    val sourceDurationMs: Long = 0L,
    val sourceSampleRate: Int = 0,
    val sourceChannels: Int = 0,
    val options: ConversionOptions = ConversionOptions(),
    val isProcessing: Boolean = false,
    val progressStage: String = "",
    val progressValue: Float = 0f,
    val result: ConversionResult? = null,
    val savedHistoryId: Long? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

data class HideUiState(
    val carrierUri: Uri? = null,
    val carrierLocalFile: File? = null,
    val carrierFileName: String = "",
    val carrierWavInfo: WavInfo? = null,
    val selectedFiles: List<SelectedSafFile> = emptyList(),
    val password: String = "",
    val passwordConfirm: String = "",
    val compressWhenBeneficial: Boolean = true,
    val requestedLsbDepth: Int? = null, // null = Auto
    val isProcessing: Boolean = false,
    val progressStage: String = "",
    val progressValue: Float = 0f,
    val result: EmbedResult? = null,
    val savedHistoryId: Long? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
) {
    val totalPayloadBytes: Long
        get() = selectedFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }

    // Conservative overhead estimate for BMAN manifest header + per-file metadata + GCM tag
    val estimatedContainerBytes: Long
        get() {
            if (selectedFiles.isEmpty()) return 0L
            val overhead = 64L + selectedFiles.sumOf { 64L + it.relativePath.toByteArray(Charsets.UTF_8).size }
            return totalPayloadBytes + overhead
        }

    val effectiveLsbDepth: Int
        get() {
            if (requestedLsbDepth != null) return requestedLsbDepth
            val info = carrierWavInfo ?: return 1
            for (d in 1..4) {
                if (info.capacityBytes(d) >= estimatedContainerBytes) return d
            }
            return 4
        }

    val availableCapacityBytes: Long
        get() = carrierWavInfo?.capacityBytes(effectiveLsbDepth) ?: 0L

    val fitsInCarrier: Boolean
        get() = carrierWavInfo != null && (selectedFiles.isEmpty() || estimatedContainerBytes <= availableCapacityBytes)
}

sealed interface ExtractContainerState {
    data object Idle : ExtractContainerState
    data object NotDetected : ExtractContainerState
    data class LockedEncrypted(val header: BldsHeader) : ExtractContainerState
    data class UnlockedReady(
        val header: BldsHeader,
        val entries: List<HiddenFileEntry>,
        val manifestTempFile: File,
        val selectedIndices: Set<Int>,
    ) : ExtractContainerState
}

data class ExtractUiState(
    val sourceUri: Uri? = null,
    val sourceLocalFile: File? = null,
    val sourceFileName: String = "",
    val wavInfo: WavInfo? = null,
    val containerState: ExtractContainerState = ExtractContainerState.Idle,
    val passwordInput: String = "",
    val isProcessing: Boolean = false,
    val progressStage: String = "",
    val progressValue: Float = 0f,
    val extractionResults: List<ExtractionIntegrityResult> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)
