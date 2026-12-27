package com.magma.player.player

import com.magma.player.data.model.Track

enum class TurntableIntent {
    START, STOP;

    companion object {
        internal fun next(pending: TurntableIntent?, playWhenReady: Boolean): TurntableIntent =
            if ((pending == START) || (pending == null && playWhenReady)) STOP else START
    }
}

enum class TurntablePhase { IDLE, STARTING, PLAYING, STOPPING, CHANGING, BUFFERING, ERROR }

data class TurntablePlayback(
    val hasTrack: Boolean = false,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val readyToPlay: Boolean = playing,
    val error: Boolean = false,
    val pending: TurntableIntent? = null,
) {
    val offersPause: Boolean
        get() = !error && (pending == TurntableIntent.START ||
            (pending == null && (playing || (buffering && readyToPlay))))

    fun phase(changing: Boolean = false): TurntablePhase = when {
        !hasTrack -> TurntablePhase.IDLE
        error -> TurntablePhase.ERROR
        changing -> TurntablePhase.CHANGING
        pending == TurntableIntent.STOP -> TurntablePhase.STOPPING
        buffering -> TurntablePhase.BUFFERING
        pending == TurntableIntent.START -> TurntablePhase.STARTING
        playing -> TurntablePhase.PLAYING
        else -> TurntablePhase.IDLE
    }
}

data class QueueEntry(val id: Long, val track: Track)

data class QueueRemoval internal constructor(
    internal val generation: Long,
    internal val entry: QueueEntry,
    internal val previousId: Long?,
    internal val nextId: Long?,
    internal val oldIndex: Int,
) {
    internal fun insertionIndex(ids: List<Long>): Int {
        val next = nextId?.let(ids::indexOf) ?: -1
        if (next >= 0) return next
        val previous = previousId?.let(ids::indexOf) ?: -1
        return if (previous >= 0) previous + 1 else oldIndex.coerceIn(0, ids.size)
    }
}
