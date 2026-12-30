package com.example.data.db

import kotlinx.coroutines.flow.Flow
import java.io.File

class WavHistoryRepository(private val dao: ProcessedWavDao) {
    val allItems: Flow<List<ProcessedWavEntity>> = dao.observeAll()

    fun recentItems(limit: Int = 5): Flow<List<ProcessedWavEntity>> = dao.observeRecent(limit)

    suspend fun insert(entity: ProcessedWavEntity): Long = dao.insert(entity)

    suspend fun getById(id: Long): ProcessedWavEntity? = dao.getById(id)

    suspend fun delete(entity: ProcessedWavEntity, deleteLocalCopy: Boolean = true) {
        if (deleteLocalCopy) {
            runCatching { File(entity.localFilePath).delete() }
            entity.originalComparePath?.let { orig ->
                // Only remove private app-managed compare copies
                if (orig.contains("balam_wav_library")) {
                    runCatching { File(orig).delete() }
                }
            }
        }
        dao.deleteById(entity.id)
    }
}
