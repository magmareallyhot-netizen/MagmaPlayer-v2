package com.magma.player.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magma.player.data.model.AlbumEntry
import com.magma.player.data.model.ArtistEntry
import com.magma.player.data.model.Playlist
import com.magma.player.data.model.Track
import com.magma.player.data.repository.MusicLibraryRepository
import com.magma.player.data.repository.PlaylistRepository
import com.magma.player.data.repository.RecentRepository
import com.magma.player.util.LibraryIndex
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val library: MusicLibraryRepository,
    private val playlistRepository: PlaylistRepository,
    recentRepository: RecentRepository,
) : ViewModel() {

    val tracks: StateFlow<List<Track>> = library.tracks
    val isScanning: StateFlow<Boolean> = library.isScanning
    val isLoaded: StateFlow<Boolean> = library.isLoaded
    val scanError: StateFlow<String?> = library.scanError

    private val _hasPermission =
        kotlinx.coroutines.flow.MutableStateFlow(library.hasAudioPermission())
    val hasPermission: StateFlow<Boolean> = _hasPermission

    val recent: StateFlow<List<Track>> = combine(recentRepository.recent, library.musicOnly, library.tracks) { recent, musicOnly, visible ->
        if (!musicOnly) recent else {
            val visibleIds = visible.mapTo(HashSet(visible.size), Track::uri)
            recent.filter { it.uri in visibleIds }
        }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albums: StateFlow<List<AlbumEntry>> = tracks
        .map { LibraryIndex.albums(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists: StateFlow<List<ArtistEntry>> = tracks
        .map { LibraryIndex.artists(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun refresh() {
        _hasPermission.value = library.hasAudioPermission()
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

    fun createPlaylist(name: String) {
        viewModelScope.launch { playlistRepository.create(name) }
    }
}
