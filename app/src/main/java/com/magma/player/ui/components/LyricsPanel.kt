package com.magma.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.magma.player.R
import com.magma.player.audio.Lyrics
import com.magma.player.ui.atmosphere.LocalMagmaMotion
import com.magma.player.ui.feedback.OutlinedButton
import com.magma.player.ui.feedback.tactileClickable
import com.magma.player.ui.theme.MagmaPanel
import com.magma.player.ui.theme.MagmaTextPrimary
import com.magma.player.ui.theme.MagmaTextSecondary
import com.magma.player.ui.theme.magmaSurface
import kotlinx.coroutines.delay

/** Karaoke view: the sung line is bright and stays in sight; tapping a line jumps there. [lyrics] is null while loading. */
@Composable
internal fun LyricsPanel(
    lyrics: Lyrics?,
    positionNow: () -> Long,
    onSeek: (Long) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.magmaSurface(refract = false, fill = MagmaPanel), contentAlignment = Alignment.Center) {
        when {
            lyrics == null -> Unit
            lyrics.lines.isEmpty() -> Column(
                Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.lyrics_empty), style = MaterialTheme.typography.titleMedium,
                    color = MagmaTextPrimary, textAlign = TextAlign.Center)
                Text(stringResource(R.string.lyrics_empty_detail), style = MaterialTheme.typography.bodyMedium,
                    color = MagmaTextSecondary, textAlign = TextAlign.Center)
                OutlinedButton(onClick = onImport) { Text(stringResource(R.string.lyrics_import)) }
            }
            else -> LyricLines(lyrics, positionNow, onSeek)
        }
    }
}

@Composable
private fun LyricLines(lyrics: Lyrics, positionNow: () -> Long, onSeek: (Long) -> Unit) {
    val motion = LocalMagmaMotion.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val position by rememberUpdatedState(positionNow)
    val list = rememberLazyListState()
    var active by remember(lyrics) { mutableIntStateOf(lyrics.lineAt(positionNow())) }
    var follow by remember(lyrics) { mutableStateOf(true) }
    val dragged by list.interactionSource.collectIsDraggedAsState()

    if (lyrics.synced) {
        LaunchedEffect(lyrics, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    active = lyrics.lineAt(position())
                    delay(80)
                }
            }
        }
        // Reading ahead by hand pauses the automatic scroll for a moment.
        LaunchedEffect(dragged) {
            if (dragged) follow = false else if (!follow) {
                delay(3_000)
                follow = true
            }
        }
    }
    var placed by remember(lyrics) { mutableStateOf(false) }
    LaunchedEffect(lyrics, active, follow) {
        if (!follow) return@LaunchedEffect
        val line = active.coerceAtLeast(0)
        val above = -list.layoutInfo.viewportSize.height / 3
        if (motion && placed) list.animateScrollToItem(line, above) else list.scrollToItem(line, above)
        placed = true
    }

    LazyColumn(
        Modifier.fillMaxSize(), state = list,
        contentPadding = PaddingValues(vertical = 20.dp),
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            val current = index == active
            val color by animateColorAsState(
                if (current || !lyrics.synced) MagmaTextPrimary else MagmaTextPrimary.copy(alpha = .42f),
                if (motion) tween(220) else snap(), label = "Lyric line",
            )
            val time = line.timeMs
            Text(
                text = line.text.ifEmpty { if (lyrics.synced) "♪" else "" },
                modifier = Modifier.fillMaxWidth()
                    .then(if (time == null) Modifier else Modifier.semantics { selected = current }
                        .tactileClickable { onSeek(time); active = index; follow = true })
                    .padding(horizontal = 20.dp, vertical = if (lyrics.synced) 9.dp else 3.dp),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = if (lyrics.synced) 25.sp else 19.sp,
                    lineHeight = if (lyrics.synced) 32.sp else 27.sp,
                    fontWeight = if (lyrics.synced) FontWeight.Bold else FontWeight.Medium,
                ),
                color = color,
            )
        }
    }
}
