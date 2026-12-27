package com.magma.player.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.magma.player.data.model.Folder
import com.magma.player.data.model.Track
import com.magma.player.data.repository.MusicLibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FoldersViewModel @Inject constructor(
    private val library: MusicLibraryRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val folders: StateFlow<List<Folder>> = library.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tracks: StateFlow<List<Track>> = library.tracks
    val isScanning: StateFlow<Boolean> = library.isScanning

    /**
     * Persists the read permission for the picked tree so the folder keeps
     * working after a reboot (Storage Access Framework requirement).
     */
    fun addFolder(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val name = displayNameOf(uri)
        viewModelScope.launch { library.addFolder(uri, name) }
    }

    fun refresh() = library.refresh()

    fun removeFolder(uri: String) {
        viewModelScope.launch { library.removeFolder(uri) }
    }

    fun tracksInFolder(folderUri: String): List<Track> =
        tracks.value.filter { it.source == com.magma.player.data.model.TrackSource.DOCUMENTS &&
            it.path == folderUri }

    private fun displayNameOf(uri: Uri): String {
        val fromId = runCatching { DocumentsContract.getTreeDocumentId(uri) }
            .getOrNull()
            ?.substringAfterLast(':')
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }

        val queried = runCatching {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(
                uri,
                DocumentsContract.getTreeDocumentId(uri),
            )
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()

        return queried?.takeIf { it.isNotBlank() } ?: fromId ?: "Cartella"
    }
}
