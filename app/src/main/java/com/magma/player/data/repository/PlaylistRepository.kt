package com.magma.player.data.repository

import com.magma.player.data.db.MagmaDatabase
import com.magma.player.data.db.PlaylistEntity
import com.magma.player.data.db.PlaylistTrackEntity
import com.magma.player.data.model.Playlist
import com.magma.player.data.model.PlaylistTrack
import com.magma.player.data.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistRepository @Inject constructor(
    private val db: MagmaDatabase,
) {
    private val dao get() = db.playlistDao()

    val playlists: Flow<List<Playlist>> = dao.observePlaylists().map { rows ->
        rows.map { Playlist(it.id, it.name, it.trackCount, it.createdAt) }
    }

    fun tracks(playlistId: Long): Flow<List<PlaylistTrack>> =
        dao.observeTracks(playlistId).map { rows -> rows.map { it.toDomain() } }

    fun observePlaylist(playlistId: Long): Flow<Playlist?> =
        dao.observeById(playlistId).map { entity ->
            entity?.let {
                Playlist(
                    id = it.id,
                    name = it.name,
                    trackCount = 0,
                    createdAt = it.createdAt,
                )
            }
        }

    suspend fun create(name: String): Long =
        dao.createPlaylist(
            PlaylistEntity(name = name.trim().ifBlank { "Nuova playlist" }, createdAt = System.currentTimeMillis())
        )

    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim())

    suspend fun delete(id: Long) = dao.deletePlaylist(id)

    suspend fun addTrack(playlistId: Long, track: Track): Boolean {
        val position = dao.nextPosition(playlistId)
        dao.insertTrack(
            PlaylistTrackEntity(
                playlistId = playlistId,
                trackUri = track.uri,
                title = track.title,
                artist = track.artist,
                album = track.album,
                albumId = track.albumId,
                durationMs = track.durationMs,
                position = position,
            )
        )
        return true
    }

    suspend fun addTracks(playlistId: Long, tracks: List<Track>): Int {
        var position = dao.nextPosition(playlistId)
        val rows = tracks.map { track ->
            PlaylistTrackEntity(
                playlistId = playlistId,
                trackUri = track.uri,
                title = track.title,
                artist = track.artist,
                album = track.album,
                albumId = track.albumId,
                durationMs = track.durationMs,
                position = position++,
            )
        }
        rows.forEach { dao.insertTrack(it) }
        return rows.size
    }

    suspend fun contains(playlistId: Long, uri: String): Boolean =
        dao.observeTracksOnce(playlistId).any { it.trackUri == uri }

    suspend fun removeTrack(playlistId: Long, trackId: Long) {
        dao.deleteTrack(trackId)
        normalizePositions(playlistId)
    }

    suspend fun move(playlistId: Long, trackId: Long, delta: Int) {
        dao.moveTrack(playlistId, trackId, delta)
    }

    suspend fun clear(playlistId: Long) {
        dao.clearTracks(playlistId)
    }

    private suspend fun normalizePositions(playlistId: Long) {
        dao.observeTracksOnce(playlistId).forEachIndexed { index, row ->
            if (row.position != index) dao.updatePosition(row.id, index)
        }
    }
}

private fun PlaylistTrackEntity.toDomain(): PlaylistTrack = PlaylistTrack(
    id = id,
    playlistId = playlistId,
    trackUri = trackUri,
    title = title,
    artist = artist,
    album = album,
    albumId = albumId,
    durationMs = durationMs,
    position = position,
)
