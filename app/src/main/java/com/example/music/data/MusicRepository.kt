package com.example.music.data

import kotlinx.coroutines.flow.Flow

class MusicRepository(private val dao: MusicDao) {
    val allTracks: Flow<List<MusicTrackEntity>> = dao.observeAllTracks()
    val favoriteUris: Flow<List<String>> = dao.observeFavoriteUris()
    val playlists: Flow<List<PlaylistEntity>> = dao.observePlaylists()
    val allPlaylistItems: Flow<List<PlaylistItemEntity>> = dao.observeAllPlaylistItems()
    val excludedFolders: Flow<List<ExcludedFolderEntity>> = dao.observeExcludedFolders()
    val excludedTracks: Flow<List<ExcludedTrackEntity>> = dao.observeExcludedTracks()
    val omittedFolderTracks: Flow<List<OmittedFolderTrackEntity>> = dao.observeOmittedFolderTracks()
    val allowedTracks: Flow<List<AllowedTrackEntity>> = dao.observeAllowedTracks()

    fun observePlaylistItems(playlistId: Long): Flow<List<PlaylistItemEntity>> =
        dao.observePlaylistItems(playlistId)

    suspend fun getExcludedFolderPathsOnce(): Set<String> =
        dao.getExcludedFolderPathsOnce().toSet()

    suspend fun getExcludedFoldersOnce(): List<ExcludedFolderEntity> =
        dao.getExcludedFoldersOnce()

    suspend fun getExcludedTracksOnce(): List<ExcludedTrackEntity> =
        dao.getExcludedTracksOnce()

    suspend fun getAllowedTracksOnce(): List<AllowedTrackEntity> =
        dao.getAllowedTracksOnce()

    suspend fun syncScannedTracks(scanned: List<MusicTrackEntity>) {
        val existing = dao.getAllTracksOnce().associateBy { it.contentUri }
        val scannedMap = scanned.associateBy { it.contentUri }

        val toRemove = existing.keys - scannedMap.keys
        if (toRemove.isNotEmpty()) {
            dao.deleteTracksByUri(toRemove.toList())
        }
        val toUpsert = scanned.filter { track ->
            val old = existing[track.contentUri]
            old == null || old != track
        }
        if (toUpsert.isNotEmpty()) {
            dao.upsertTracks(toUpsert)
        }
    }

    suspend fun toggleFavorite(contentUri: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            dao.removeFavorite(contentUri)
        } else {
            dao.addFavorite(FavoriteTrackEntity(contentUri))
        }
    }

    suspend fun createPlaylist(name: String): Long {
        val now = System.currentTimeMillis()
        return dao.insertPlaylist(PlaylistEntity(name = name.trim(), createdAt = now, updatedAt = now))
    }

    suspend fun renamePlaylist(id: Long, newName: String) {
        dao.renamePlaylist(id, newName.trim())
    }

    suspend fun deletePlaylist(id: Long) {
        dao.clearPlaylistItems(id)
        dao.deletePlaylist(id)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackUri: String) {
        val nextPos = dao.getMaxPlaylistPosition(playlistId) + 1
        dao.insertPlaylistItem(
            PlaylistItemEntity(
                playlistId = playlistId,
                trackUri = trackUri,
                position = nextPos,
            ),
        )
        dao.touchPlaylist(playlistId)
    }

    suspend fun removePlaylistItem(playlistId: Long, itemId: Long) {
        dao.deletePlaylistItem(itemId)
        dao.touchPlaylist(playlistId)
    }

    suspend fun reorderPlaylist(playlistId: Long, orderedItemIds: List<Long>) {
        dao.replacePlaylistOrder(playlistId, orderedItemIds)
    }

    /**
     * Omits an entire folder (and optionally its subfolders) without deleting or moving any file on disk.
     * Snapshots all affected tracks into omitted_folder_tracks so the folder can be expanded inside Omitidos.
     * Returns the set of content URIs removed from the library (for immediate queue cleanup).
     */
    suspend fun excludeFolder(
        folderPath: String,
        folderName: String = folderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Carpeta" },
        includeSubfolders: Boolean = false,
    ): Set<String> {
        val allTracks = dao.getAllTracksOnce()
        val matching = allTracks.filter { track ->
            MediaStoreScanner.isTrackInFolder(track.folderPath, folderPath, includeSubfolders)
        }
        val snapshots = matching.map { t ->
            OmittedFolderTrackEntity(
                contentUri = t.contentUri,
                ownerFolderPath = folderPath,
                mediaId = t.mediaId,
                filePath = t.filePath,
                fileName = t.fileName,
                folderPath = t.folderPath,
                folderName = t.folderName,
                title = t.title,
                artist = t.artist,
                album = t.album,
                durationMs = t.durationMs,
                dateAddedSec = t.dateAddedSec,
                sizeBytes = t.sizeBytes,
                mimeType = t.mimeType,
                format = t.format,
                albumId = t.albumId,
            )
        }
        dao.addExcludedFolder(
            ExcludedFolderEntity(
                folderPath = folderPath,
                folderName = folderName,
                includeSubfolders = includeSubfolders,
                audioCount = snapshots.size,
            ),
        )
        if (snapshots.isNotEmpty()) {
            dao.upsertOmittedFolderTracks(snapshots)
            val uris = snapshots.map { it.contentUri }
            dao.deleteTracksByUri(uris)
            uris.forEach { dao.removeAllowedTrack(it) }
            return uris.toSet()
        } else {
            dao.deleteTracksInFolder(folderPath)
            return emptySet()
        }
    }

    /**
     * Restores an omitted folder back to the library.
     * Respects individual track exclusions: any track still in excluded_tracks stays omitted!
     */
    suspend fun restoreFolder(folderPath: String) {
        val snapshots = dao.getOmittedFolderTracksOnce(folderPath)
        val individuallyExcluded = dao.getExcludedTracksOnce()
        dao.removeExcludedFolder(folderPath)
        dao.deleteOmittedFolderTracksForFolder(folderPath)
        dao.removeAllowedTracksForFolder(folderPath)

        val toRestore = snapshots
            .filterNot { snap ->
                MediaStoreScanner.isTrackExcluded(
                    snap.contentUri,
                    snap.mediaId,
                    snap.filePath,
                    individuallyExcluded,
                )
            }
            .map { it.toMusicTrack() }
        if (toRestore.isNotEmpty()) {
            dao.upsertTracks(toRestore)
        }
    }

    /**
     * Restores a single song from an omitted folder without restoring the rest of the folder.
     * Adds an explicit allow entry so future scans keep this song visible while the folder stays omitted.
     */
    suspend fun restoreSingleTrackFromOmittedFolder(contentUri: String) {
        val snap = dao.getOmittedFolderTrackByUri(contentUri) ?: return
        dao.deleteOmittedFolderTrackByUri(contentUri)
        dao.addAllowedTrack(
            AllowedTrackEntity(
                contentUri = snap.contentUri,
                mediaId = snap.mediaId,
                filePath = snap.filePath,
                parentFolderPath = snap.ownerFolderPath,
            ),
        )
        val stillIndividuallyExcluded = dao.getExcludedTracksOnce().any {
            MediaStoreScanner.isTrackExcluded(snap.contentUri, snap.mediaId, snap.filePath, listOf(it))
        }
        if (!stillIndividuallyExcluded) {
            dao.upsertTracks(listOf(snap.toMusicTrack()))
        }
        val remainingCount = dao.getOmittedFolderTracksOnce(snap.ownerFolderPath).size
        dao.updateExcludedFolderCount(snap.ownerFolderPath, remainingCount)
    }

    /**
     * Permanently omits a single audio track from the player library without deleting or modifying the file on disk.
     * Stores contentUri, mediaId, and filePath so tracks with identical names are distinguished reliably.
     */
    suspend fun excludeTrack(track: MusicTrackEntity) {
        dao.addExcludedTrack(
            ExcludedTrackEntity(
                contentUri = track.contentUri,
                mediaId = track.mediaId,
                filePath = track.filePath,
                title = track.title,
                artist = track.artist,
                fileName = track.fileName,
                folderName = track.folderName,
                format = track.format,
                durationMs = track.durationMs,
            ),
        )
        dao.removeAllowedTrack(track.contentUri)
        dao.deleteTracksByUri(listOf(track.contentUri))
    }

    suspend fun restoreTracks(contentUris: List<String>) {
        if (contentUris.isEmpty()) return
        val excludedFolders = dao.getExcludedFoldersOnce()
        val excludedMap = dao.getExcludedTracksOnce().associateBy { it.contentUri }
        dao.removeExcludedTracksByUri(contentUris)

        // If any restored individual track sits inside a still-omitted folder, explicitly allow it
        contentUris.forEach { uri ->
            val ex = excludedMap[uri] ?: return@forEach
            val matchingFolder = excludedFolders.firstOrNull { folder ->
                val folderPath = ex.filePath.substringBeforeLast('/', "")
                folderPath.isNotEmpty() && MediaStoreScanner.isTrackInFolder(
                    folderPath,
                    folder.folderPath,
                    folder.includeSubfolders,
                )
            }
            if (matchingFolder != null) {
                dao.addAllowedTrack(
                    AllowedTrackEntity(
                        contentUri = ex.contentUri,
                        mediaId = ex.mediaId,
                        filePath = ex.filePath,
                        parentFolderPath = matchingFolder.folderPath,
                    ),
                )
            }
        }
    }

    suspend fun restoreAllOmitted() {
        val allFolderSnaps = dao.getExcludedFoldersOnce().flatMap { folder ->
            dao.getOmittedFolderTracksOnce(folder.folderPath)
        }
        dao.clearExcludedTracks()
        dao.clearExcludedFolders()
        dao.clearOmittedFolderTracks()
        dao.clearAllowedTracks()
        if (allFolderSnaps.isNotEmpty()) {
            dao.upsertTracks(allFolderSnaps.map { it.toMusicTrack() })
        }
    }
}
