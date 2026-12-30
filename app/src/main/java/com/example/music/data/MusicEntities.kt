package com.example.music.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "music_tracks")
data class MusicTrackEntity(
    @PrimaryKey val contentUri: String,
    val mediaId: Long,
    val filePath: String,
    val fileName: String,
    val folderPath: String,
    val folderName: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val format: String,
    val albumId: Long = 0L,
)

@Entity(tableName = "favorite_tracks")
data class FavoriteTrackEntity(
    @PrimaryKey val contentUri: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "music_playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlist_items")
data class PlaylistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playlistId: Long,
    val trackUri: String,
    val position: Int,
)

@Entity(tableName = "excluded_folders")
data class ExcludedFolderEntity(
    @PrimaryKey val folderPath: String,
    val excludedAt: Long = System.currentTimeMillis(),
    val folderName: String = "",
    val includeSubfolders: Boolean = false,
    val audioCount: Int = 0,
)

@Entity(tableName = "omitted_folder_tracks")
data class OmittedFolderTrackEntity(
    @PrimaryKey val contentUri: String,
    val ownerFolderPath: String,
    val mediaId: Long,
    val filePath: String,
    val fileName: String,
    val folderPath: String,
    val folderName: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val format: String,
    val albumId: Long = 0L,
) {
    fun toMusicTrack(): MusicTrackEntity = MusicTrackEntity(
        contentUri = contentUri,
        mediaId = mediaId,
        filePath = filePath,
        fileName = fileName,
        folderPath = folderPath,
        folderName = folderName,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        dateAddedSec = dateAddedSec,
        sizeBytes = sizeBytes,
        mimeType = mimeType,
        format = format,
        albumId = albumId,
    )
}

@Entity(tableName = "allowed_tracks")
data class AllowedTrackEntity(
    @PrimaryKey val contentUri: String,
    val mediaId: Long,
    val filePath: String,
    val parentFolderPath: String,
    val restoredAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "excluded_tracks")
data class ExcludedTrackEntity(
    @PrimaryKey val contentUri: String,
    val mediaId: Long,
    val filePath: String,
    val title: String,
    val artist: String,
    val fileName: String,
    val folderName: String,
    val format: String,
    val durationMs: Long,
    val excludedAt: Long = System.currentTimeMillis(),
)

data class AlbumSummary(
    val album: String,
    val artist: String,
    val albumId: Long,
    val sampleTrackUri: String,
    val trackCount: Int,
)

data class ArtistSummary(
    val artist: String,
    val albumCount: Int,
    val trackCount: Int,
)

data class FolderSummary(
    val folderPath: String,
    val folderName: String,
    val trackCount: Int,
)

enum class MusicSortOrder(val displayName: String) {
    TITLE("Nombre"),
    ARTIST("Artista"),
    ALBUM("Álbum"),
    DATE_ADDED("Fecha"),
    DURATION("Duración"),
}
