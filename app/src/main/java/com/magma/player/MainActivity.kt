package com.magma.player

import android.Manifest
import android.content.Intent
import android.content.Context
import android.graphics.Color
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.magma.player.data.repository.MusicLibraryRepository
import com.magma.player.player.PlaybackController
import com.magma.player.ui.navigation.MagmaNavHost
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.magma.player.locale.MagmaLocales
import com.magma.player.widget.MagmaMusicWidget
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playbackController: PlaybackController
    @Inject lateinit var library: MusicLibraryRepository

    private val playerRequests = Channel<Unit>(Channel.CONFLATED)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(if (Build.VERSION.SDK_INT < 33) MagmaLocales.apply(newBase) else newBase)
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        // Rescan as soon as we are allowed to read the library.
        if (grants.values.any { it }) library.refresh()
    }

    override fun onResume() {
        super.onResume()
        library.syncPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        requestMissingPermissions()
        handleIntent(intent)
        MagmaMusicWidget.refreshLocale(this)

        setContent {
            MagmaNavHost(playerRequests.receiveAsFlow(), MagmaLocales.selection(this), ::changeLanguage)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun changeLanguage(language: String) {
        if (MagmaLocales.selection(this) == language) return
        MagmaLocales.select(this, language)
        if (Build.VERSION.SDK_INT < 33) recreate()
    }

    /** Handles "open with Magma Player" from file managers and other apps. */
    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == MagmaMusicWidget.OPEN_PLAYER) {
            intent.action = Intent.ACTION_MAIN
            playerRequests.trySend(Unit)
            return
        }
        if (intent.action != Intent.ACTION_VIEW) return
        val data = intent.data ?: return
        if (data.scheme != "content" && data.scheme != "file") return
        val title = intent.getStringExtra(Intent.EXTRA_TITLE)
        // Consume it so a configuration change never restarts playback.
        intent.data = null
        playbackController.playUri(data, title)
    }

    private fun requestMissingPermissions() {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (wanted.isNotEmpty()) permissionLauncher.launch(wanted.toTypedArray())
    }
}
