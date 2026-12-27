package com.magma.player.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun `formats milliseconds into m ss and h mm ss`() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:05", formatDuration(5_000))
        assertEquals("1:00", formatDuration(60_000))
        assertEquals("1:05", formatDuration(65_000))
        assertEquals("10:00", formatDuration(600_000))
        assertEquals("1:00:00", formatDuration(3_600_000))
        assertEquals("2:03:04", formatDuration(7_384_000))
    }

    @Test
    fun `remaining time is clamped to zero`() {
        assertEquals("-0:00", formatRemaining(60_000, 50_000))
        assertEquals("-0:40", formatRemaining(20_000, 60_000))
        assertEquals("-1:00", formatRemaining(0, 60_000))
    }

    @Test
    fun `file sizes use binary units`() {
        assertEquals("-", formatFileSize(0))
        assertEquals("512 B", formatFileSize(512))
        assertEquals("1 KB", formatFileSize(1024))
        assertEquals("1.5 MB", formatFileSize(1_572_864))
        assertEquals("1.00 GB", formatFileSize(1_073_741_824))
    }

    @Test
    fun `bitrate formatting`() {
        assertEquals("-", formatBitrate(0))
        assertEquals("320 kbps", formatBitrate(320))
        assertEquals("1.4 Mbps", formatBitrate(1411))
    }

    @Test
    fun `sample rate formatting`() {
        assertEquals("-", formatSampleRate(null))
        assertEquals("-", formatSampleRate(0))
        assertEquals("44.1 kHz", formatSampleRate(44_100))
        assertEquals("48 kHz", formatSampleRate(48_000))
        assertEquals("96 kHz", formatSampleRate(96_000))
        assertEquals("192 kHz", formatSampleRate(192_000))
    }

    @Test
    fun `bit depth formatting`() {
        assertEquals("-", formatBitDepth(null))
        assertEquals("-", formatBitDepth(0))
        assertEquals("16 bit", formatBitDepth(16))
        assertEquals("24 bit", formatBitDepth(24))
        assertEquals("32 bit", formatBitDepth(32))
    }

    @Test
    fun `channel count formatting`() {
        assertEquals("-", formatChannels(null))
        assertEquals("Mono", formatChannels(1))
        assertEquals("Stereo", formatChannels(2))
        assertEquals("5.1", formatChannels(6))
        assertEquals("7.1", formatChannels(8))
        assertEquals("3 canali", formatChannels(3))
    }

    @Test
    fun `progress helpers are inverses`() {
        val progress = progressOf(30_000, 120_000)
        assertEquals(0.25f, progress, 0.0001f)
        assertEquals(30_000L, msFromProgress(progress, 120_000))
        assertEquals(0f, progressOf(0, 0), 0f)
        assertEquals(0L, msFromProgress(0.5f, 0))
        assertEquals(120_000L, msFromProgress(2f, 120_000))
    }
}
