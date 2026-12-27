package com.magma.player.data.scanner

import java.text.Normalizer
import java.util.Locale

/** Classifies library visibility from local metadata. A rejected file remains indexed. */
internal object MusicFileFilter {
    private val accents = Regex("\\p{M}+")
    private val separators = Regex("[^a-z0-9]+")
    private val excludedFolders = setOf(
        "alarms", "notifications", "ringtones", "recordings", "voice recordings", "voice recorder",
        "sound recorder", "voice notes", "podcasts", "audiobooks", "whatsapp voice notes",
        "whatsapp audio", "telegram audio", "telegram voice", "suonerie", "sveglie", "notifiche",
        "registrazioni", "messaggi vocali", "vocals whatsapp", "tonos", "notificaciones", "grabaciones",
        "notas de voz",
    )
    private val messageName = Regex(
        "^(ptt [0-9]|aud [0-9]{6,}|voice (message|note)($| [0-9])|" +
            "audio whatsapp($| [0-9])|nota de voz($| [0-9])|messaggio vocale($| [0-9]))",
    )
    private val recorderName = Regex(
        "^(rec(ord(ing)?)?|registrazione|grabacion|vocal|voicemail) [0-9]{2,}",
    )
    private val musicFolders = setOf("music", "musica", "musik", "albums", "album")
    private val missingTags = setOf("", "unknown", "sconosciuto", "desconocido", "untitled", "various artists")

    fun isMusic(
        location: String?,
        fileName: String?,
        durationMs: Long,
        artist: String?,
        album: String?,
        trackNumber: Int,
        platformMusic: Boolean? = null,
        platformOther: Boolean = false,
        fromSelectedFolder: Boolean = false,
    ): Boolean {
        if (platformOther) return false
        val folders = location.orEmpty().replace('\\', '/').substringBeforeLast('/', "")
            .split('/').filter { it.isNotBlank() }.map { normalize(it.substringAfterLast(':')) }
        if (folders.any { it in excludedFolders }) return false
        val base = normalize(fileName.orEmpty().substringAfterLast('/').substringBeforeLast('.'))
        val tagged = normalize(artist.orEmpty()) !in missingTags || trackNumber > 0
        if (messageName.containsMatchIn(base) || (!tagged && recorderName.containsMatchIn(base))) return false
        if (tagged) return true
        // Bare short sounds are weak evidence even when MediaStore labels the file as music.
        if (durationMs in 1 until 15_000L) return false
        if (platformMusic == true || folders.any { it in musicFolders } || fromSelectedFolder) return true
        return normalize(album.orEmpty()) !in missingTags && durationMs >= 45_000L
    }

    private fun normalize(text: String): String = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(accents, "").replace(separators, " ").trim()
}

