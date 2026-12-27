package com.magma.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.magma.player.MainActivity
import com.magma.player.R
import com.magma.player.data.model.Track
import com.magma.player.di.ApplicationScope
import com.magma.player.locale.MagmaLocales
import com.magma.player.player.PlaybackController
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MagmaMusicWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val access = access(context)
        val pending = goAsync()
        access.scope().launch {
            try {
                val playback = access.playback()
                update(context, playback.currentTrack.value, playback.turntable.value.offersPause)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action !in controls) {
            super.onReceive(context, intent)
            if (action == Intent.ACTION_LOCALE_CHANGED) {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, MagmaMusicWidget::class.java))
                if (ids.isNotEmpty()) onUpdate(context, manager, ids)
            }
            return
        }
        val access = access(context)
        val pending = goAsync()
        access.scope().launch {
            try {
                val playback = access.playback()
                if (withTimeoutOrNull(5500L) { playback.awaitRestoredQueue(); true } != true) return@launch
                when (action) {
                    TOGGLE -> playback.togglePlayPause()
                    PREVIOUS -> playback.previous()
                    NEXT -> playback.next()
                }
            } finally {
                pending.finish()
            }
        }
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun playback(): PlaybackController
        @ApplicationScope fun scope(): CoroutineScope
    }

    companion object {
        const val OPEN_PLAYER = "com.magma.player.widget.OPEN_PLAYER"
        private const val TOGGLE = "com.magma.player.widget.TOGGLE"
        private const val PREVIOUS = "com.magma.player.widget.PREVIOUS"
        private const val NEXT = "com.magma.player.widget.NEXT"
        private val controls = setOf(TOGGLE, PREVIOUS, NEXT)
        private var renderGeneration = 0L

        private fun access(context: Context) = EntryPointAccessors.fromApplication(context, Access::class.java)

        internal fun refreshLocale(context: Context) {
            val application = context.applicationContext
            val access = access(application)
            access.scope().launch {
                val playback = access.playback()
                update(application, playback.currentTrack.value, playback.turntable.value.offersPause)
            }
        }

        fun requestPin(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            return manager.isRequestPinAppWidgetSupported &&
                manager.requestPinAppWidget(ComponentName(context, MagmaMusicWidget::class.java), null, null)
        }

        suspend fun update(context: Context, track: Track?, playing: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MagmaMusicWidget::class.java))
            if (ids.isEmpty()) return
            val generation = ++renderGeneration
            val localized = MagmaLocales.apply(context)
            val art = loadArtwork(context, track?.albumArtUri)
            if (generation != renderGeneration) return
            val views = RemoteViews(context.packageName, R.layout.widget_magma_music)
            views.setTextViewText(R.id.widget_title, track?.title ?: localized.getString(R.string.app_name))
            views.setTextViewText(R.id.widget_artist, track?.artist?.takeUnless { it.isBlank() || it == "Sconosciuto" }
                ?: localized.getString(if (track == null) R.string.widget_ready else R.string.unknown_metadata))
            views.setImageViewResource(R.id.widget_toggle, if (playing) R.drawable.widget_pause else R.drawable.widget_play)
            if (art != null) views.setImageViewBitmap(R.id.widget_art, art)
            else views.setImageViewResource(R.id.widget_art, R.drawable.widget_vinyl)
            views.setContentDescription(R.id.widget_toggle, localized.getString(if (playing) R.string.pause else R.string.play))
            views.setContentDescription(R.id.widget_previous, localized.getString(R.string.previous))
            views.setContentDescription(R.id.widget_next, localized.getString(R.string.next))
            views.setContentDescription(R.id.widget_art, localized.getString(R.string.widget_open_player))
            val open = PendingIntent.getActivity(context, 71, Intent(context, MainActivity::class.java).setAction(OPEN_PLAYER),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            views.setOnClickPendingIntent(R.id.widget_open, open)
            views.setOnClickPendingIntent(R.id.widget_art, open)
            controls.forEachIndexed { index, action ->
                val button = when (action) {
                    TOGGLE -> R.id.widget_toggle
                    PREVIOUS -> R.id.widget_previous
                    else -> R.id.widget_next
                }
                views.setOnClickPendingIntent(button, PendingIntent.getBroadcast(context, 72 + index,
                    Intent(context, MagmaMusicWidget::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE))
            }
            manager.updateAppWidget(ids, views)
        }

        private suspend fun loadArtwork(context: Context, value: String?): Bitmap? {
            val uri = value?.let(Uri::parse) ?: return null
            if (uri.scheme != "content" && uri.scheme != "file") return null
            val request = ImageRequest.Builder(context).data(uri).size(128, 128).allowHardware(false).build()
            return withTimeoutOrNull(1200L) {
                val result = context.imageLoader.execute(request) as? SuccessResult ?: return@withTimeoutOrNull null
                result.drawable.toBitmap(128, 128)
            }
        }
    }
}

