package com.magma.player.data.scanner

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import com.magma.player.data.model.Track
import com.magma.player.data.model.TrackSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recursive scan of a folder tree picked with the Storage Access Framework.
 * Used to include music that MediaStore does not index, and to let the user
 * explicitly choose which folders belong to the library.
 */
@Singleton
class DocumentFolderScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    companion object {
        private val AUDIO_EXTENSIONS = setOf(
            "flac", "wav", "mp3", "aac", "alac", "ogg", "oga", "opus",
            "m4a", "mp4", "ape", "wv", "aiff", "aif", "amr", "mka",
        )
        private const val MAX_FILES = 200_000
        private const val MAX_DEPTH = 12
    }

    suspend fun scan(treeUri: Uri): List<Track> = withContext(Dispatchers.IO) {
        val result = ArrayList<Track>(256)
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext result

        val rootName = runCatching {
            queryDisplayName(DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId))
        }.getOrNull() ?: "Cartella"

        walk(treeUri, treeDocId, rootName, rootName, result, depth = 0)
        result
    }

    private fun walk(
        treeUri: Uri,
        documentId: String,
        folderName: String,
        folderPath: String,
        out: MutableList<Track>,
        depth: Int,
    ) {
        if (depth > MAX_DEPTH || out.size >= MAX_FILES) return

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

        val children = ArrayList<Pair<String, String>>(64)
        try {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (c.moveToNext() && out.size < MAX_FILES) {
                    val id = c.getString(idIdx)
                    val name = c.getString(nameIdx) ?: continue
                    val mime = c.getString(mimeIdx) ?: ""
                    val size = c.getLong(sizeIdx)
                    val modified = c.getLong(modIdx)

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        children += id to name
                        continue
                    }
                    if (!isAudio(name, mime)) continue

                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    val meta = readMetadata(docUri)
                    out += Track(
                        uri = docUri.toString(),
                        title = meta.title ?: name.substringBeforeLast('.'),
                        artist = meta.artist ?: "Sconosciuto",
                        album = meta.album ?: folderName,
                        albumId = 0L,
                        durationMs = meta.durationMs ?: 0L,
                        trackNumber = meta.trackNumber ?: 0,
                        year = meta.year ?: 0,
                        dateModified = modified,
                        sizeBytes = size,
                        mimeType = mime.ifBlank { null },
                        source = TrackSource.DOCUMENTS,
                        path = treeUri.toString(),
                        musicCandidate = MusicFileFilter.isMusic(
                            location = "$folderPath/$name", fileName = name,
                            durationMs = meta.durationMs ?: 0L, artist = meta.artist, album = meta.album,
                            trackNumber = meta.trackNumber ?: 0, fromSelectedFolder = true,
                        ),
                    )
                }
            }
        } catch (_: SecurityException) {
            return
        } catch (_: IllegalArgumentException) {
            return
        }

        for ((child, name) in children) {
            walk(treeUri, child, name, "$folderPath/$name", out, depth + 1)
        }
    }

    private fun isAudio(name: String, mime: String): Boolean {
        if (mime.startsWith("audio/")) return true
        if (mime.startsWith("video/")) return false
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in AUDIO_EXTENSIONS
    }

    private data class Meta(
        val title: String?,
        val artist: String?,
        val album: String?,
        val durationMs: Long?,
        val trackNumber: Int?,
        val year: Int?,
    )

    private fun readMetadata(uri: Uri): Meta = try {
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, uri)
            Meta(
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull(),
                trackNumber = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                    ?.substringBefore('/')?.trim()?.toIntOrNull(),
                year = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                    ?.toIntOrNull(),
            )
        }
    } catch (_: Throwable) {
        Meta(null, null, null, null, null, null)
    }

    private fun queryDisplayName(docUri: Uri): String? =
        context.contentResolver.query(
            docUri,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
}
