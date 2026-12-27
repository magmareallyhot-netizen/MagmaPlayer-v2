package com.magma.player.util

import java.util.Locale
import kotlin.math.roundToInt

/** 65_000 -> "1:05" */
fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

/** 65_000 -> "-1:05" (Now Playing remaining time, never negative). */
fun formatRemaining(positionMs: Long, durationMs: Long): String {
    val remaining = (durationMs - positionMs).coerceAtLeast(0L)
    return "-${formatDuration(remaining)}"
}

/** 1411 -> "1411 kbps", 128000-ish inputs are already kbps. */
fun formatBitrate(kbps: Int): String = when {
    kbps <= 0 -> "-"
    kbps >= 1000 -> String.format(Locale.US, "%.1f Mbps", kbps / 1000.0)
    else -> "$kbps kbps"
}

/** 96000 -> "96 kHz", 44100 -> "44.1 kHz". */
fun formatSampleRate(hz: Int?): String = when {
    hz == null || hz <= 0 -> "-"
    hz % 1000 == 0 -> "${hz / 1000} kHz"
    else -> String.format(Locale.US, "%.1f kHz", hz / 1000.0)
}

/** 16 -> "16 bit". */
fun formatBitDepth(bits: Int?): String = bits?.takeIf { it > 0 }?.let { "$it bit" } ?: "-"

/** 1 -> "Mono", 2 -> "Stereo", 6 -> "5.1", else "n canali". */
fun formatChannels(count: Int?): String = when {
    count == null || count <= 0 -> "-"
    count == 1 -> "Mono"
    count == 2 -> "Stereo"
    count == 6 -> "5.1"
    count == 8 -> "7.1"
    else -> "$count canali"
}

/** Human readable file size with binary units. */
fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "-"
    val kb = bytes / 1024.0
    return when {
        kb < 1 -> "$bytes B"
        kb < 1024 -> String.format(Locale.US, "%.0f KB", kb)
        kb < 1024 * 1024 -> String.format(Locale.US, "%.1f MB", kb / 1024.0)
        else -> String.format(Locale.US, "%.2f GB", kb / 1024.0 / 1024.0)
    }
}

/** Progress in 0..1 for sliders. */
fun progressOf(positionMs: Long, durationMs: Long): Float =
    if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

fun msFromProgress(progress: Float, durationMs: Long): Long =
    (progress.coerceIn(0f, 1f) * durationMs).roundToInt().toLong()
