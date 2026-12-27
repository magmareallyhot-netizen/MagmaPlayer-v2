package com.magma.player.audio

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.MetadataRetriever
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import com.magma.player.data.model.Track
import com.magma.player.data.model.TrackSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Finds the lyrics already on the phone: added by hand, next to the song, or inside it. Never goes online. */
@Singleton
class LyricsStore @Inject constructor(@ApplicationContext private val context: Context) {

    fun load(track: Track): Lyrics? =
        attempt { saved(track).takeIf(File::exists)?.inputStream()?.let(::read) }
            ?: attempt { besideSong(track)?.let(::read) }
            ?: attempt { insideSong(track) }

    /** Keeps a private copy, so the picked file may be moved or deleted. Returns null if it holds no lyrics. */
    fun import(track: Track, picked: Uri): Lyrics? = attempt {
        val bytes = context.contentResolver.openInputStream(picked)?.use { it.readCapped() } ?: return@attempt null
        // Binary files (a song picked by mistake) contain zero bytes; UTF-16 text starts with a mark instead.
        val text = decodeLyricsText(bytes)
        if ('\u0000' in text) return@attempt null
        parseLyrics(text)?.also {
            saved(track).apply { parentFile?.mkdirs() }.writeText(text)
        }
    }

    private fun saved(track: Track) =
        File(context.filesDir, "lyrics/${UUID.nameUUIDFromBytes(track.uri.toByteArray())}.lrc")

    // shortcut: from Android 13 the system hides .lrc files next to songs that are not in a folder added by the user;
    // those need "Add lyrics" by hand, unless the app ever asks for access to all files.
    private fun besideSong(track: Track): InputStream? {
        if (track.source != TrackSource.DOCUMENTS) {
            return track.path?.let { File(it.substringBeforeLast('.') + ".lrc") }?.takeIf(File::canRead)?.inputStream()
        }
        val song = Uri.parse(track.uri)
        val id = DocumentsContract.getDocumentId(song).substringBeforeLast('.') + ".lrc"
        return context.contentResolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(song, id))
    }

    @androidx.annotation.OptIn(markerClass = [UnstableApi::class])
    private fun insideSong(track: Track): Lyrics? {
        val groups = MetadataRetriever.retrieveMetadata(context, MediaItem.fromUri(track.uri)).get(15, TimeUnit.SECONDS)
        val found = (0 until groups.length).flatMap { group ->
            (0 until groups[group].length).flatMap { index ->
                val metadata = groups[group].getFormat(index).metadata
                (0 until (metadata?.length() ?: 0)).mapNotNull { fromTag(metadata!![it]) }
            }
        }
        return found.firstOrNull { it.synced } ?: found.firstOrNull()
    }

    @androidx.annotation.OptIn(markerClass = [UnstableApi::class])
    private fun fromTag(tag: Metadata.Entry): Lyrics? = when {
        tag is BinaryFrame && tag.id == "SYLT" -> readSylt(tag.data)
        tag is BinaryFrame && tag.id == "USLT" -> readUslt(tag.data)
        // MP4 lyrics are reported as a text frame named USLT; some taggers write a custom TXXX field.
        tag is TextInformationFrame && (tag.id == "USLT" || tag.id == "TXXX" && isLyricsName(tag.description)) ->
            parseLyrics(tag.values.joinToString("\n"))
        tag is VorbisComment && isLyricsName(tag.key) -> parseLyrics(tag.value)
        else -> null
    }

    private fun isLyricsName(name: String?) =
        name?.filter(Char::isLetter)?.uppercase() in setOf("LYRICS", "SYNCEDLYRICS", "UNSYNCEDLYRICS")

    private fun read(input: InputStream): Lyrics? = input.use { parseLyrics(decodeLyricsText(it.readCapped())) }

    private fun InputStream.readCapped(): ByteArray {
        val buffer = ByteArray(MAX_BYTES)
        var size = 0
        while (size < buffer.size) {
            val count = read(buffer, size, buffer.size - size)
            if (count < 0) break
            size += count
        }
        return buffer.copyOf(size)
    }

    /** A missing, unreadable or damaged source only means there are no lyrics there. */
    private fun attempt(block: () -> Lyrics?): Lyrics? = runCatching(block).getOrNull()

    private companion object {
        const val MAX_BYTES = 512 * 1024
    }
}
