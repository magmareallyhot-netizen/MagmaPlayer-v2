package com.magma.player.data.scanner

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicFileFilterTest {
    @Test
    fun recorderAndMessagingAudioAreHiddenEvenWhenIndexedAsMusic() {
        assertFalse(candidate("/storage/Recordings/Meeting.m4a", 220_000, music = true))
        assertFalse(candidate("/storage/Music/PTT-20261020-WA0001.opus", 43_000, music = true))
        assertFalse(candidate("/storage/Download/tone.ogg", 30_000, other = true, music = true))
        assertFalse(candidate("/storage/Music/alert.wav", 4000, music = true))
    }

    @Test
    fun taggedInterludesAndIntentionalMusicFoldersSurvive() {
        assertTrue(candidate("/storage/Music/Interlude.flac", 7500, artist = "A local artist"))
        assertTrue(candidate("/storage/Música/Demo WAV.wav", 45_000))
        assertTrue(candidate("My Collection/Mix 01.flac", 36_000, selected = true))
        assertFalse(candidate("My Collection/WhatsApp Voice Notes/Long note.wav", 66_000, selected = true))
    }

    @Test
    fun avoidsMatchingVoiceOrPodcastAsSubstringsOfSongNames() {
        assertTrue(candidate("Music/The Voice of Winter.flac", 127_000, artist = "A local artist"))
        assertTrue(candidate("Music/Podcast Remix/Movement II.flac", 127_000))
    }

    private fun candidate(
        path: String, ms: Long, artist: String? = null, music: Boolean? = null,
        other: Boolean = false, selected: Boolean = false,
    ) = MusicFileFilter.isMusic(path, path.substringAfterLast('/'), ms, artist, null, 0,
        platformMusic = music, platformOther = other, fromSelectedFolder = selected)
}

