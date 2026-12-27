package com.magma.player.player

import kotlin.math.ln
import kotlin.math.roundToInt

internal data class ReferenceEqPreset(val id: String, val label: String, val gainsDb: List<Double>) {
    fun levels(frequencies: List<Int>, minimum: Int, maximum: Int): List<Int> =
        frequencies.map { center ->
            val upper = VLC_CENTERS.indexOfFirst { it >= center }
            val gain = when {
                upper == 0 -> gainsDb.first()
                upper < 0 -> gainsDb.last()
                else -> {
                    val lower = upper - 1
                    val from = VLC_CENTERS[lower].toDouble()
                    val to = VLC_CENTERS[upper].toDouble()
                    val fraction = ln(center / from) / ln(to / from)
                    gainsDb[lower] + (gainsDb[upper] - gainsDb[lower]) * fraction
                }
            }
            (gain * 100).roundToInt().coerceIn(minimum, maximum)
        }

    companion object {
        const val PREFIX = "vlc:"
        private val VLC_CENTERS = listOf(60, 170, 310, 600, 1000, 3000, 6000, 12000, 14000, 16000)

        fun parse(lines: Sequence<String>): List<ReferenceEqPreset> = lines.mapNotNull { line ->
            if (line.isBlank() || line.startsWith('#')) return@mapNotNull null
            val columns = line.split(',')
            if (columns.size != VLC_CENTERS.size + 3) return@mapNotNull null
            val points = columns.drop(3).mapNotNull(String::toDoubleOrNull)
            if (points.size != VLC_CENTERS.size || points.any { !it.isFinite() }) return@mapNotNull null
            ReferenceEqPreset(PREFIX + columns[0], columns[1], points)
        }.toList()
    }
}

