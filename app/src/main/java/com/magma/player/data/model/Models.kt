package com.magma.player.data.model

/**
 * Origin of a track inside the local library.
 * MEDIA_STORE: indexed by the system MediaStore (fast path).
 * DOCUMENTS: discovered through a user-selected folder (Storage Access Framework).
 */
enum class TrackSource { MEDIA_STORE, DOCUMENTS }

/**
 * A single local audio file.
 *
 * @param uri          content:// URI used for playback
 * @param title        ID3/FLAC title tag (falls back to the file name)
 * @param albumId      MediaStore album id, used to resolve embedded album art
 * @param path         real file path when known (used to de-duplicate sources)
 */
data class Track(
    val uri: String,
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
    val source: TrackSource,
    val path: String?,
    val musicCandidate: Boolean = true,
) {
    /** content:// URI of the embedded album artwork, or null when unavailable. */
    val albumArtUri: String?
        get() = if (albumId > 0) "content://media/external/audio/albumart/$albumId" else null
}

data class Album(
    val key: String,
    val title: String,
    val artist: String,
    val year: Int,
    val trackCount: Int,
    val artUri: String?,
)

data class Artist(
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
)

data class Folder(
    val uri: String,
    val name: String,
    val trackCount: Int,
    val addedAt: Long,
)

data class Playlist(
    val id: Long,
    val name: String,
    val trackCount: Int,
    val createdAt: Long,
)

/** A track stored inside a playlist (snapshot, so playlists survive library changes). */
data class PlaylistTrack(
    val id: Long,
    val playlistId: Long,
    val trackUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val position: Int,
) {
    fun toTrack(): Track = Track(
        uri = trackUri,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        durationMs = durationMs,
        trackNumber = position + 1,
        year = 0,
        dateModified = 0L,
        sizeBytes = 0L,
        mimeType = null,
        source = TrackSource.MEDIA_STORE,
        path = null,
    )
}

/** An album with its tracks, ready to be played as a set. */
data class AlbumEntry(
    val album: Album,
    val tracks: List<Track>,
)

/** An artist with every track and album they appear on. */
data class ArtistEntry(
    val artist: Artist,
    val tracks: List<Track>,
    val albums: List<AlbumEntry>,
)

/** Technical description of the current audio file, probed from the real bytes. */
data class AudioInfo(
    val formatLabel: String,
    val codecMime: String?,
    val lossless: Boolean,
    val sampleRateHz: Int?,
    val bitDepth: Int?,
    val channelCount: Int?,
    val bitrateKbps: Int?,
    val bitrateComputed: Boolean,
    val containerMime: String?,
) {
    val bitDepthSource: String
        get() = when {
            bitDepth == null -> "non disponibile"
            lossless -> "letto dall'header del file"
            else -> "non applicabile (lossy)"
        }
}

/**
 * Capabilities reported by the device audio path.
 * These are *declared* capabilities: the real output chain (HAL, effects, USB/BT DAC)
 * can still resample or dither. Magma Player never claims bit-perfect output.
 */
data class DeviceAudioCapability(
    val nativeSampleRateHz: Int?,
    val nativeBitDepth: Int?,
    val encodings: List<String>,
    val outputSampleRates: List<Int>,
    val maxChannelCount: Int?,
    val outputName: String?,
    val transport: String?,
) {
    /** True when the device declares 24-bit (or float) output encodings. */
    val supportsHighRes: Boolean
        get() = encodings.any { it.contains("24") || it.contains("FLOAT") }
}

/** State of the optional audio effects chain (equalizer + bass boost). */
data class EqualizerState(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val bandCount: Int = 0,
    val bandMinMb: Int = 0,
    val bandMaxMb: Int = 0,
    val bandFrequenciesHz: List<Int> = emptyList(),
    val bandLevelsMb: List<Int> = emptyList(),
    val presetNames: List<String> = emptyList(),
    val referencePresets: List<Pair<String, String>> = emptyList(),
    val presetName: String = "Personale",
    val bassBoostAvailable: Boolean = false,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Float = 0f,
    val sessionId: Int = 0,
)
