package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

object OperationTypes {
    const val CONVERTED = "CONVERTED"
    const val HIDDEN = "HIDDEN"
}

@Entity(tableName = "processed_wavs")
data class ProcessedWavEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileName: String,
    val localFilePath: String,
    val exportUriString: String? = null,
    val originalComparePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val fileSizeBytes: Long,
    val originalSizeBytes: Long,
    val sampleRate: Int,
    val bitDepth: Int,
    val channels: Int,
    val durationMs: Long,
    val operationType: String,
    val isEncrypted: Boolean = false,
    val isCompressed: Boolean = false,
    val hiddenFileCount: Int = 0,
    val hiddenPayloadBytes: Long = 0L,
    val lsbDepth: Int = 0,
    val sha256Signature: String = "",
)
