package com.magma.player.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.magma.player.data.db.MagmaDatabase
import com.magma.player.data.db.TrackEntity
import com.magma.player.data.model.Folder
import com.magma.player.data.model.Track
import com.magma.player.data.model.TrackSource
import com.magma.player.data.scanner.DocumentFolderScanner
import com.magma.player.data.scanner.MediaStoreScanner
import com.magma.player.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single source of truth for the local music library.
 *
 * - The Room cache is loaded immediately (fast cold start, no UI jank).
 * - A background refresh scans MediaStore + user selected folders, then
 *   atomically replaces the cache inside a transaction.
 * - The scan itself is fully local: the library never touches the network.
 */
@Singleton
class MusicLibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MagmaDatabase,
    private val mediaStoreScanner: MediaStoreScanner,
    private val documentScanner: DocumentFolderScanner,
    private val prefs: PrefsStore,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()
    private val _allTracks = MutableStateFlow<List<Track>>(emptyList())
    internal val allTracks = _allTracks.asStateFlow()
    private val _musicOnly = MutableStateFlow(prefs.musicOnly)
    val musicOnly = _musicOnly.asStateFlow()
    private val _hiddenAudio = MutableStateFlow(0)
    val hiddenAudio = _hiddenAudio.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    /** True once the Room cache has been read at least once. */
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    private val scanMutex = Mutex()

    init {
        // Load the cached library first so the UI has data immediately.
        scope.launch(Dispatchers.IO) {
            db.trackDao().observeAll().map { rows -> rows.map { it.toDomain() } }
                .combine(musicOnly) { all, filter -> all to filter }
                .collect { (all, filter) ->
                    val visible = if (filter) all.filter(Track::musicCandidate) else all
                    _allTracks.value = all
                    _tracks.value = visible
                    _hiddenAudio.value = all.size - visible.size
                    _isLoaded.value = true
                }
        }
    }

    fun setMusicOnly(enabled: Boolean) {
        prefs.musicOnly = enabled
        _musicOnly.value = enabled
    }

    private fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, AUDIO_PERMISSION) == PackageManager.PERMISSION_GRANTED

    private val _hasPermission = MutableStateFlow(hasAudioPermission())
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    /** The permission can change outside the app (dialog, system settings): call when returning to it. */
    fun syncPermission() {
        val granted = hasAudioPermission()
        if (granted && !_hasPermission.value) refresh()
        _hasPermission.value = granted
    }

    /** Triggers a full rescan. Safe to call repeatedly; concurrent calls are merged. */
    fun refresh() {
        _hasPermission.value = hasAudioPermission()
        scope.launch { runScan() }
    }

    suspend fun runScan() {
        if (!scanMutex.tryLock()) return
        _isScanning.value = true
        try {
            val mediaStoreTracks = if (hasAudioPermission()) {
                mediaStoreScanner.scan()
            } else {
                emptyList()
            }

            val folders = db.folderDao().allOnce()
            val documentTracks = folders.flatMap { folder ->
                runCatching {
                    documentScanner.scan(Uri.parse(folder.uri))
                }.getOrDefault(emptyList())
            }

            // De-duplicate: a file indexed by MediaStore wins over its SAF twin.
            // Key = byte size + duration, which identifies the same file reliably.
            val mediaStoreKeys = mediaStoreTracks
                .filter { it.sizeBytes > 0 }
                .uniqueKeys()
            val documentOnly = documentTracks.filter { !mediaStoreKeys.contains(it.dedupeKey()) }

            // Folder sizes are measured on the raw scan result (before de-duplication),
            // so a folder always shows how many audio files it really contains.
            val folderCounts = documentTracks.groupingBy { it.path ?: "" }.eachCount()

            db.withTransaction {
                val trackDao = db.trackDao()
                trackDao.deleteBySource(TrackSource.MEDIA_STORE.name)
                trackDao.upsertAll(mediaStoreTracks.map { TrackEntity.from(it) })
                trackDao.deleteBySource(TrackSource.DOCUMENTS.name)
                trackDao.upsertAll(documentOnly.map { TrackEntity.from(it) })

                val folderDao = db.folderDao()
                folders.forEach { folder ->
                    folderDao.insert(
                        folder.copy(trackCount = folderCounts[folder.uri] ?: 0)
                    )
                }
            }
            _scanError.value = null
        } catch (t: Throwable) {
            _scanError.value = t.message ?: "Errore durante la scansione"
        } finally {
            _isScanning.value = false
            scanMutex.unlock()
        }
    }

    /* ---------------- folders ---------------- */

    fun observeFolders(): Flow<List<Folder>> = db.folderDao().observeAll().map { rows ->
        rows.map { Folder(it.uri, it.name, it.trackCount, it.addedAt) }
    }

    suspend fun addFolder(uri: Uri, name: String) {
        db.folderDao().insert(
            com.magma.player.data.db.FolderEntity(
                uri = uri.toString(),
                name = name.ifBlank { "Cartella" },
                addedAt = System.currentTimeMillis(),
            )
        )
        refresh()
    }

    suspend fun removeFolder(uri: String) {
        db.folderDao().delete(uri)
        // Drop the tracks that were discovered only through this folder.
        db.withTransaction {
            db.trackDao().deleteBySource(TrackSource.DOCUMENTS.name)
        }
        refresh()
    }

    suspend fun tracksInFolder(folderUri: String): List<Track> =
        tracks.value.filter { it.source == TrackSource.DOCUMENTS && it.path == folderUri }

    /* ---------------- helpers ---------------- */

    private fun List<Track>.uniqueKeys(): Set<String> {
        val set = HashSet<String>(size)
        for (t in this) set.add(t.dedupeKey())
        return set
    }

    private fun Track.dedupeKey(): String =
        if (sizeBytes > 0) "s:$sizeBytes:d:$durationMs" else "t:$title:d:$durationMs"

    companion object {
        val AUDIO_PERMISSION: String =
            if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
            else Manifest.permission.READ_EXTERNAL_STORAGE
    }
}
