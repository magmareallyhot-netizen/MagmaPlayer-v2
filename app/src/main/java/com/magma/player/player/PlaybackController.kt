package com.magma.player.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.magma.player.data.model.Track
import com.magma.player.data.repository.MusicLibraryRepository
import com.magma.player.data.repository.PrefsStore
import com.magma.player.data.repository.RecentRepository
import com.magma.player.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import com.magma.player.widget.MagmaMusicWidget
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thin, testable facade over the shared ExoPlayer instance.
 *
 * Everything the UI needs is exposed as immutable StateFlows, so Compose
 * recomposes only when something actually changes.
 */
@Singleton
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
class PlaybackController @Inject constructor(
    private val player: ExoPlayer,
    @ApplicationContext private val context: Context,
    private val library: MusicLibraryRepository,
    private val recentRepository: RecentRepository,
    private val prefs: PrefsStore,
    @ApplicationScope private val scope: CoroutineScope,
) {

    private val _queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    val queue: StateFlow<List<QueueEntry>> = _queue.asStateFlow()
    private val _activeEntry = MutableStateFlow<Long?>(null)
    val activeEntry = _activeEntry.asStateFlow()
    private val _turntable = MutableStateFlow(TurntablePlayback())
    val turntable = _turntable.asStateFlow()
    private val _slowVinyl = MutableStateFlow(prefs.slowVinyl)
    val slowVinyl = _slowVinyl.asStateFlow()

    private var nextEntryId = 0L
    private var queueGeneration = 0L
    private var ramp: Job? = null
    private var intent: TurntableIntent? = null
    private var originalVolume: Float? = null
    private var expectedReady = false

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _shuffle = MutableStateFlow(false)
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _buffering = MutableStateFlow(false)
    val buffering: StateFlow<Boolean> = _buffering.asStateFlow()

    private var restoreStarted = false
    private var restoreTask: Job? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                if (intent != null && (
                    (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) && p.playWhenReady != expectedReady) ||
                    events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                    p.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE || p.playerError != null
                )) cancelTurntableTransition()
                if (events.contains(Player.EVENT_TIMELINE_CHANGED)) readQueue()
                if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) onTransition()
                if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
                    _isPlaying.value = p.isPlaying
                    if (!p.isPlaying) persistSession()
                }
                if (events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED)) {
                    _buffering.value = p.playbackState == Player.STATE_BUFFERING
                    if (p.playbackState == Player.STATE_IDLE) persistSession()
                }
                if (events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) {
                    _shuffle.value = p.shuffleModeEnabled
                    persistSession()
                }
                if (events.contains(Player.EVENT_REPEAT_MODE_CHANGED)) {
                    _repeatMode.value = p.repeatMode
                    persistSession()
                }
                syncPosition()
            }
        })

        // Position ticker: cheap and only runs while audio is actually playing.
        scope.launch {
            while (isActive) {
                if (player.isPlaying) syncPosition()
                delay(500)
            }
        }

        restoreSessionIfNeeded()
        scope.launch {
            combine(currentTrack, turntable) { track, state -> track to state.offersPause }
                .distinctUntilChanged().collectLatest { (track, playing) -> MagmaMusicWidget.update(context, track, playing) }
        }
    }

    internal suspend fun awaitRestoredQueue() { restoreTask?.join() }

    /* ------------------------------------------------------------------ */
    /* Queue / transport                                                   */
    /* ------------------------------------------------------------------ */

    fun playAll(tracks: List<Track>, startIndex: Int = 0, startPositionMs: Long = 0L) {
        if (tracks.isEmpty()) return
        val index = startIndex.coerceIn(0, tracks.lastIndex)
        cancelTurntableTransition()
        queueGeneration++
        val entries = tracks.map(::newEntry)
        _queue.value = entries
        player.setMediaItems(entries.map { it.toMediaItem() }, index, startPositionMs)
        player.prepare()
        player.playWhenReady = true
        syncPosition()
        persistSession()
        ensureServiceStarted()
    }

    fun playTrack(track: Track, queue: List<Track> = library.tracks.value) {
        val index = queue.indexOfFirst { it.uri == track.uri }
        if (index < 0) playAll(listOf(track)) else playAll(queue, index)
    }

    fun setSlowVinyl(enabled: Boolean) {
        prefs.slowVinyl = enabled
        _slowVinyl.value = enabled
    }

    fun toggleTurntable() {
        if (player.mediaItemCount == 0) {
            togglePlayPause()
            return
        }
        val target = TurntableIntent.next(intent, player.playWhenReady)
        val currentGain = player.volume
        val baseGain = originalVolume ?: currentGain
        ramp?.cancel()
        ramp = null
        intent = target
        expectedReady = player.playWhenReady
        originalVolume = baseGain
        publishTurntable()
        ramp = scope.launch(start = CoroutineStart.LAZY) {
            if (target == TurntableIntent.START) {
                if (!player.playWhenReady || player.playbackState == Player.STATE_ENDED) {
                    player.volume = 0f
                    delay(175)
                    expectedReady = true
                    if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    player.play()
                    ensureServiceStarted()
                    fadeVolume(0f, baseGain, 180L)
                } else {
                    fadeVolume(currentGain, baseGain, 140L)
                }
            } else {
                if (player.isPlaying) fadeVolume(currentGain, 0f, 230L)
                expectedReady = false
                player.pause()
            }
            finishTurntableTransition()
        }
        ramp?.start()
    }

    private suspend fun fadeVolume(from: Float, to: Float, duration: Long) {
        val steps = 12
        val start = android.os.SystemClock.elapsedRealtime()
        for (step in 1..steps) {
            val due = start + duration * step / steps
            delay((due - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(1L))
            val fraction = step.toFloat() / steps
            player.volume = from + (to - from) * fraction
        }
    }

    internal fun cancelTurntableTransition() {
        if (intent == null) return
        ramp?.cancel()
        finishTurntableTransition()
    }

    private fun finishTurntableTransition() {
        val restore = originalVolume
        intent = null
        originalVolume = null
        ramp = null
        if (restore != null) player.volume = restore
        publishTurntable()
    }

    fun togglePlayPause() {
        cancelTurntableTransition()
        if (player.mediaItemCount == 0) {
            // Nothing loaded yet: start from the library.
            val all = library.tracks.value
            if (all.isNotEmpty()) playAll(all, 0)
            return
        }
        if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
            ensureServiceStarted()
        }
    }

    fun play() {
        cancelTurntableTransition()
        player.play()
        ensureServiceStarted()
    }
    fun pause() {
        cancelTurntableTransition()
        player.pause()
    }

    fun skipToPreviousTrack() {
        cancelTurntableTransition()
        if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() else player.seekTo(0)
    }

    fun next() {
        cancelTurntableTransition()
        if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.seekTo(0)
    }

    fun previous() {
        cancelTurntableTransition()
        // Standard player behaviour: restart the track unless we are near its start.
        if (player.currentPosition > 3_000 || !player.hasPreviousMediaItem()) {
            player.seekTo(0)
        } else {
            player.seekToPreviousMediaItem()
        }
    }

    internal fun positionForDrawing(): Long = player.currentPosition.coerceAtLeast(0L)

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0L))
        syncPosition()
        persistSession()
    }

    fun seekBy(deltaMs: Long) {
        val target = (player.currentPosition + deltaMs).coerceAtLeast(0L)
        player.seekTo(target)
        syncPosition()
    }

    fun toggleShuffle() {
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun playFromQueue(entryId: Long) {
        val index = _queue.value.indexOfFirst { it.id == entryId }
        if (index < 0) return
        cancelTurntableTransition()
        player.seekTo(index, 0L)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.playWhenReady = true
        ensureServiceStarted()
    }

    fun moveQueueItem(entryId: Long, targetId: Long) {
        val entries = _queue.value
        val from = entries.indexOfFirst { it.id == entryId }
        val to = entries.indexOfFirst { it.id == targetId }
        if (from < 0 || to < 0 || from == to) return
        player.moveMediaItem(from, to)
        readQueue()
        syncPosition()
        persistSession()
    }

    fun removeQueueItem(entryId: Long): QueueRemoval? {
        val entries = _queue.value
        val index = entries.indexOfFirst { it.id == entryId }
        if (index < 0) return null
        val removal = QueueRemoval(queueGeneration, entries[index], entries.getOrNull(index - 1)?.id,
            entries.getOrNull(index + 1)?.id, index)
        if (_activeEntry.value == entryId) cancelTurntableTransition()
        player.removeMediaItem(index)
        readQueue()
        if (_queue.value.isEmpty()) prefs.clearQueue() else persistSession()
        syncPosition()
        return removal
    }

    fun restoreQueueItem(removal: QueueRemoval) {
        val entries = _queue.value
        if (removal.generation != queueGeneration || entries.any { it.id == removal.entry.id }) return
        val index = removal.insertionIndex(entries.map { it.id })
        if (entries.isEmpty()) {
            player.playWhenReady = false
            player.setMediaItem(removal.entry.toMediaItem())
            player.prepare()
        } else {
            player.addMediaItem(index, removal.entry.toMediaItem())
        }
        readQueue()
        syncPosition()
        persistSession()
    }

    fun clearQueue() {
        cancelTurntableTransition()
        queueGeneration++
        player.stop()
        player.clearMediaItems()
        readQueue()
        syncPosition()
        prefs.clearQueue()
    }

    fun addToQueue(track: Track, playNext: Boolean) {
        if (player.mediaItemCount == 0) {
            playAll(listOf(track))
            return
        }
        val item = newEntry(track).toMediaItem()
        if (playNext) player.addMediaItem(player.currentMediaItemIndex + 1, item)
        else player.addMediaItem(item)
        readQueue()
        persistSession()
    }
    /** Plays a raw content:// uri (used when another app shares an audio file with us). */
    fun playUri(uri: Uri, title: String? = null) {
        val track = Track(
            uri = uri.toString(),
            title = title ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Traccia audio",
            artist = "Sconosciuto",
            album = "",
            albumId = 0L,
            durationMs = 0L,
            trackNumber = 0,
            year = 0,
            dateModified = 0L,
            sizeBytes = 0L,
            mimeType = null,
            source = com.magma.player.data.model.TrackSource.DOCUMENTS,
            path = null,
        )
        playAll(listOf(track))
    }

    val isPlayerReady: Boolean
        get() = player.mediaItemCount > 0

    /* ------------------------------------------------------------------ */
    /* Internal                                                            */
    /* ------------------------------------------------------------------ */

    /**
     * media3 only shows the notification (and therefore runs in the foreground)
     * if the [PlaybackService] is alive. The service is started explicitly as
     * soon as playback becomes active — never while idle, so the Android 12+
     * "startForeground in time" contract is always honoured.
     */
    private fun ensureServiceStarted() {
        if (player.playbackState == Player.STATE_IDLE) return
        if (!player.playWhenReady) return
        runCatching {
            context.startForegroundService(
                Intent(context, PlaybackService::class.java),
            )
        }
    }

    private fun onTransition() {
        syncPosition()
        val index = player.currentMediaItemIndex.coerceAtLeast(0)
        val track = _queue.value.getOrNull(index)?.track
        _currentTrack.value = track
        track?.let {
            scope.launch { runCatching { recentRepository.record(it) } }
        }
        persistSession()
    }

    private fun newEntry(track: Track) = QueueEntry(nextEntryId++, track)

    private fun readQueue() {
        _queue.value = List(player.mediaItemCount) { index ->
            player.getMediaItemAt(index).localConfiguration?.tag as? QueueEntry
        }.filterNotNull()
    }

    private fun publishTurntable() {
        _turntable.value = TurntablePlayback(
            hasTrack = player.mediaItemCount > 0,
            playing = player.isPlaying,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            readyToPlay = player.playWhenReady,
            error = player.playerError != null,
            pending = intent,
        )
    }

    private fun syncPosition() {
        _positionMs.value = player.currentPosition.coerceAtLeast(0L)
        _durationMs.value = player.duration.takeIf {
            it > 0 && it != androidx.media3.common.C.TIME_UNSET
        } ?: (_queue.value.getOrNull(player.currentMediaItemIndex)?.track?.durationMs ?: 0L)
        _isPlaying.value = player.isPlaying
        val entry = _queue.value.getOrNull(player.currentMediaItemIndex)
        _activeEntry.value = entry?.id
        _currentTrack.value = entry?.track
        publishTurntable()
    }

    private fun persistSession() {
        if (player.mediaItemCount == 0) return
        val uris = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        val index = player.currentMediaItemIndex.coerceAtLeast(0)
        prefs.saveQueue(
            uris = uris,
            index = index,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            repeatMode = player.repeatMode,
            shuffle = player.shuffleModeEnabled,
        )
    }

    private fun restoreSessionIfNeeded() {
        if (restoreStarted) return
        restoreStarted = true
        restoreTask = scope.launch {
            // Wait for the cached library so we can rebuild full metadata.
            library.isLoaded.first { it }
            val saved = prefs.loadQueue() ?: return@launch
            if (player.mediaItemCount > 0) return@launch

            val byUri = library.allTracks.value.associateBy { it.uri }
            val tracks = saved.uris.mapNotNull { byUri[it] }
            if (tracks.isEmpty()) {
                prefs.clearQueue()
                return@launch
            }
            player.shuffleModeEnabled = saved.shuffle
            player.repeatMode = saved.repeatMode
            val entries = tracks.map(::newEntry)
            _queue.value = entries
            _shuffle.value = saved.shuffle
            _repeatMode.value = saved.repeatMode
            player.setMediaItems(
                entries.map { it.toMediaItem() },
                saved.index.coerceIn(0, tracks.lastIndex),
                saved.positionMs,
            )
            player.prepare()          // ready, but NOT playing: user decides
            player.playWhenReady = false
            syncPosition()
        }
    }

    private fun QueueEntry.toMediaItem(): MediaItem {
        val track = this.track
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setTrackNumber(track.trackNumber.takeIf { it > 0 })
            .setYear(track.year.takeIf { it > 0 })
            .apply {
                track.albumArtUri?.let { setArtworkUri(Uri.parse(it)) }
            }
            .build()
        return MediaItem.Builder()
            .setUri(track.uri)
            .setMediaId(track.uri)
            .setTag(this)
            .setMediaMetadata(metadata)
            .build()
    }
}
