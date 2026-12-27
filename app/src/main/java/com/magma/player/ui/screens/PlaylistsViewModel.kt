package com.magma.player.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magma.player.data.model.Playlist
import com.magma.player.data.model.PlaylistTrack
import com.magma.player.data.repository.PlaylistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaylistsViewModel @Inject constructor(
    private val repo: PlaylistRepository,
) : ViewModel() {

    val playlists: StateFlow<List<Playlist>> = repo.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun create(name: String) {
        viewModelScope.launch { repo.create(name) }
    }

    fun rename(id: Long, name: String) {
        viewModelScope.launch { repo.rename(id, name) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repo.delete(id) }
    }
}

@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    private val repo: PlaylistRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val playlistId: Long = savedStateHandle.get<Long>("playlistId") ?: -1L

    val playlist: StateFlow<Playlist?> = repo.observePlaylist(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val tracks: StateFlow<List<PlaylistTrack>> = repo.tracks(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun removeTrack(trackId: Long) {
        viewModelScope.launch { repo.removeTrack(playlistId, trackId) }
    }

    fun moveTrack(trackId: Long, delta: Int) {
        viewModelScope.launch { repo.move(playlistId, trackId, delta) }
    }

    fun clear() {
        viewModelScope.launch { repo.clear(playlistId) }
    }

    fun rename(name: String) {
        viewModelScope.launch { repo.rename(playlistId, name) }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repo.delete(playlistId)
            onDeleted()
        }
    }

    fun addTrack(track: com.magma.player.data.model.Track) {
        viewModelScope.launch { repo.addTrack(playlistId, track) }
    }
}
