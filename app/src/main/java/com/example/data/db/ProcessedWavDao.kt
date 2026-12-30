package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProcessedWavDao {
    @Query("SELECT * FROM processed_wavs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ProcessedWavEntity>>

    @Query("SELECT * FROM processed_wavs ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ProcessedWavEntity>>

    @Query("SELECT * FROM processed_wavs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProcessedWavEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ProcessedWavEntity): Long

    @Query("DELETE FROM processed_wavs WHERE id = :id")
    suspend fun deleteById(id: Long)
}
