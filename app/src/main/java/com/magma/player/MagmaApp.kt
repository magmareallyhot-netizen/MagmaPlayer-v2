package com.magma.player

import android.app.Application
import com.magma.player.data.repository.MusicLibraryRepository
import com.magma.player.player.SessionConnector
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MagmaApp : Application() {

    @Inject lateinit var library: MusicLibraryRepository
    @Inject lateinit var sessionConnector: SessionConnector

    override fun onCreate() {
        super.onCreate()
        // Connect a MediaController to our playback session first: media3 only
        // shows the media notification (and starts the foreground service)
        // while a controller is connected, which background playback requires.
        sessionConnector.connect()
        // Kick off the local library scan as soon as the process starts so the
        // first screen already has data (the Room cache is read synchronously
        // by the repository initializer, the scan continues in the background).
        library.refresh()
    }
}
