package com.magma.player.util

import com.magma.player.data.model.Album
import com.magma.player.data.model.AlbumEntry
import com.magma.player.data.model.Artist
import com.magma.player.data.model.ArtistEntry
import com.magma.player.data.model.Track

/**
 * Derives albums / artists views from the flat track list.
 * Pure functions so they can be reused by every screen and tested easily.
 */
object LibraryIndex {

    fun albums(tracks: List<Track>): List<AlbumEntry> {
        val grouped = LinkedHashMap<String, MutableList<Track>>(tracks.size / 4)
        for (track in tracks) {
            val key = if (track.albumId > 0) {
                "id:${track.albumId}"
            } else {
                "n:${track.album.lowercase()}|${track.artist.lowercase()}"
            }
            grouped.getOrPut(key) { mutableListOf() }.add(track)
        }

        return grouped.map { (key, list) ->
            val ordered = list.sortedBy { t -> t.trackNumber.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }
            val first = ordered.first()
            AlbumEntry(
                album = Album(
                    key = key,
                    title = first.album,
                    artist = first.artist,
                    year = first.year,
                    trackCount = ordered.size,
                    artUri = ordered.firstNotNullOfOrNull { it.albumArtUri },
                ),
                tracks = ordered,
            )
        }.sortedBy { it.album.title.lowercase() }
    }

    fun artists(tracks: List<Track>): List<ArtistEntry> {
        val grouped = LinkedHashMap<String, MutableList<Track>>(tracks.size / 4)
        for (track in tracks) {
            grouped.getOrPut(track.artist.lowercase()) { mutableListOf() }.add(track)
        }

        return grouped.map { (_, list) ->
            val albums = albums(list)
            val name = list.first().artist
            ArtistEntry(
                artist = Artist(
                    name = name,
                    trackCount = list.size,
                    albumCount = albums.size,
                ),
                tracks = list.sortedBy { it.title.lowercase() },
                albums = albums,
            )
        }.sortedBy { it.artist.name.lowercase() }
    }

    fun recentAlbums(tracks: List<Track>): List<AlbumEntry> = albums(tracks)
}
