package com.magma.player.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.magma.player.data.model.Track
import com.magma.player.data.model.TrackSource
import kotlinx.coroutines.flow.Flow

/* ------------------------------------------------------------------ */
/* Entities                                                            */
/* ------------------------------------------------------------------ */

@Entity(tableName = "tracks", indices = [Index("title"), Index("album"), Index("artist")])
data class TrackEntity(
    @PrimaryKey val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
    val dateModified: Long,
    val sizeBytes: Long,
    val mimeType: String?,
    val source: String,
    val path: String?,
    @ColumnInfo(defaultValue = "1") val musicCandidate: Boolean = true,
) {
    fun toDomain(): Track = Track(
        uri = uri,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        durationMs = durationMs,
        trackNumber = trackNumber,
        year = year,
        dateModified = dateModified,
        sizeBytes = sizeBytes,
        mimeType = mimeType,
        source = runCatching { TrackSource.valueOf(source) }.getOrDefault(TrackSource.MEDIA_STORE),
        path = path,
        musicCandidate = musicCandidate,
    )

    companion object {
        fun from(track: Track): TrackEntity = TrackEntity(
            uri = track.uri,
            title = track.title,
            artist = track.artist,
            album = track.album,
            albumId = track.albumId,
            durationMs = track.durationMs,
            trackNumber = track.trackNumber,
            year = track.year,
            dateModified = track.dateModified,
            sizeBytes = track.sizeBytes,
            mimeType = track.mimeType,
            source = track.source.name,
            path = track.path,
            musicCandidate = track.musicCandidate,
        )
    }
}

@Entity(
    tableName = "playlists",
    indices = [Index("name")],
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "playlist_tracks",
    indices = [Index("playlistId"), Index("playlistId", "position")],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val trackUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val position: Int,
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val uri: String,
    val name: String,
    val addedAt: Long,
    val trackCount: Int = 0,
)

@Entity(tableName = "recent")
data class RecentEntity(
    @PrimaryKey val trackUri: String,
    val playedAt: Long,
)

/* ------------------------------------------------------------------ */
/* Daos                                                                */
/* ------------------------------------------------------------------ */

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<TrackEntity>>

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun count(): Int

    @Query("SELECT * FROM tracks WHERE uri = :uri LIMIT 1")
    suspend fun byUri(uri: String): TrackEntity?

    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks WHERE source = :source")
    suspend fun deleteBySource(source: String)

    @Query("DELETE FROM tracks")
    suspend fun clear()
}

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id AS id, p.name AS name, p.createdAt AS createdAt, COUNT(t.id) AS trackCount
        FROM playlists p
        LEFT JOIN playlist_tracks t ON t.playlistId = p.id
        GROUP BY p.id
        ORDER BY p.createdAt DESC
        """
    )
    fun observePlaylists(): Flow<List<PlaylistRow>>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun playlistById(id: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<PlaylistEntity?>

    @Insert
    suspend fun createPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearTracks(playlistId: Long)

    @Query(
        """
        SELECT * FROM playlist_tracks
        WHERE playlistId = :playlistId
        ORDER BY position ASC
        """
    )
    fun observeTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT COUNT(*) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun countTracks(playlistId: Long): Int

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    @Insert
    suspend fun insertTrack(track: PlaylistTrackEntity): Long

    @Query("DELETE FROM playlist_tracks WHERE id = :trackId")
    suspend fun deleteTrack(trackId: Long)

    @Query("UPDATE playlist_tracks SET position = :position WHERE id = :trackId")
    suspend fun updatePosition(trackId: Long, position: Int)

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Transaction
    suspend fun moveTrack(playlistId: Long, trackId: Long, delta: Int) {
        val tracks = observeTracksOnce(playlistId)
        val index = tracks.indexOfFirst { it.id == trackId }
        if (index < 0) return
        val target = index + delta
        if (target < 0 || target >= tracks.size) return
        val reordered = tracks.toMutableList()
        val item = reordered.removeAt(index)
        reordered.add(target, item)
        reordered.forEachIndexed { i, t -> updatePosition(t.id, i) }
    }

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun observeTracksOnce(playlistId: Long): List<PlaylistTrackEntity>
}

/** Lightweight projection used by the playlist list screen. */
data class PlaylistRow(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val trackCount: Int,
)

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY addedAt ASC")
    suspend fun allOnce(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE uri = :uri")
    suspend fun delete(uri: String)
}

@Dao
interface RecentDao {
    @Query("SELECT * FROM recent ORDER BY playedAt DESC LIMIT :limit")
    fun observe(limit: Int = 50): Flow<List<RecentEntity>>

    @Query("SELECT trackUri FROM recent ORDER BY playedAt DESC")
    suspend fun urisOnce(): List<String>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN recent r ON r.trackUri = t.uri
        ORDER BY r.playedAt DESC
        LIMIT :limit
        """
    )
    fun observeTracks(limit: Int): Flow<List<TrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recent: RecentEntity)

    @Query(
        """
        DELETE FROM recent WHERE trackUri NOT IN (
            SELECT trackUri FROM recent ORDER BY playedAt DESC LIMIT :limit
        )
        """
    )
    suspend fun trim(limit: Int)

    @Query("DELETE FROM recent")
    suspend fun clear()
}
