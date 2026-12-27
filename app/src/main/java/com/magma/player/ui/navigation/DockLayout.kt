package com.magma.player.ui.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.magma.player.ui.components.sharedVinylLabel

internal val LocalDockInset = compositionLocalOf { 0.dp }

internal data class PlayerArtworkOrigin(val route: String?, val uri: String, val source: String) {
    val key: String get() = "source:$uri"
}

@OptIn(ExperimentalSharedTransitionApi::class)
internal data class TrackArtworkMotion(
    val shared: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
    val origin: PlayerArtworkOrigin,
)

@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalTrackArtworkMotion = staticCompositionLocalOf<TrackArtworkMotion?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.trackArtworkMotion(uri: String, source: String = "row"): Modifier {
    val motion = LocalTrackArtworkMotion.current ?: return this
    if (uri != motion.origin.uri || source != motion.origin.source) return this
    return sharedVinylLabel(motion.origin.key, motion.shared, motion.visibility)
}

