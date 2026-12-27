package com.magma.player.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Small typed wrapper over SharedPreferences.
 * Stores UI preferences, the audio-effects configuration and the playback
 * state needed to restore a session after the process dies.
 */
@Singleton
class PrefsStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("magma_player_prefs", Context.MODE_PRIVATE)

    /* -------- library -------- */

    var musicOnly: Boolean
        get() = prefs.getBoolean("library_music_only", true)
        set(value) = prefs.edit { putBoolean("library_music_only", value) }

    var sortMode: String
        get() = prefs.getString(KEY_SORT, SORT_TITLE) ?: SORT_TITLE
        set(value) = prefs.edit { putString(KEY_SORT, value) }

    var libraryTab: String
        get() = prefs.getString(KEY_TAB, TAB_TRACKS) ?: TAB_TRACKS
        set(value) = prefs.edit { putString(KEY_TAB, value) }

    var slowVinyl: Boolean
        get() = prefs.getBoolean("slow_vinyl", false)
        set(value) = prefs.edit { putBoolean("slow_vinyl", value) }

    /* -------- equalizer (default: disabled = pure signal) -------- */

    var eqEnabled: Boolean
        get() = prefs.getBoolean(KEY_EQ_ENABLED, false)
        set(value) = prefs.edit { putBoolean(KEY_EQ_ENABLED, value) }

    var eqBandLevels: List<Int>
        get() = prefs.getString(KEY_EQ_LEVELS, "")!!
            .split(",").mapNotNull { it.toIntOrNull() }
        set(value) = prefs.edit { putString(KEY_EQ_LEVELS, value.joinToString(",")) }

    var eqPresetName: String
        get() = prefs.getString(KEY_EQ_PRESET, "Personale") ?: "Personale"
        set(value) = prefs.edit { putString(KEY_EQ_PRESET, value) }

    var bassBoostEnabled: Boolean
        get() = prefs.getBoolean(KEY_BASS_ON, false)
        set(value) = prefs.edit { putBoolean(KEY_BASS_ON, value) }

    var bassBoostStrength: Float
        get() = prefs.getFloat(KEY_BASS_STRENGTH, 0f)
        set(value) = prefs.edit { putFloat(KEY_BASS_STRENGTH, value) }

    /* -------- playback session restore -------- */

    fun saveQueue(uris: List<String>, index: Int, positionMs: Long, repeatMode: Int, shuffle: Boolean) {
        prefs.edit {
            putString(KEY_QUEUE, uris.joinToString("\n"))
            putInt(KEY_QUEUE_INDEX, index)
            putLong(KEY_QUEUE_POSITION, positionMs)
            putInt(KEY_REPEAT, repeatMode)
            putBoolean(KEY_SHUFFLE, shuffle)
        }
    }

    data class SavedQueue(
        val uris: List<String>,
        val index: Int,
        val positionMs: Long,
        val repeatMode: Int,
        val shuffle: Boolean,
    )

    fun loadQueue(): SavedQueue? {
        val raw = prefs.getString(KEY_QUEUE, null) ?: return null
        val uris = raw.split("\n").filter { it.isNotBlank() }
        if (uris.isEmpty()) return null
        return SavedQueue(
            uris = uris,
            index = prefs.getInt(KEY_QUEUE_INDEX, 0).coerceIn(0, uris.lastIndex),
            positionMs = prefs.getLong(KEY_QUEUE_POSITION, 0L),
            repeatMode = prefs.getInt(KEY_REPEAT, 0),
            shuffle = prefs.getBoolean(KEY_SHUFFLE, false),
        )
    }

    fun clearQueue() {
        prefs.edit {
            remove(KEY_QUEUE).remove(KEY_QUEUE_INDEX).remove(KEY_QUEUE_POSITION)
        }
    }

    companion object {
        private const val KEY_SORT = "sort_mode"
        private const val KEY_TAB = "library_tab"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_LEVELS = "eq_levels"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_BASS_ON = "bass_enabled"
        private const val KEY_BASS_STRENGTH = "bass_strength"
        private const val KEY_QUEUE = "queue_uris"
        private const val KEY_QUEUE_INDEX = "queue_index"
        private const val KEY_QUEUE_POSITION = "queue_position"
        private const val KEY_REPEAT = "repeat_mode"
        private const val KEY_SHUFFLE = "shuffle"

        const val SORT_TITLE = "title"
        const val SORT_ARTIST = "artist"
        const val SORT_ALBUM = "album"
        const val SORT_DURATION = "duration"
        const val SORT_NEWEST = "newest"

        const val TAB_TRACKS = "tracks"
        const val TAB_ALBUMS = "albums"
        const val TAB_ARTISTS = "artists"
    }
}
