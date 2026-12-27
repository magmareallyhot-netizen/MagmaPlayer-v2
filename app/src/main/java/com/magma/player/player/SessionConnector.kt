package com.magma.player.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps one [MediaController] connected to the [PlaybackService] session for
 * the entire lifetime of the process.
 *
 * media3 only creates the media notification — and therefore only promotes the
 * service to a foreground service — when at least one controller is connected
 * to the session (see `MediaNotificationManager#shouldShowNotification`).
 * Magma Player drives the shared ExoPlayer directly from its UI, so without
 * this connection Android would kill the service with
 * `ForegroundServiceDidNotStartInTimeException` a few seconds after playback
 * starts. Connecting at process start also makes the connection ready before
 * the first play, and survives service restarts triggered by media buttons.
 */
@Singleton
class SessionConnector @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private var future: ListenableFuture<MediaController>? = null

    @Volatile
    private var controller: MediaController? = null

    /** Idempotent; safe to call from [MagmaApp.onCreate] and anywhere else. */
    fun connect() {
        if (controller != null || future != null) return

        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java),
        )
        val pending = MediaController.Builder(context, token).buildAsync()
        future = pending

        val executor: Executor = context.mainExecutor
        pending.addListener(
            {
                val connected = runCatching { pending.get() }.getOrNull()
                if (connected != null) {
                    // Held for the life of the process: releasing it would
                    // disconnect the session and hide the media notification.
                    controller = connected
                } else {
                    // Connection failed: allow a retry on the next connect().
                    future = null
                }
            },
            executor,
        )
    }

    /** True once the session has a live controller (notification can run). */
    fun isConnected(): Boolean = controller != null
}
