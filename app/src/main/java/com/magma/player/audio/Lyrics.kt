package com.magma.player.audio

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** [timeMs] is null when the text carries no timing. */
data class LyricLine(val timeMs: Long?, val text: String)

data class Lyrics(val lines: List<LyricLine>) {
    val synced: Boolean get() = lines.firstOrNull()?.timeMs != null

    /** Line being sung at [positionMs], or -1 before the first one. */
    fun lineAt(positionMs: Long): Int = lines.indexOfLast { (it.timeMs ?: Long.MAX_VALUE) <= positionMs }

    companion object {
        val None = Lyrics(emptyList())
    }
}

private val TIME = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
private val WORD_TIME = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
private val HEADER = Regex("""\[(?:ar|ti|al|au|by|la|length|offset|re|tool|ve|id|#)\s*:(.*)]""", RegexOption.IGNORE_CASE)
private val OFFSET = Regex("""\[offset\s*:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)

/** Reads LRC, or plain text when there are no time stamps. Returns null when nothing can be shown. */
fun parseLyrics(source: String): Lyrics? {
    val offset = OFFSET.find(source)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    val timed = ArrayList<LyricLine>()
    val plain = ArrayList<LyricLine>()
    source.removePrefix("\uFEFF").lineSequence().map(String::trim).forEach { raw ->
        if (HEADER.matches(raw)) return@forEach
        var rest = raw
        val times = ArrayList<Long>(1)
        while (true) {
            val stamp = TIME.matchAt(rest, 0) ?: break
            val (minutes, seconds, fraction) = stamp.destructured
            times += minutes.toLong() * 60_000 + seconds.toLong() * 1_000 + fraction.padEnd(3, '0').toLong()
            rest = rest.substring(stamp.range.last + 1).trimStart()
        }
        val text = rest.replace(WORD_TIME, "").trim()
        // A positive offset means the words should appear sooner.
        times.forEach { timed += LyricLine((it - offset).coerceAtLeast(0), text) }
        if (times.isEmpty()) plain += LyricLine(null, text)
    }
    if (timed.any { it.text.isNotEmpty() }) return Lyrics(timed.sortedBy { it.timeMs })
    return Lyrics(plain.dropWhile { it.text.isEmpty() }.dropLastWhile { it.text.isEmpty() })
        .takeIf { it.lines.isNotEmpty() }
}

/** Text files come as UTF-8, UTF-16 with a mark, or the old Windows encoding. */
fun decodeLyricsText(bytes: ByteArray): String = when {
    bytes.size >= 2 && (bytes[0] to bytes[1]).let { it == (0xFF.toByte() to 0xFE.toByte()) || it == (0xFE.toByte() to 0xFF.toByte()) } ->
        String(bytes, Charsets.UTF_16)
    else -> try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: java.nio.charset.CharacterCodingException) {
        String(bytes, Charset.forName("windows-1252"))
    }
}

/** Body of an ID3 USLT frame: encoding, language, description, text. */
internal fun readUslt(frame: ByteArray): Lyrics? {
    if (frame.size < 5) return null
    val start = textEnd(frame, 4, frame[0].toInt()).second
    return parseLyrics(id3Text(frame, start, frame.size, frame[0].toInt()))
}

/** Body of an ID3 SYLT frame: like USLT, but every piece of text is followed by its time. */
internal fun readSylt(frame: ByteArray): Lyrics? {
    // shortcut: only millisecond times (format 2); times in MPEG frames are ignored until a file needs them.
    if (frame.size < 7 || frame[4].toInt() != 2) return null
    val encoding = frame[0].toInt()
    var at = textEnd(frame, 6, encoding).second
    val pieces = ArrayList<Pair<Long, String>>()
    while (at < frame.size) {
        val (end, next) = textEnd(frame, at, encoding)
        if (next + 4 > frame.size) break
        pieces += (ByteBuffer.wrap(frame, next, 4).int.toLong() and 0xFFFFFFFFL) to id3Text(frame, at, end, encoding)
        at = next + 4
    }
    // Karaoke files store syllables and mark each new line with a line break.
    val syllables = pieces.any { '\n' in it.second }
    val lines = ArrayList<LyricLine>()
    pieces.forEach { (time, text) ->
        if (syllables && lines.isNotEmpty() && !text.startsWith("\n")) {
            lines[lines.lastIndex] = lines.last().let { it.copy(text = it.text + text) }
        } else lines += LyricLine(time, text)
    }
    return lines.map { it.copy(text = it.text.trim()) }.sortedBy { it.timeMs }
        .takeIf { all -> all.any { it.text.isNotEmpty() } }?.let(::Lyrics)
}

/** Where the text starting at [from] stops, and where the data after its terminator begins. */
private fun textEnd(data: ByteArray, from: Int, encoding: Int): Pair<Int, Int> {
    val width = if (encoding == 1 || encoding == 2) 2 else 1
    var at = from
    while (at + width <= data.size) {
        if (data[at].toInt() == 0 && data[at + width - 1].toInt() == 0) return at to at + width
        at += width
    }
    return data.size to data.size
}

private fun id3Text(data: ByteArray, from: Int, to: Int, encoding: Int): String {
    val bytes = data.copyOfRange(from.coerceAtMost(to), to)
    return when (encoding) {
        1 -> String(bytes, Charsets.UTF_16)
        2 -> String(bytes, Charsets.UTF_16BE)
        3 -> String(bytes, Charsets.UTF_8)
        else -> String(bytes, Charsets.ISO_8859_1)
    }.removePrefix("\uFEFF")
}
