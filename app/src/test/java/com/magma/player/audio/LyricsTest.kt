package com.magma.player.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTest {
    @Test fun readsTimedLinesInOrder() {
        val lyrics = parseLyrics("[ar:Someone]\r\n[offset:+500]\r\n[00:10.5][00:02.50]chorus\r\n[01:00:250]<01:00.25>last <01:01.00>words\r\n[00:20]\r\n")!!
        assertTrue(lyrics.synced)
        assertEquals(listOf(2_000L, 10_000L, 19_500L, 59_750L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("chorus", "chorus", "", "last words"), lyrics.lines.map { it.text })
        assertEquals(-1, lyrics.lineAt(1_999))
        assertEquals(1, lyrics.lineAt(10_000))
        assertEquals(3, lyrics.lineAt(900_000))
    }

    @Test fun keepsPlainTextAndRejectsNothing() {
        val lyrics = parseLyrics("\n[Chorus]\nhello\n\nworld\n")!!
        assertFalse(lyrics.synced)
        assertEquals(listOf("[Chorus]", "hello", "", "world"), lyrics.lines.map { it.text })
        assertEquals(-1, lyrics.lineAt(5_000))
        assertNull(parseLyrics("[ar:Someone]\n\n"))
        assertNull(parseLyrics("[00:01.00]\n[00:02.00]"))
    }

    @Test fun decodesCommonEncodings() {
        assertEquals("perché", decodeLyricsText("perché".toByteArray()))
        assertEquals("perché", decodeLyricsText("perché".toByteArray(Charsets.ISO_8859_1)))
        assertEquals("運命", decodeLyricsText("運命".toByteArray(Charsets.UTF_16)))
    }

    @Test fun readsId3Frames() {
        val head = byteArrayOf(1) + "jpn".toByteArray()
        val end = byteArrayOf(0, 0)
        assertEquals("運命", readUslt(head + end + "運命".toByteArray(Charsets.UTF_16))!!.lines.single().text)

        val sylt = byteArrayOf(3) + "eng".toByteArray() + byteArrayOf(2, 1, 0) +
            "\nHel".toByteArray() + byteArrayOf(0, 0, 0, 3, -24) +
            "lo".toByteArray() + byteArrayOf(0, 0, 0, 5, 0) +
            "\nbye".toByteArray() + byteArrayOf(0, 0, 0, 7, -48)
        assertEquals(listOf(LyricLine(1_000, "Hello"), LyricLine(2_000, "bye")), readSylt(sylt)!!.lines)
        assertNull(readSylt(sylt.copyOf(9)))
        assertNull(readUslt(ByteArray(2)))
    }
}
