package com.magma.player.audio

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal class BeatEnvelope(private val pulses: ByteArray, private val stepMs: Long) {
    fun at(positionMs: Long): Float {
        if (positionMs < 0 || pulses.isEmpty()) return 0f
        val bin = positionMs / stepMs
        if (bin >= pulses.size) return 0f
        val index = bin.toInt()
        val fraction = (positionMs % stepMs).toFloat() / stepMs
        val from = (pulses[index].toInt() and 255) / 255f
        val to = ((pulses.getOrNull(index + 1)?.toInt() ?: 0) and 255) / 255f
        return from + (to - from) * fraction
    }

    val size: Int get() = pulses.size
}

/**
 * Builds a timestamped onset envelope from short windows of actual PCM.
 * Two low-pass states isolate the kick range and a broadband component
 * preserves sharp transients when there is little bass in the recording.
 */
internal class BeatAccumulator(durationMs: Long) {
    private val stepMs = maxOf(14L, (durationMs + 279_999L) / 280_000L)
    private val stepUs = stepMs * 1_000L
    private var pulses = ByteArray(2048)
    private var current = 0
    private var count = 0
    private var bassEnergy = 0f
    private var wideEnergy = 0f
    private var low = 0f
    private var floor = 0f
    private var lowGain = 0f
    private var floorGain = 0f
    private var fast = 0f
    private var smoothed = 0f
    private var previous = 0f
    private var noise = .002f
    private var response = 0f
    private var lastOnset = -20

    fun sampleRate(rate: Int) {
        lowGain = (1 - exp(-2 * Math.PI * 155 / rate)).toFloat()
        floorGain = (1 - exp(-2 * Math.PI * 34 / rate)).toFloat()
    }

    fun sample(timeUs: Long, amplitude: Float) {
        val bin = (timeUs / stepUs).coerceIn(0, MAX_BINS).toInt()
        if (bin < current || bin == MAX_BINS.toInt()) return
        if (bin > current) {
            finishBin()
            if (bin >= pulses.size) pulses = pulses.copyOf(maxOf(bin + 1, pulses.size * 2))
            if (bin - current > 1) {
                val held = minOf(bin - current - 1, 24)
                for (offset in 1..held) {
                    response *= .83f
                    pulses[current + offset] = intensity()
                }
                if (bin - current > held + 1) {
                    response = 0f
                    low = 0f
                    floor = 0f
                }
            }
            current = bin
        }
        low += (amplitude - low) * lowGain
        floor += (low - floor) * floorGain
        val bass = low - floor
        bassEnergy += bass * bass
        wideEnergy += amplitude * amplitude
        count++
    }

    fun snapshot(complete: Boolean): BeatEnvelope {
        if (complete && count > 0) {
            finishBin()
            current++
        }
        return BeatEnvelope(pulses.copyOf(current), stepMs)
    }

    private fun finishBin() {
        val divisor = count.coerceAtLeast(1)
        val energy = .78f * sqrt(bassEnergy / divisor) + .22f * sqrt(wideEnergy / divisor)
        smoothed += (energy - smoothed) * .46f
        val level = smoothed
        val rise = max(0f, level - previous) * .55f + max(0f, level - fast) * .45f
        val threshold = maxOf(.0032f, noise * 2.65f, fast * .135f)
        if (rise > threshold && (current - lastOnset) * stepMs >= 114L) {
            val strength = .42f + .56f * (rise / (rise + threshold * 1.8f))
            response = max(response, strength)
            lastOnset = current
        }
        pulses[current] = intensity()
        response *= exp(-stepMs / 112f)
        noise += (rise - noise) * if (rise > threshold) .023f else .077f
        fast += (level - fast) * if (level > fast) .43f else .14f
        previous = level
        count = 0
        bassEnergy = 0f
        wideEnergy = 0f
    }

    private fun intensity(): Byte = (response.coerceIn(0f, 1f) * 255f).roundToInt().toByte()

    private companion object {
        const val MAX_BINS = 360_000L
    }
}

