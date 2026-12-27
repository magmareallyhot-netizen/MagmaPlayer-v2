package com.magma.player.player

import com.magma.player.data.model.Track
import com.magma.player.data.model.TrackSource
import org.junit.Assert.*
import org.junit.Test

class TurntablePlaybackTest {
    @Test fun rapidTapsReverseThePendingIntentEvenBeforeMedia3Changes() {
        var pending: TurntableIntent? = null
        repeat(20) { pending = TurntableIntent.next(pending, playWhenReady = false) }
        assertEquals(TurntableIntent.STOP, pending)
        assertEquals(TurntableIntent.START, TurntableIntent.next(pending, playWhenReady = true))
    }

    @Test fun bufferingAndErrorsLiftTheArmWhileExternalPlaybackControlsTheStablePose() {
        val external = TurntablePlayback(hasTrack = true, playing = true)
        assertEquals(TurntablePhase.PLAYING, external.phase())
        assertEquals(TurntablePhase.CHANGING, external.phase(changing = true))
        assertEquals(TurntablePhase.ERROR, external.copy(error = true).phase(changing = true))
        assertEquals(TurntablePhase.BUFFERING, external.copy(playing = false, buffering = true).phase())
        assertEquals(TurntablePhase.IDLE, external.copy(playing = false).phase())
        assertEquals(TurntablePhase.STOPPING, external.copy(pending = TurntableIntent.STOP).phase())
    }

    @Test fun undoUsesStableNeighbourIdsAfterReorderingOrRemoval() {
        val track = Track("content://test/1", "Test", "", "", 0L, 0L, 0, 0, 0L, 0L, null, TrackSource.DOCUMENTS, null)
        val removal = QueueRemoval(2L, QueueEntry(9L, track), 1L, 4L, 2)
        assertEquals(1, removal.insertionIndex(listOf(8L, 4L, 1L)))
        assertEquals(2, removal.insertionIndex(listOf(8L, 1L)))
        assertEquals(1, removal.insertionIndex(listOf(8L)))
        assertEquals(0, removal.insertionIndex(emptyList()))
    }
}
