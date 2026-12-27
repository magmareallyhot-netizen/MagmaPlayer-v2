package com.magma.player.ui.screens

import android.net.Uri
import com.magma.player.audio.Lyrics
import com.magma.player.audio.LyricsStore
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.withContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magma.player.audio.AudioCapabilityDetector
import com.magma.player.audio.AudioFormatProbe
import com.magma.player.data.model.AudioInfo
import com.magma.player.data.model.DeviceAudioCapability
import com.magma.player.data.model.Track
import com.magma.player.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    val controller: PlaybackController,
    private val probe: AudioFormatProbe,
    private val capabilityDetector: AudioCapabilityDetector,
    private val lyricsStore: LyricsStore,
) : ViewModel() {

    val currentTrack = controller.currentTrack
    val isPlaying = controller.isPlaying
    val positionMs = controller.positionMs
    val durationMs = controller.durationMs
    val queue = controller.queue
    val activeEntry = controller.activeEntry
    val turntable = controller.turntable
    val slowVinyl = controller.slowVinyl
    val shuffle = controller.shuffle
    val repeatMode = controller.repeatMode
    val buffering = controller.buffering

    private val _audioInfo = MutableStateFlow<AudioInfo?>(null)
    val audioInfo: StateFlow<AudioInfo?> = _audioInfo.asStateFlow()

    private val _capability = MutableStateFlow<DeviceAudioCapability?>(null)
    val capability: StateFlow<DeviceAudioCapability?> = _capability.asStateFlow()

    private val _lyrics = MutableStateFlow<Lyrics?>(null)
    /** Null while loading, [Lyrics.None] when the song has no lyrics on this phone. */
    val lyrics: StateFlow<Lyrics?> = _lyrics.asStateFlow()

    private val _probing = MutableStateFlow(false)
    val probing: StateFlow<Boolean> = _probing.asStateFlow()

    init {
        // Re-probe whenever the track changes.
        viewModelScope.launch {
            currentTrack.collectLatest { track -> probeTrack(track) }
        }
        viewModelScope.launch {
            currentTrack.distinctUntilChangedBy { it?.uri }.collectLatest { track ->
                _lyrics.value = null
                if (track != null) _lyrics.value = withContext(Dispatchers.IO) { lyricsStore.load(track) } ?: Lyrics.None
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { capabilityDetector.detect() }
                .onSuccess { _capability.value = it }
        }
    }

    fun reprobe() {
        viewModelScope.launch { probeTrack(currentTrack.value) }
    }

    /** Saves the picked file as the lyrics of [track]; [onRejected] runs when it holds none. */
    fun importLyrics(track: Track, picked: Uri, onRejected: () -> Unit) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) { lyricsStore.import(track, picked) }
            if (added == null) onRejected()
            else if (currentTrack.value?.uri == track.uri) _lyrics.value = added
        }
    }

    private suspend fun probeTrack(track: Track?) {
        if (track == null) {
            _audioInfo.value = null
            return
        }
        _probing.value = true
        val info = kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                probe.probe(
                    uri = android.net.Uri.parse(track.uri),
                    sizeBytes = track.sizeBytes,
                    durationMs = track.durationMs,
                )
            }.getOrNull()
        }
        _audioInfo.value = info
        _probing.value = false
    }

    fun togglePlayPause() = controller.toggleTurntable()
    fun next() = controller.next()
    fun skipToPreviousTrack() = controller.skipToPreviousTrack()
    fun previous() = controller.previous()
    fun seekTo(ms: Long) = controller.seekTo(ms)
    fun toggleShuffle() = controller.toggleShuffle()
    fun cycleRepeat() = controller.cycleRepeatMode()
    fun playFromQueue(entryId: Long) = controller.playFromQueue(entryId)
    fun removeQueueItem(entryId: Long) = controller.removeQueueItem(entryId)
    fun restoreQueueItem(removal: com.magma.player.player.QueueRemoval) = controller.restoreQueueItem(removal)
    fun moveQueueItem(from: Long, to: Long) = controller.moveQueueItem(from, to)
    fun clearQueue() = controller.clearQueue()
}
