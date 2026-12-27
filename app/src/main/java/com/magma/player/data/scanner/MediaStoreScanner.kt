package com.magma.player.data.scanner

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.os.Build
import android.provider.MediaStore.Audio.Media
import com.magma.player.data.model.Track
import com.magma.player.data.model.TrackSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Indexes local audio once, with enough metadata to filter visibility offline. */
@Singleton
class MediaStoreScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val categories = arrayOf(
        Media.IS_RINGTONE, Media.IS_ALARM, Media.IS_NOTIFICATION, Media.IS_PODCAST, Media.IS_AUDIOBOOK,
    )

    suspend fun scan(): List<Track> = withContext(Dispatchers.IO) {
        try {
            val cursor = try {
                query(baseColumns + Media.IS_MUSIC + categories +
                    (if (Build.VERSION.SDK_INT >= 31) arrayOf(Media.IS_RECORDING) else emptyArray()))
            } catch (_: IllegalArgumentException) {
                // Older providers and some vendor builds omit optional category columns.
                query(baseColumns)
            }
            cursor?.use(::readTracks).orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    private fun query(columns: Array<String>): Cursor? = context.contentResolver.query(
        Media.EXTERNAL_CONTENT_URI, columns, "${Media.DURATION} > 0", null, null,
    )

    private fun readTracks(cursor: Cursor): List<Track> {
        val tracks = ArrayList<Track>(cursor.count)
        fun column(key: String) = cursor.getColumnIndexOrThrow(key)
        val id = column(Media._ID)
        val title = column(Media.TITLE)
        val artist = column(Media.ARTIST)
        val album = column(Media.ALBUM)
        val albumId = column(Media.ALBUM_ID)
        val duration = column(Media.DURATION)
        val number = column(Media.TRACK)
        val year = column(Media.YEAR)
        val modified = column(Media.DATE_MODIFIED)
        val size = column(Media.SIZE)
        val mime = column(Media.MIME_TYPE)
        val data = column(Media.DATA)
        val displayName = column(Media.DISPLAY_NAME)
        val relativePath = column(Media.RELATIVE_PATH)
        val music = cursor.getColumnIndex(Media.IS_MUSIC)
        val others = (categories + Media.IS_RECORDING).map(cursor::getColumnIndex).filter { it >= 0 }

        while (cursor.moveToNext()) {
            val mediaId = cursor.getLong(id)
            val artistName = cursor.getString(artist).normalizeUnknown()
            val albumName = cursor.getString(album).normalizeUnknown()
            val file = cursor.getString(data)
            val fileName = cursor.getString(displayName) ?: file?.substringAfterLast('/')
            val mediaTitle = cursor.getString(title)?.takeIf(String::isNotBlank)
                ?: fileName?.substringBeforeLast('.') ?: "Track $mediaId"
            val length = cursor.getLong(duration)
            val trackNumber = cursor.getInt(number) % 1000
            tracks += Track(
                uri = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, mediaId).toString(),
                title = mediaTitle, artist = artistName, album = albumName, albumId = cursor.getLong(albumId),
                durationMs = length, trackNumber = trackNumber, year = cursor.getInt(year),
                dateModified = cursor.getLong(modified) * 1000L, sizeBytes = cursor.getLong(size),
                mimeType = cursor.getString(mime), source = TrackSource.MEDIA_STORE, path = file,
                musicCandidate = MusicFileFilter.isMusic(
                    location = file ?: ((cursor.getString(relativePath).orEmpty().trimEnd('/')) + "/" + fileName.orEmpty()),
                    fileName = fileName ?: mediaTitle, durationMs = length,
                    artist = artistName, album = albumName, trackNumber = trackNumber,
                    platformMusic = if (music >= 0) cursor.getInt(music) != 0 else null,
                    platformOther = others.any { cursor.getInt(it) != 0 },
                ),
            )
        }
        return tracks
    }

    private fun String?.normalizeUnknown(): String = when {
        this.isNullOrBlank() || equals("<unknown>", ignoreCase = true) -> "Sconosciuto"
        else -> this
    }

    private companion object {
        @Suppress("DEPRECATION")
        val baseColumns = arrayOf(
            Media._ID, Media.TITLE, Media.ARTIST, Media.ALBUM, Media.ALBUM_ID,
            Media.DURATION, Media.TRACK, Media.YEAR, Media.DATE_MODIFIED, Media.SIZE,
            Media.MIME_TYPE, Media.DATA, Media.DISPLAY_NAME, Media.RELATIVE_PATH,
        )
    }
}

