package com.magma.player.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.magma.player.MainActivity
import com.magma.player.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Foreground service that owns the [MediaSession] and keeps playback alive
 * when the UI is gone: notification controls, lock screen, Bluetooth headset
 * buttons and media button events all route through here.
 *
 * The player itself is a process-wide singleton (see [AppModule]) so the queue
 * survives service restarts and the app can re-attach instantly.
 */
@AndroidEntryPoint
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
class PlaybackService : MediaSessionService() {

    @Inject lateinit var player: androidx.media3.exoplayer.ExoPlayer
    @Inject lateinit var playback: PlaybackController

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setCallback(object : MediaSession.Callback {
                @Suppress("DEPRECATION")
                override fun onPlayerCommandRequest(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    playerCommand: Int,
                ): Int {
                    when (playerCommand) {
                        Player.COMMAND_PLAY_PAUSE, Player.COMMAND_STOP,
                        Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                        Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ->
                            playback.cancelTurntableTransition()
                    }
                    return androidx.media3.session.SessionResult.RESULT_SUCCESS
                }
            })
            .build()

        // media3 1.4.1 builds the notification itself (channel, actions, artwork).
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply {
            setSmallIcon(R.drawable.ic_stat_magma)
        })
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val sessionPlayer = mediaSession?.player
        if (sessionPlayer == null ||
            sessionPlayer.playbackState == Player.STATE_IDLE ||
            !sessionPlayer.playWhenReady ||
            sessionPlayer.mediaItemCount == 0
        ) {
            stopSelf()
        }
        // Otherwise: keep playing in the background, exactly as a music app should.
    }

    override fun onDestroy() {
        // The player is intentionally NOT released here: it is shared with the UI
        // and must survive service restarts. Only the session is torn down.
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        /** Audio attributes used when the service re-prepares playback after a resumption. */
        fun musicAttributes(): AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
    }
}
