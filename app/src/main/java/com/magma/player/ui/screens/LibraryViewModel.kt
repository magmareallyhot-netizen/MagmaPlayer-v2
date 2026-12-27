package com.magma.player.ui.screens

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magma.player.data.model.AlbumEntry
import com.magma.player.data.model.ArtistEntry
import com.magma.player.data.model.Playlist
import com.magma.player.data.model.Track
import com.magma.player.data.repository.MusicLibraryRepository
import com.magma.player.data.repository.PlaylistRepository
import com.magma.player.data.repository.PrefsStore
import com.magma.player.util.LibraryIndex
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val library: MusicLibraryRepository,
    private val playlistRepository: PlaylistRepository,
    private val prefs: PrefsStore,
) : ViewModel() {

    val tracks: StateFlow<List<Track>> = library.tracks
    val isScanning: StateFlow<Boolean> = library.isScanning
    val isLoaded: StateFlow<Boolean> = library.isLoaded
    val musicOnly = library.musicOnly
    val hiddenAudio = library.hiddenAudio

    fun setMusicOnly(enabled: Boolean) = library.setMusicOnly(enabled)

    val hasPermission: StateFlow<Boolean> = library.hasPermission

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _tab = MutableStateFlow(prefs.libraryTab)
    val tab: StateFlow<String> = _tab

    private val _sortMode = MutableStateFlow(prefs.sortMode)
    val sortMode: StateFlow<String> = _sortMode

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val albumsAll: StateFlow<List<AlbumEntry>> = tracks
        .combine(query) { list, q -> LibraryIndex.albums(list).filter { it.matches(q) } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val artistsAll: StateFlow<List<ArtistEntry>> = tracks
        .combine(query) { list, q -> LibraryIndex.artists(list).filter { it.matches(q) } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albums: StateFlow<List<AlbumEntry>> = albumsAll
    val artists: StateFlow<List<ArtistEntry>> = artistsAll

    val visibleTracks: StateFlow<List<Track>> =
        combine(tracks, query, sortMode) { list, q, sort ->
            list.filter { it.matches(q) }.sortedWith(comparatorFor(sort))
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun onTabChange(value: String) {
        _tab.value = value
        prefs.libraryTab = value
    }

    fun onSortChange(value: String) {
        _sortMode.value = value
        prefs.sortMode = value
    }

    fun refresh() {
        library.refresh()
    }

    fun addToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch { playlistRepository.addTrack(playlistId, track) }
    }

    fun createPlaylistAndAdd(name: String, track: Track) {
        viewModelScope.launch {
            val id = playlistRepository.create(name)
            playlistRepository.addTrack(id, track)
        }
    }

    /* ---------------- helpers ---------------- */

    private fun Track.matches(query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase()
        return title.lowercase().contains(q) ||
            artist.lowercase().contains(q) ||
            album.lowercase().contains(q)
    }

    private fun AlbumEntry.matches(query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase()
        return album.title.lowercase().contains(q) || album.artist.lowercase().contains(q)
    }

    private fun ArtistEntry.matches(query: String): Boolean {
        if (query.isBlank()) return true
        return artist.name.lowercase().contains(query.trim().lowercase())
    }

    private fun comparatorFor(sort: String): Comparator<Track> = when (sort) {
        PrefsStore.SORT_ARTIST -> compareBy(
            { it.artist.lowercase() },
            { it.album.lowercase() },
            { it.trackNumber.takeIf { n -> n > 0 } ?: Int.MAX_VALUE },
        )
        PrefsStore.SORT_ALBUM -> compareBy(
            { it.album.lowercase() },
            { it.trackNumber.takeIf { n -> n > 0 } ?: Int.MAX_VALUE },
        )
        PrefsStore.SORT_DURATION -> compareByDescending { it.durationMs }
        PrefsStore.SORT_NEWEST -> compareByDescending { it.dateModified }
        else -> compareBy { it.title.lowercase() }
    }
}
