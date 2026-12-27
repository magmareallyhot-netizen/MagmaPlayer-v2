package com.magma.player.audio

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.magma.player.data.model.AudioInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Probes the real bytes of an audio file to expose honest technical information:
 * codec/container, sample rate, bit depth (read from FLAC/WAV/ALAC headers) and bitrate.
 *
 * Nothing here modifies the file or the playback path — it only reads metadata.
 */
@Singleton
class AudioFormatProbe @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    companion object {
        private val LOSSLESS = setOf(
            "audio/flac", "audio/wav", "audio/x-wav", "audio/vnd.wave",
            "audio/alac", "audio/ape", "audio/x-ms-wma", "audio/aiff",
        )
        private const val HEADER_READ_BYTES = 128 * 1024
    }

    fun probe(uri: Uri, sizeBytes: Long = 0L, durationMs: Long = 0L): AudioInfo {
        var mime: String? = null
        var sampleRate: Int? = null
        var channels: Int? = null
        var bitrate: Int? = null

        // --- 1. MediaExtractor: container + codec level information -------------
        try {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i) ?: continue
                    val trackMime = format.getString(MediaFormat.KEY_MIME) ?: continue
                    if (!trackMime.startsWith("audio/")) continue
                    mime = trackMime
                    sampleRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE)
                    channels = format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT)
                    bitrate = format.intOrNull(MediaFormat.KEY_BIT_RATE)
                        ?: format.intOrNull("avg-bitrate")
                        ?: format.intOrNull("bitrate")
                    break
                }
            } finally {
                runCatching { extractor.release() }
            }
        } catch (_: Throwable) {
            // Unsupported/corrupt file: fall back to MediaMetadataRetriever below.
        }

        // --- 2. MediaMetadataRetriever fallback --------------------------------
        if (sampleRate == null || bitrate == null || channels == null) {
            try {
                MediaMetadataRetriever().use { retriever ->
                    retriever.setDataSource(context, uri)
                    if (sampleRate == null) {
                        sampleRate = retriever
                            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                            ?.toIntOrNull()
                    }
                    if (bitrate == null) {
                        bitrate = retriever
                            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                            ?.toIntOrNull()
                    }
                    if (mime == null) {
                        mime = retriever
                            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                    }
                }
            } catch (_: Throwable) {
                // ignore: we still render whatever we managed to read
            }
        }

        val resolvedMime = mime ?: guessMimeFromUri(uri)
        val header = readContainerHeader(uri, resolvedMime)

        // --- 3. Lossless files: derive bitrate from the actual byte size --------
        var computed = false
        val resolvedBitrate = when {
            bitrate != null && bitrate > 0 -> bitrate
            durationMs > 0 && sizeBytes > 0 -> {
                computed = true
                ((sizeBytes * 8) / (durationMs / 1000.0)).toInt().coerceAtLeast(1)
            }
            else -> null
        }

        val lossless = isLossless(resolvedMime, header.formatLabel)

        return AudioInfo(
            formatLabel = header.formatLabel,
            codecMime = mime,
            lossless = lossless,
            sampleRateHz = header.sampleRate ?: sampleRate,
            bitDepth = header.bitDepth,
            channelCount = header.channelCount ?: channels,
            bitrateKbps = resolvedBitrate?.let { (it / 1000).coerceAtLeast(1) },
            bitrateComputed = computed,
            containerMime = resolvedMime,
        )
    }

    private data class HeaderInfo(
        val formatLabel: String,
        val sampleRate: Int? = null,
        val bitDepth: Int? = null,
        val channelCount: Int? = null,
    )

    /**
     * Reads bit depth / sample rate straight from the container header.
     * This is the only trustworthy source for lossless files: decoders do not
     * expose PCM bit depth through MediaFormat.
     */
    private fun readContainerHeader(uri: Uri, mime: String?): HeaderInfo {
        val bytes = readPrefix(uri) ?: return HeaderInfo(labelFor(mime, uri))
        return when {
            mime == "audio/flac" || bytes.startsWithAscii("fLaC") ->
                parseFlac(bytes) ?: HeaderInfo("FLAC")
            mime?.startsWith("audio/wav") == true || mime == "audio/x-wav" ||
                bytes.regionMatches(0, "RIFF", 0, 4) && bytes.regionMatches(8, "WAVE", 0, 4) ->
                parseWav(bytes) ?: HeaderInfo("WAV")
            mime == "audio/mp4" || mime == "audio/alac" ->
                parseAlacFromMpeg4(bytes) ?: HeaderInfo(labelFor(mime, uri))
            else -> HeaderInfo(labelFor(mime, uri))
        }
    }

    private fun parseFlac(bytes: ByteArray): HeaderInfo? {
        // Skip a possible ID3v2 tag, then locate the STREAMINFO block.
        val magic = bytes.indexOfAscii("fLaC", 0)
        if (magic < 0 || magic + 26 > bytes.size) return null
        // "fLaC" (4) + metadata block header (4) + STREAMINFO:
        //   min/max block size (4) + min/max frame size (6) = 10 bytes, then 8 packed bytes:
        //   sample rate (20) | channels-1 (3) | bits-1 (5) | total samples (36)
        var packed = 0L
        for (i in (magic + 18) until (magic + 26)) {
            packed = (packed shl 8) or (bytes[i].toLong() and 0xFF)
        }
        val sampleRate = ((packed ushr 44) and 0xFFFFF).toInt()
        val channels = (((packed ushr 41) and 0x7).toInt()) + 1
        val bitDepth = (((packed ushr 36) and 0x1F).toInt()) + 1
        if (sampleRate !in 1..768_000 || bitDepth !in 4..64) return null
        return HeaderInfo("FLAC", sampleRate, bitDepth, channels)
    }

    private fun parseWav(bytes: ByteArray): HeaderInfo? {
        var offset = 12
        while (offset + 8 <= bytes.size) {
            if (bytes.regionMatches(offset, "fmt ", 0, 4)) {
                val pcmFormat = ((bytes[offset + 8].toInt() and 0xFF)) or
                    ((bytes[offset + 9].toInt() and 0xFF) shl 8)
                val channels = (bytes[offset + 10].toInt() and 0xFF) or
                    ((bytes[offset + 11].toInt() and 0xFF) shl 8)
                val sampleRate = (bytes[offset + 12].toInt() and 0xFF) or
                    ((bytes[offset + 13].toInt() and 0xFF) shl 8) or
                    ((bytes[offset + 14].toInt() and 0xFF) shl 16) or
                    ((bytes[offset + 15].toInt() and 0xFF) shl 24)
                val bitDepth = (bytes[offset + 22].toInt() and 0xFF) or
                    ((bytes[offset + 23].toInt() and 0xFF) shl 8)
                // pcmFormat 1 = PCM, 3 = IEEE float, 6 = A-law, 7 = mu-law
                val label = when (pcmFormat) {
                    1 -> "WAV (PCM)"
                    3 -> "WAV (float)"
                    else -> "WAV"
                }
                return HeaderInfo(label, sampleRate, bitDepth, channels)
            }
            val chunkSize = (bytes[offset + 4].toInt() and 0xFF) or
                ((bytes[offset + 5].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 6].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 7].toInt() and 0xFF) shl 24)
            offset += 8 + chunkSize + (chunkSize and 1)
            if (chunkSize < 0) return null
        }
        return null
    }

    /** ALAC inside MP4: locate the 'alac' box and read ALACSpecificConfig. */
    private fun parseAlacFromMpeg4(bytes: ByteArray): HeaderInfo? {
        val magic = bytes.indexOfAscii("alac", 0)
        if (magic < 0 || magic + 16 > bytes.size) return null
        val bitDepth = bytes[magic + 5].toInt() and 0xFF
        val channels = bytes[magic + 9].toInt() and 0xFF
        val sampleRate = ((bytes[magic + 12].toInt() and 0xFF) shl 24) or
            ((bytes[magic + 13].toInt() and 0xFF) shl 16) or
            ((bytes[magic + 14].toInt() and 0xFF) shl 8) or
            (bytes[magic + 15].toInt() and 0xFF)
        if (bitDepth !in 4..64 || sampleRate !in 1..768_000) return null
        return HeaderInfo("ALAC (M4A)", sampleRate, bitDepth, channels)
    }

    private fun readPrefix(uri: Uri): ByteArray? = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(HEADER_READ_BYTES)
            var read = 0
            while (read < buffer.size) {
                val n = input.read(buffer, read, buffer.size - read)
                if (n <= 0) break
                read += n
            }
            if (read > 0) buffer.copyOf(read) else null
        }
    } catch (_: Throwable) {
        null
    }

    private fun isLossless(mime: String?, label: String): Boolean {
        if (mime != null && mime in LOSSLESS) return true
        val l = label.lowercase()
        return l.contains("flac") || l.contains("wav") || l.contains("alac") ||
            l.contains("pcm") || l.contains("ape") || l.contains("aiff")
    }

    private fun labelFor(mime: String?, uri: Uri): String {
        val ext = uri.lastPathSegment?.substringAfterLast('.', "")?.uppercase() ?: ""
        return when {
            mime == "audio/mpeg" -> if (ext == "MP3") "MP3" else "MP3/AAC"
            mime == "audio/mp4a-latm" -> if (ext == "ALAC") "ALAC (M4A)" else if (ext == "M4A" || ext == "MP4") "M4A (AAC)" else "AAC"
            mime == "audio/alac" -> "ALAC"
            mime == "audio/ogg" || mime == "audio/vorbis" -> "OGG Vorbis"
            mime == "audio/opus" -> "OPUS"
            mime == "audio/flac" -> "FLAC"
            mime?.startsWith("audio/wav") == true -> "WAV"
            mime == "audio/aac" -> "AAC"
            mime == "audio/mp4" -> if (ext == "M4A" || ext == "MP4") "M4A" else "MP4"
            ext.isNotEmpty() -> ext
            else -> mime?.substringAfter('/')?.uppercase() ?: "SCONOSCIUTO"
        }
    }

    private fun guessMimeFromUri(uri: Uri): String? {
        val ext = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase() ?: return null
        return when (ext) {
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "mp3" -> "audio/mpeg"
            "aac" -> "audio/aac"
            "m4a" -> "audio/mp4"
            "mp4" -> "audio/mp4"
            "ogg", "oga" -> "audio/ogg"
            "opus" -> "audio/opus"
            "alac" -> "audio/alac"
            else -> null
        }
    }

    private fun MediaFormat.intOrNull(key: String): Int? =
        try {
            if (containsKey(key)) getInteger(key) else null
        } catch (_: Throwable) {
            null
        }
}

/* ------------------------------------------------------------------ */
/* Small byte helpers                                                  */
/* ------------------------------------------------------------------ */

private fun ByteArray.startsWithAscii(text: String): Boolean {
    if (size < text.length) return false
    for (i in text.indices) if (this[i] != text[i].code.toByte()) return false
    return true
}

private fun ByteArray.regionMatches(thisOffset: Int, other: String, otherOffset: Int, length: Int): Boolean {
    if (thisOffset + length > size || otherOffset + length > other.length) return false
    for (i in 0 until length) {
        if (this[thisOffset + i] != other[otherOffset + i].code.toByte()) return false
    }
    return true
}

private fun ByteArray.indexOfAscii(text: String, fromIndex: Int): Int {
    if (text.isEmpty() || size < text.length) return -1
    outer@ for (i in fromIndex..size - text.length) {
        for (j in text.indices) {
            if (this[i + j] != text[j].code.toByte()) continue@outer
        }
        return i
    }
    return -1
}
