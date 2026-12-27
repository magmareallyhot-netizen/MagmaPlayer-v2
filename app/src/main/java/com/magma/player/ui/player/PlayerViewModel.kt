package com.magma.player.ui.player

import androidx.lifecycle.ViewModel
import com.magma.player.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * Shared façade over [PlaybackController] for the UI layer.
 * Every screen observes the same underlying StateFlows, so state stays
 * consistent between the mini player, the Now Playing screen and the service.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    val controller: PlaybackController,
) : ViewModel() {

    val currentTrack = controller.currentTrack
    val isPlaying = controller.isPlaying
    val positionMs = controller.positionMs
    val durationMs = controller.durationMs
    val queue = controller.queue
    val shuffle = controller.shuffle
    val repeatMode = controller.repeatMode
    val buffering = controller.buffering

    fun togglePlayPause() = controller.togglePlayPause()
    fun next() = controller.next()
    fun previous() = controller.previous()
    fun seekTo(ms: Long) = controller.seekTo(ms)
    fun seekBy(deltaMs: Long) = controller.seekBy(deltaMs)
    fun toggleShuffle() = controller.toggleShuffle()
    fun cycleRepeat() = controller.cycleRepeatMode()
    fun playFromQueue(entryId: Long) = controller.playFromQueue(entryId)
    fun moveQueueItem(from: Long, to: Long) = controller.moveQueueItem(from, to)
    fun removeQueueItem(entryId: Long) = controller.removeQueueItem(entryId)
    fun clearQueue() = controller.clearQueue()
    fun playAll(tracks: List<com.magma.player.data.model.Track>, index: Int = 0) =
        controller.playAll(tracks, index)
}
