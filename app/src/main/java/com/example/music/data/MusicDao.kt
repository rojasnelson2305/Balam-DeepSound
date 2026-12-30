package com.example.music.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicDao {
    // Tracks
    @Query("SELECT * FROM music_tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<MusicTrackEntity>>

    @Query("SELECT * FROM music_tracks")
    suspend fun getAllTracksOnce(): List<MusicTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<MusicTrackEntity>)

    @Query("DELETE FROM music_tracks WHERE contentUri IN (:uris)")
    suspend fun deleteTracksByUri(uris: List<String>)

    @Query("DELETE FROM music_tracks WHERE folderPath = :folderPath")
    suspend fun deleteTracksInFolder(folderPath: String)

    // Favorites
    @Query("SELECT contentUri FROM favorite_tracks ORDER BY addedAt DESC")
    fun observeFavoriteUris(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(favorite: FavoriteTrackEntity)

    @Query("DELETE FROM favorite_tracks WHERE contentUri = :uri")
    suspend fun removeFavorite(uri: String)

    // Playlists
    @Query("SELECT * FROM music_playlists ORDER BY updatedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE music_playlists SET name = :name, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE music_playlists SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchPlaylist(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM music_playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observePlaylistItems(playlistId: Long): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items ORDER BY playlistId ASC, position ASC")
    fun observeAllPlaylistItems(): Flow<List<PlaylistItemEntity>>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun getMaxPlaylistPosition(playlistId: Long): Int

    @Insert
    suspend fun insertPlaylistItem(item: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE id = :itemId")
    suspend fun deletePlaylistItem(itemId: Long)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun clearPlaylistItems(playlistId: Long)

    @Query("UPDATE playlist_items SET position = :position WHERE id = :itemId")
    suspend fun updatePlaylistItemPosition(itemId: Long, position: Int)

    @Transaction
    suspend fun replacePlaylistOrder(playlistId: Long, orderedItemIds: List<Long>) {
        orderedItemIds.forEachIndexed { index, itemId ->
            updatePlaylistItemPosition(itemId, index)
        }
        touchPlaylist(playlistId)
    }

    // Excluded / omitted folders
    @Query("SELECT * FROM excluded_folders ORDER BY excludedAt DESC")
    fun observeExcludedFolders(): Flow<List<ExcludedFolderEntity>>

    @Query("SELECT * FROM excluded_folders")
    suspend fun getExcludedFoldersOnce(): List<ExcludedFolderEntity>

    @Query("SELECT folderPath FROM excluded_folders")
    suspend fun getExcludedFolderPathsOnce(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addExcludedFolder(folder: ExcludedFolderEntity)

    @Query("DELETE FROM excluded_folders WHERE folderPath = :folderPath")
    suspend fun removeExcludedFolder(folderPath: String)

    @Query("DELETE FROM excluded_folders WHERE folderPath IN (:paths)")
    suspend fun removeExcludedFoldersByPaths(paths: List<String>)

    @Query("DELETE FROM excluded_folders")
    suspend fun clearExcludedFolders()

    @Query("UPDATE excluded_folders SET audioCount = :count WHERE folderPath = :folderPath")
    suspend fun updateExcludedFolderCount(folderPath: String, count: Int)

    // Omitted folder track snapshots (for expandable preview and fast restore)
    @Query("SELECT * FROM omitted_folder_tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeOmittedFolderTracks(): Flow<List<OmittedFolderTrackEntity>>

    @Query("SELECT * FROM omitted_folder_tracks WHERE ownerFolderPath = :folderPath")
    suspend fun getOmittedFolderTracksOnce(folderPath: String): List<OmittedFolderTrackEntity>

    @Query("SELECT * FROM omitted_folder_tracks WHERE contentUri = :uri LIMIT 1")
    suspend fun getOmittedFolderTrackByUri(uri: String): OmittedFolderTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOmittedFolderTracks(tracks: List<OmittedFolderTrackEntity>)

    @Query("DELETE FROM omitted_folder_tracks WHERE ownerFolderPath = :folderPath")
    suspend fun deleteOmittedFolderTracksForFolder(folderPath: String)

    @Query("DELETE FROM omitted_folder_tracks WHERE contentUri = :uri")
    suspend fun deleteOmittedFolderTrackByUri(uri: String)

    @Query("DELETE FROM omitted_folder_tracks")
    suspend fun clearOmittedFolderTracks()

    // Tracks explicitly restored while their parent folder remains omitted
    @Query("SELECT * FROM allowed_tracks")
    fun observeAllowedTracks(): Flow<List<AllowedTrackEntity>>

    @Query("SELECT * FROM allowed_tracks")
    suspend fun getAllowedTracksOnce(): List<AllowedTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addAllowedTrack(track: AllowedTrackEntity)

    @Query("DELETE FROM allowed_tracks WHERE contentUri = :uri")
    suspend fun removeAllowedTrack(uri: String)

    @Query("DELETE FROM allowed_tracks WHERE parentFolderPath = :folderPath")
    suspend fun removeAllowedTracksForFolder(folderPath: String)

    @Query("DELETE FROM allowed_tracks")
    suspend fun clearAllowedTracks()

    // Excluded / omitted individual audio tracks
    @Query("SELECT * FROM excluded_tracks ORDER BY excludedAt DESC")
    fun observeExcludedTracks(): Flow<List<ExcludedTrackEntity>>

    @Query("SELECT * FROM excluded_tracks")
    suspend fun getExcludedTracksOnce(): List<ExcludedTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addExcludedTrack(track: ExcludedTrackEntity)

    @Query("DELETE FROM excluded_tracks WHERE contentUri IN (:uris)")
    suspend fun removeExcludedTracksByUri(uris: List<String>)

    @Query("DELETE FROM excluded_tracks")
    suspend fun clearExcludedTracks()
}
