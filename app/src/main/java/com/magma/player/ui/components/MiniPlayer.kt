package com.magma.player.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.magma.player.ui.atmosphere.LocalMagmaMotion
import com.magma.player.ui.theme.MagmaMotionTokens
import com.magma.player.ui.atmosphere.magmaPress
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import com.magma.player.ui.feedback.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magma.player.ui.player.PlayerViewModel
import com.magma.player.R
import androidx.compose.ui.res.stringResource
import com.magma.player.ui.theme.MagmaBlack
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.ui.theme.MagmaTextPrimary
import com.magma.player.ui.theme.MagmaTextSecondary

/**
 * Persistent bar shown above the bottom navigation: always one tap away from
 * the full Now Playing screen, keeps playback controls reachable everywhere.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MiniPlayer(
    viewModel: PlayerViewModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shared: SharedTransitionScope? = null,
    visibility: AnimatedVisibilityScope? = null,
) {
    val track by viewModel.currentTrack.collectAsStateWithLifecycle()
    val playback by viewModel.controller.turntable.collectAsStateWithLifecycle()
    val activeEntry by viewModel.controller.activeEntry.collectAsStateWithLifecycle()
    val position = viewModel.positionMs.collectAsStateWithLifecycle()
    val duration by viewModel.durationMs.collectAsStateWithLifecycle()

    if (track == null) {
        Spacer(modifier = modifier)
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .magmaPress(onClick = onClick),
    ) {
        ProgressLine(
            position = { if (duration > 0) position.value.toFloat() / duration else 0f },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArt(
                uri = track?.albumArtUri,
                identity = track?.uri.orEmpty(),
                modifier = Modifier.size(40.dp).sharedVinylLabel(activeEntry?.toString() ?: track?.uri.orEmpty(), shared, visibility),
                cornerRadius = 6.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track?.title ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    color = MagmaTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track?.artist?.takeUnless { it.isBlank() || it == "Sconosciuto" }
                        ?: stringResource(R.string.unknown_metadata),
                    style = MaterialTheme.typography.bodySmall,
                    color = MagmaTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { viewModel.togglePlayPause() }) {
                PlaybackIcon(playback.offersPause, MagmaOrange)
            }
            IconButton(onClick = { viewModel.next() }) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = stringResource(R.string.next),
                    tint = MagmaTextPrimary,
                )
            }
        }
    }
}

@Composable
internal fun PlaybackIcon(isPlaying: Boolean, tint: Color, size: Dp = 24.dp) {
    val label = stringResource(if (isPlaying) R.string.pause else R.string.play)
    val motion = LocalMagmaMotion.current
    Box(Modifier.size(size).semantics { contentDescription = label }) {
        Crossfade(isPlaying, animationSpec = tween(if (motion) MagmaMotionTokens.ReducedFade else 0),
            label = "Playback icon") { playing ->
            Icon(
                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(size),
                tint = tint,
            )
        }
    }
}
