package com.magma.player.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.zIndex
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.foundation.layout.BoxWithConstraints
import com.magma.player.ui.components.LyricsPanel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.magma.player.ui.components.PlaybackQueueSheet
import com.magma.player.ui.components.VinylTurntable
import com.magma.player.ui.components.LocalPlayerMode
import com.magma.player.ui.components.PlayerMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import com.magma.player.ui.feedback.DropdownMenuItem
import com.magma.player.ui.feedback.LocalMagmaHaptics
import com.magma.player.ui.feedback.TouchFeedback
import com.magma.player.ui.theme.MagmaMotionTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.animation.core.tween
import com.magma.player.ui.atmosphere.LocalMagmaMotion
import com.magma.player.ui.components.MagmaWaveform
import com.magma.player.ui.components.PlaybackIcon
import com.magma.player.ui.atmosphere.magmaPress
import com.magma.player.ui.atmosphere.weatherSurface
import com.magma.player.ui.theme.MagmaStyle
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import com.magma.player.ui.feedback.tactileClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import com.magma.player.ui.feedback.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magma.player.R
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.magma.player.ui.theme.LocalMagmaStyle
import com.magma.player.ui.theme.magmaSurface
import com.magma.player.ui.theme.MagmaDesign
import com.magma.player.ui.theme.tabularFigures
import com.magma.player.data.model.AudioInfo
import com.magma.player.data.model.DeviceAudioCapability
import com.magma.player.data.model.Track
import com.magma.player.ui.components.InfoChip
import com.magma.player.ui.theme.MagmaBlack
import com.magma.player.ui.theme.MagmaDeep
import com.magma.player.ui.theme.MagmaEmber
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.ui.theme.MagmaRed
import com.magma.player.ui.theme.MagmaSurface
import com.magma.player.ui.theme.MagmaTextPrimary
import com.magma.player.ui.theme.MagmaTextSecondary
import com.magma.player.util.formatBitDepth
import com.magma.player.util.formatBitrate
import com.magma.player.util.formatChannels
import com.magma.player.util.formatDuration
import com.magma.player.util.formatFileSize
import com.magma.player.util.formatRemaining
import com.magma.player.util.formatSampleRate
import com.magma.player.util.msFromProgress
import com.magma.player.util.progressOf
import androidx.media3.common.Player

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NowPlayingScreen(
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    viewModel: NowPlayingViewModel = hiltViewModel(),
    shared: SharedTransitionScope? = null,
    visibility: AnimatedVisibilityScope? = null,
    artworkKey: String? = null,
) {
    val track by viewModel.currentTrack.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    // Ticks twice a second: read it only inside the small parts that show it, or the whole screen is rebuilt.
    val positionState = viewModel.positionMs.collectAsStateWithLifecycle()
    val duration by viewModel.durationMs.collectAsStateWithLifecycle()
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val activeEntry by viewModel.activeEntry.collectAsStateWithLifecycle()
    val playback by viewModel.turntable.collectAsStateWithLifecycle()
    val slowVinyl by viewModel.slowVinyl.collectAsStateWithLifecycle()
    val shuffle by viewModel.shuffle.collectAsStateWithLifecycle()
    val repeatMode by viewModel.repeatMode.collectAsStateWithLifecycle()
    val buffering by viewModel.buffering.collectAsStateWithLifecycle()
    val audioInfo by viewModel.audioInfo.collectAsStateWithLifecycle()
    val capability by viewModel.capability.collectAsStateWithLifecycle()

    var showQueue by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // The song may change while the file picker is open: remember which one asked.
    var lyricsFor by remember { mutableStateOf<Track?>(null) }
    val lyricsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        val target = lyricsFor ?: track
        if (picked != null && target != null) viewModel.importLyrics(target, picked) {
            Toast.makeText(context, R.string.lyrics_import_failed, Toast.LENGTH_LONG).show()
        }
    }
    // Phones have no common type for .lrc files, so every file is offered.
    val pickLyrics = { lyricsFor = track; lyricsPicker.launch(arrayOf("*/*")) }
    BackHandler(enabled = showLyrics) { showLyrics = false }
    var scrubbing by remember(track?.uri) { mutableStateOf<Float?>(null) }
    val motion = LocalMagmaMotion.current
    val style = LocalMagmaStyle.current
    val gestureMode = LocalPlayerMode.current == PlayerMode.VINYL
    val height = LocalConfiguration.current.screenHeightDp
    val coverMax = if (gestureMode) {
        if (height < 565) (height * .64f).dp else 520.dp
    } else if (height < 565) 208.dp else 380.dp
    val haptics = LocalMagmaHaptics.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissDistance = with(density) { 106.dp.toPx() }
    val dismissVelocity = with(density) { 800.dp.toPx() }
    var pull by remember { mutableFloatStateOf(0f) }
    var settle by remember { mutableStateOf<Job?>(null) }
    val dismissDrag = rememberDraggableState { drag ->
        pull = (pull + drag).coerceIn(0f, dismissDistance * 2.4f)
    }

    if (showQueue) {
        PlaybackQueueSheet(queue, activeEntry, onDismiss = { showQueue = false },
            onPlay = viewModel::playFromQueue, onMove = viewModel::moveQueueItem,
            onRemove = viewModel::removeQueueItem, onRestore = viewModel::restoreQueueItem)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = if (motion) pull * .72f else 0f }
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        /* ---- top bar ---- */
        // With the lyrics open the record passes behind the buttons, so each gets a dark plate.
        val plate = if (!showLyrics) Modifier else Modifier.drawBehind { drawCircle(Color(0x8F0B0A10), 20.dp.toPx()) }
        Row(
            modifier = Modifier
                .zIndex(1f)
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (showLyrics) showLyrics = false else onBack() }, modifier = plate) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.navigate_up),
                    tint = MagmaTextPrimary,
                )
            }
            // On the left, clear of the tonearm.
            if (track != null && showLyrics && lyrics?.lines?.isNotEmpty() == true) IconButton(onClick = pickLyrics, modifier = plate) {
                Icon(Icons.Filled.UploadFile, stringResource(R.string.lyrics_import), tint = MagmaTextPrimary)
            }
            Text(
                text = if (showLyrics) "" else stringResource(R.string.nav_now_playing),
                style = MaterialTheme.typography.labelLarge,
                color = MagmaTextSecondary,
                letterSpacing = 3.sp,
                modifier = Modifier.weight(1f)
                    .draggable(
                        dismissDrag, Orientation.Vertical,
                        onDragStarted = { settle?.cancel() },
                        onDragStopped = { velocity ->
                            if (pull >= dismissDistance || (pull > dismissDistance * .27f && velocity >= dismissVelocity)) {
                                haptics.pulse(TouchFeedback.CONFIRM)
                                onBack()
                            } else if (motion) {
                                settle = scope.launch {
                                    Animatable(pull).animateTo(0f, MagmaMotionTokens.Glide) { pull = value }
                                }
                            } else pull = 0f
                        },
                    ).padding(vertical = 12.dp),
            )
            if (track != null) {
                IconButton(onClick = { showLyrics = !showLyrics }, modifier = plate) {
                    Icon(Icons.Filled.Lyrics, stringResource(R.string.lyrics_title),
                        tint = if (showLyrics) MagmaOrange else MagmaTextPrimary)
                }
            }
            if (gestureMode && track != null && !showLyrics) {
                GesturePlaybackOptions(shuffle, repeatMode, viewModel::toggleShuffle, viewModel::cycleRepeat)
            }
            IconButton(onClick = onOpenEqualizer, modifier = plate) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = stringResource(R.string.nav_equalizer),
                    tint = MagmaOrange,
                )
            }
        }

        if (track == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.media_player_empty),
                    color = MagmaTextSecondary,
                )
            }
            return@Column
        }

        val current = track ?: return@Column

        val titles: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = current.title,
                    modifier = if (motion) Modifier.basicMarquee() else Modifier,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MagmaTextPrimary,
                    maxLines = if (motion) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = listOf(current.artist, current.album)
                        .filter { it.isNotBlank() && it != "Sconosciuto" }
                        .joinToString("  ·  "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MagmaTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
        val progress: @Composable () -> Unit = {
            val position = positionState.value
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                MagmaWaveform(
                    track = current,
                    sampledPositionMs = position,
                    durationMs = duration,
                    scrubbing = scrubbing,
                    positionNow = viewModel.controller::positionForDrawing,
                    playing = isPlaying,
                    onChange = { scrubbing = it },
                    onSeek = {
                        val target = scrubbing
                        scrubbing = null
                        if (target != null) viewModel.seekTo(msFromProgress(target, duration))
                    },
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = formatDuration(position),
                        style = MaterialTheme.typography.bodySmall.tabularFigures(),
                        color = MagmaTextSecondary,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = formatRemaining(position, duration),
                        style = MaterialTheme.typography.bodySmall.tabularFigures(),
                        color = MagmaTextSecondary,
                    )
                }
            }
        }

        if (showLyrics) {
            LyricsLayout(
                vinyl = { modifier ->
                    VinylTurntable(
                        track = current, entry = activeEntry, playback = playback, slow = slowVinyl,
                        progress = scrubbing ?: progressOf(positionState.value, duration),
                        onToggle = viewModel::togglePlayPause, onNext = viewModel::next,
                        onPrevious = viewModel::skipToPreviousTrack, modifier = modifier,
                    )
                },
                panel = { modifier ->
                    LyricsPanel(lyrics, viewModel.controller::positionForDrawing, viewModel::seekTo, pickLyrics, modifier)
                },
                titles = titles, progress = progress,
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
            contentPadding = PaddingValues(bottom = MagmaDesign.SectionGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            /* ---- artwork ---- */
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (gestureMode) 2.dp else MagmaDesign.ScreenMargin,
                            vertical = if (gestureMode) 9.dp else 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    VinylTurntable(
                        track = current, entry = activeEntry, playback = playback, slow = slowVinyl,
                        progress = scrubbing ?: progressOf(positionState.value, duration),
                        onToggle = viewModel::togglePlayPause, onNext = viewModel::next,
                        onPrevious = viewModel::skipToPreviousTrack,
                        shared = shared, visibility = visibility, artworkKey = artworkKey,
                        modifier = Modifier.widthIn(max = coverMax).fillMaxWidth(),
                    )
                }
            }

            item { titles() }
            item { progress() }

            /* ---- transport controls ---- */
            if (!gestureMode) item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { viewModel.toggleShuffle() }) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = stringResource(R.string.shuffle),
                            tint = if (shuffle) MagmaOrange else MagmaTextSecondary,
                        )
                    }
                    IconButton(onClick = { viewModel.previous() }) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = stringResource(R.string.previous),
                            tint = MagmaTextPrimary,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(if (style == MagmaStyle.LIQUID_GLASS) CircleShape else MagmaDesign.shape(style))
                            .background(
                                Brush.linearGradient(listOf(MagmaRed, MagmaOrange))
                            )
                            .weatherSurface("transport").magmaPress { viewModel.togglePlayPause() },
                        contentAlignment = Alignment.Center,
                    ) {
                        PlaybackIcon(playback.offersPause, MaterialTheme.colorScheme.onPrimary, 40.dp)
                    }
                    IconButton(onClick = { viewModel.next() }) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = stringResource(R.string.next),
                            tint = MagmaTextPrimary,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    IconButton(onClick = { viewModel.cycleRepeat() }) {
                        Icon(
                            imageVector = when (repeatMode) {
                                Player.REPEAT_MODE_ONE -> Icons.Filled.RepeatOne
                                else -> Icons.Filled.Repeat
                            },
                            contentDescription = stringResource(R.string.repeat),
                            tint = when (repeatMode) {
                                Player.REPEAT_MODE_OFF -> MagmaTextSecondary
                                else -> MagmaOrange
                            },
                        )
                    }
                }
            }
            item {
                if (playback.error) {
                    Text(stringResource(R.string.player_track_error), color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp))
                } else if (buffering) {
                    Text(
                        text = stringResource(R.string.audio_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MagmaOrange,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
                        .magmaSurface().tactileClickable { showQueue = true }.padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.queue_sheet_title),
                            style = MaterialTheme.typography.titleMedium, color = MagmaTextPrimary)
                        Text(pluralStringResource(R.plurals.track_count, queue.size, queue.size),
                            style = MaterialTheme.typography.bodySmall, color = MagmaTextSecondary)
                    }
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, tint = MagmaTextSecondary)
                }
            }
            /* ---- audio information ---- */
            item {
                SectionToggle(
                    title = stringResource(R.string.audio_information),
                    subtitle = audioInfo?.formatLabel ?: stringResource(R.string.audio_information_details),
                    expanded = showInfo,
                    onToggle = { showInfo = !showInfo },
                )
            }

            item {
                AnimatedVisibility(
                    visible = showInfo,
                    enter = expandVertically(tween(if (motion) 260 else 0)) + fadeIn(tween(if (motion) 230 else 0)),
                    exit = shrinkVertically(tween(if (motion) 210 else 0)) + fadeOut(tween(if (motion) 170 else 0)),
                ) {
                    AudioInfoPanel(
                        info = audioInfo,
                        capability = capability,
                        track = current,
                        onReprobe = viewModel::reprobe,
                    )
                }
            }
        }
    }
}

@Composable
private fun GesturePlaybackOptions(
    shuffle: Boolean, repeat: Int, onShuffle: () -> Unit, onRepeat: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.player_options), tint = MagmaTextPrimary)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.shuffle)) },
                leadingIcon = { Icon(Icons.Filled.Shuffle, null, tint = if (shuffle) MagmaOrange else MagmaTextSecondary) },
                onClick = { onShuffle() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.repeat)) },
                leadingIcon = {
                    Icon(if (repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        null, tint = if (repeat != Player.REPEAT_MODE_OFF) MagmaOrange else MagmaTextSecondary)
                },
                onClick = { onRepeat() },
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/* Pieces                                                              */
/* ------------------------------------------------------------------ */

@Composable
private fun SectionToggle(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).tactileClickable(onClick = onToggle)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MagmaTextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MagmaTextSecondary,
            )
        }
        Icon(
            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp
            else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = MagmaTextSecondary,
        )
    }
}

@Composable
private fun AudioInfoPanel(
    info: AudioInfo?,
    capability: DeviceAudioCapability?,
    track: Track,
    onReprobe: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            if (info == null) {
                Text(
                    text = stringResource(R.string.info_reading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MagmaTextSecondary,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                InfoRow(stringResource(R.string.info_format), "${info.formatLabel} · ${if (info.lossless) "lossless" else "lossy"}")
                InfoRow(stringResource(R.string.info_codec), info.codecMime?.substringAfter('/')?.uppercase() ?: "—")
                InfoRow(stringResource(R.string.info_sample_rate), formatSampleRate(info.sampleRateHz))
                InfoRow(
                    stringResource(R.string.info_bit_depth),
                    if (info.bitDepth != null) {
                        "${formatBitDepth(info.bitDepth)} (${info.bitDepthSource})"
                    } else {
                        "non disponibile per questo formato"
                    },
                )
                InfoRow(stringResource(R.string.info_channels), formatChannels(info.channelCount))
                InfoRow(
                    stringResource(R.string.info_bitrate),
                    buildString {
                        append(formatBitrate(info.bitrateKbps ?: 0))
                        if (info.bitrateComputed) append("  (calcolato dal file)")
                    },
                )
                InfoRow(stringResource(R.string.info_size), formatFileSize(track.sizeBytes))
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.info_device),
                style = MaterialTheme.typography.labelMedium,
                color = MagmaTextSecondary,
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (capability == null) {
                Text(
                    text = stringResource(R.string.info_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MagmaTextSecondary,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoChip(
                        label = stringResource(R.string.info_output),
                        value = "${formatSampleRate(capability.nativeSampleRateHz)} / " +
                            formatBitDepth(capability.nativeBitDepth),
                        modifier = Modifier.weight(1f),
                    )
                    InfoChip(
                        label = stringResource(R.string.info_transport),
                        value = capability.transport ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoChip(
                        label = stringResource(R.string.info_encodings),
                        value = capability.encodings.joinToString(", ").ifBlank { "—" },
                        modifier = Modifier.weight(1f),
                    )
                    InfoChip(
                        label = stringResource(R.string.info_max_channels),
                        value = capability.maxChannelCount?.toString() ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                }
                capability.outputName?.let {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.info_current_output, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MagmaTextSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = androidx.compose.ui.res.stringResource(R.string.audio_info_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MagmaTextSecondary,
                lineHeight = 18.sp,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.tactileClickable(onClick = onReprobe),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = MagmaOrange,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.info_reprobe),
                    style = MaterialTheme.typography.labelMedium,
                    color = MagmaOrange,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MagmaTextSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MagmaTextPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

/** A record rising out of the top edge of the screen, the words in the middle, title and time at the bottom. */
@Composable
private fun LyricsLayout(
    vinyl: @Composable (Modifier) -> Unit,
    panel: @Composable (Modifier) -> Unit,
    titles: @Composable () -> Unit,
    progress: @Composable () -> Unit,
) {
    val motion = LocalMagmaMotion.current
    val enter = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
    // Status bar plus the button row above this layout: the record is centred on the edge of the screen itself.
    val above = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 56.dp
    BoxWithConstraints(Modifier.widthIn(max = 680.dp).fillMaxSize()) {
        // On a sideways phone the words need the room more than the record does.
        val tall = maxHeight > 440.dp
        val record = minOf(maxWidth, maxHeight * .5f)
        if (tall) {
            // It starts where the full player shows it and glides up.
            vinyl(Modifier.align(Alignment.TopCenter).offset(y = -above - record / 2).requiredSize(record)
                .graphicsLayer { translationY = (1f - enter.value) * (above.toPx() + size.height * .53f) })
        }
        Column(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = enter.value
                translationY = (1f - enter.value) * 48.dp.toPx()
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (tall) Spacer(Modifier.height((record * .47f - above).coerceAtLeast(0.dp)))
            panel(Modifier.padding(top = 10.dp, bottom = 8.dp).fillMaxWidth(.93f).weight(1f))
            titles()
            progress()
        }
    }
}
