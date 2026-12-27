package com.magma.player.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.magma.player.data.repository.MusicLibraryRepository
import com.magma.player.ui.feedback.Button

import com.magma.player.ui.navigation.LocalDockInset
import com.magma.player.ui.atmosphere.titleResource
import com.magma.player.ui.navigation.trackArtworkMotion
import androidx.compose.foundation.background
import com.magma.player.ui.atmosphere.magmaPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magma.player.R
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.magma.player.ui.theme.MagmaDesign
import com.magma.player.ui.theme.magmaSurface
import com.magma.player.weather.WeatherUiState
import kotlin.math.roundToInt
import com.magma.player.data.model.Track
import com.magma.player.ui.components.AddToPlaylistDialog
import com.magma.player.ui.components.AlbumArt
import com.magma.player.ui.components.EmptyState
import com.magma.player.ui.components.MenuItem
import com.magma.player.ui.components.SectionHeader
import com.magma.player.ui.components.TrackRow
import com.magma.player.ui.atmosphere.weatherLandingSurface
import com.magma.player.ui.player.PlayerViewModel
import com.magma.player.ui.theme.MagmaDeep
import com.magma.player.ui.theme.MagmaEmber
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.ui.theme.MagmaRed
import com.magma.player.ui.theme.MagmaSurface
import com.magma.player.ui.theme.MagmaTextPrimary
import com.magma.player.ui.theme.MagmaTextSecondary

@Composable
fun HomeScreen(
    weather: WeatherUiState,
    onOpenAtmosphere: () -> Unit,
    onPlayTrack: (Track, List<Track>, String) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenLibraryTab: (String) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val isLoaded by viewModel.isLoaded.collectAsStateWithLifecycle()
    val hasPermission by viewModel.hasPermission.collectAsStateWithLifecycle()

    val playing by playerViewModel.currentTrack.collectAsStateWithLifecycle()

    var playlistTarget by remember { mutableStateOf<Track?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        HomeHeader(
            isScanning = isScanning,
            onRefresh = viewModel::refresh,
            weather = weather,
            onOpenAtmosphere = onOpenAtmosphere,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp + LocalDockInset.current),
        ) {
            if (!hasPermission) {
                item { PermissionCard(onGranted = viewModel::refresh) }
                return@LazyColumn
            }

            if (tracks.isEmpty()) {
                item {
                    if (isScanning || !isLoaded) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = MagmaOrange,
                            )
                        }
                    } else {
                        EmptyState(
                            message = stringResource(R.string.media_empty_home),
                            hint = stringResource(R.string.home_no_library_hint),
                            icon = Icons.Filled.LibraryMusic,
                        )
                    }
                }
                return@LazyColumn
            }

            if (recent.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = stringResource(R.string.media_recent),
                        actionLabel = stringResource(R.string.media_all),
                        onAction = { onOpenLibraryTab("tracks") },
                    )
                    LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = MagmaDesign.ScreenMargin,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(MagmaDesign.CardGap),
                    ) {
                        items(recent.take(20), key = { it.uri }) { track ->
                            RecentCard(track = track) { onPlayTrack(track, recent, "recent") }
                        }
                    }
                }
            }

            if (albums.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = stringResource(R.string.media_albums),
                        actionLabel = stringResource(R.string.media_all),
                        onAction = { onOpenLibraryTab("albums") },
                    )
                    LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = MagmaDesign.ScreenMargin,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(MagmaDesign.CardGap),
                    ) {
                        items(albums.take(20), key = { it.album.key }) { entry ->
                            AlbumCard(
                                artUri = entry.album.artUri,
                                title = entry.album.title,
                                subtitle = entry.album.artist,
                                onClick = { onPlayTrack(entry.tracks.first(), entry.tracks, "section") },
                            )
                        }
                    }
                }
            }

            if (artists.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = stringResource(R.string.media_artists),
                        actionLabel = stringResource(R.string.media_all),
                        onAction = { onOpenLibraryTab("artists") },
                    )
                    LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = MagmaDesign.ScreenMargin,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(MagmaDesign.CardGap),
                    ) {
                        items(artists.take(20), key = { it.artist.name }) { entry ->
                            AlbumCard(
                                artUri = entry.tracks.firstOrNull()?.albumArtUri,
                                title = entry.artist.name,
                                subtitle = "${entry.artist.albumCount} album",
                                round = true,
                                onClick = { onPlayTrack(entry.tracks.first(), entry.tracks, "section") },
                            )
                        }
                    }
                }
            }

            if (playlists.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = stringResource(R.string.nav_playlists),
                        actionLabel = stringResource(R.string.media_all_feminine),
                        onAction = { onOpenLibraryTab("playlists") },
                    )
                    LazyRow(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = MagmaDesign.ScreenMargin,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(MagmaDesign.CardGap),
                    ) {
                        items(playlists, key = { it.id }) { playlist ->
                            PlaylistCard(
                                title = playlist.name,
                                subtitle = pluralStringResource(R.plurals.track_count, playlist.trackCount, playlist.trackCount),
                                onClick = { onOpenPlaylist(playlist.id) },
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.media_all_tracks),
                    actionLabel = stringResource(R.string.media_see_all),
                    onAction = { onOpenLibraryTab("tracks") },
                )
            }

            items(tracks.take(30), key = { it.uri }) { track ->
                TrackRow(
                    track = track,
                    modifier = Modifier.padding(horizontal = MagmaDesign.ScreenMargin, vertical = 3.dp)
                        .weatherLandingSurface(track.uri).magmaSurface(),
                    isCurrent = track.uri == playing?.uri,
                    onClick = { onPlayTrack(track, tracks, "row") },
                    menuItems = listOf(
                        MenuItem(stringResource(R.string.media_play_next), Icons.Filled.SkipNext) {
                            playerViewModel.controller.addToQueue(track, playNext = true)
                        },
                        MenuItem(stringResource(R.string.media_add_queue), Icons.Filled.PlaylistAdd) {
                            playerViewModel.controller.addToQueue(track, playNext = false)
                        },
                        MenuItem(stringResource(R.string.add_to_playlist), Icons.Filled.QueueMusic) {
                            playlistTarget = track
                        },
                    ),
                )
            }

            item {
                Text(
                    text = if (isScanning) stringResource(R.string.library_scanning) else pluralStringResource(R.plurals.track_count, tracks.size, tracks.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MagmaTextSecondary,
                    modifier = Modifier.padding(horizontal = MagmaDesign.ScreenMargin, vertical = 20.dp),
                )
            }
        }
    }

    AddToPlaylistDialog(
        track = playlistTarget,
        playlists = playlists,
        onDismiss = { playlistTarget = null },
        onAddTo = { id -> playlistTarget?.let { viewModel.addToPlaylist(id, it) } },
        onCreateAndAdd = { name ->
            playlistTarget?.let { viewModel.createPlaylistAndAdd(name, it) }
        },
    )
}

/* ------------------------------------------------------------------ */
/* Pieces                                                              */
/* ------------------------------------------------------------------ */

@Composable
private fun HomeHeader(
    isScanning: Boolean,
    onRefresh: () -> Unit,
    weather: WeatherUiState,
    onOpenAtmosphere: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MagmaDesign.ScreenMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = androidx.compose.ui.res.painterResource(R.drawable.magma_play_mark),
                contentDescription = null, modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text("MAGMA", style = MaterialTheme.typography.headlineLarge.copy(
                    fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, letterSpacing = 1.15.sp,
                    fontSize = 31.sp, lineHeight = 32.sp),
                    color = MagmaTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (isScanning) stringResource(R.string.library_scanning) else "PLAYER",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold, letterSpacing = if (isScanning) 0.sp else 3.2.sp),
                    color = if (isScanning) MagmaTextSecondary else MagmaOrange,
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.refresh_library),
                    tint = if (isScanning) MagmaOrange else MagmaTextSecondary)
            }
        }
        weather.snapshot?.let { current ->
            val condition = if (weather.stale) stringResource(R.string.weather_saved_condition, stringResource(current.condition.titleResource()))
                else stringResource(current.condition.titleResource())
            Row(
                Modifier.fillMaxWidth().heightIn(min = MagmaDesign.TouchTarget).magmaSurface().magmaPress(onOpenAtmosphere)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Cloud, contentDescription = null, tint = MagmaOrange, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.weather_temperature, current.temperature.roundToInt()),
                    color = MagmaOrange, style = MaterialTheme.typography.titleSmall)
                Text(condition, modifier = Modifier.weight(1f), color = MagmaTextPrimary,
                    style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun RecentCard(track: Track, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(116.dp)
            .magmaPress(onClick = onClick),
    ) {
        AlbumArt(
            uri = track.albumArtUri,
            identity = track.uri,
            modifier = Modifier
                .size(116.dp).trackArtworkMotion(track.uri, "recent")
                .clip(RoundedCornerShape(10.dp)),
            cornerRadius = 10.dp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = MagmaTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MagmaTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AlbumCard(
    artUri: String?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    round: Boolean = false,
) {
    Column(
        modifier = Modifier
            .width(126.dp)
            .magmaPress(onClick = onClick),
    ) {
        AlbumArt(
            uri = artUri,
            identity = "$title|$subtitle",
            modifier = Modifier
                .size(126.dp)
                .clip(RoundedCornerShape(if (round) 63.dp else 10.dp)),
            cornerRadius = if (round) 63.dp else 10.dp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MagmaTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MagmaTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlaylistCard(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(140.dp)
            .clip(RoundedCornerShape(12.dp))
            .magmaSurface()
            .magmaPress(onClick = onClick)
            .padding(14.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Album,
            contentDescription = null,
            tint = MagmaEmber,
            modifier = Modifier.size(28.dp),
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MagmaTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MagmaTextSecondary,
        )
    }
}

@Composable
fun PermissionCard(onGranted: () -> Unit) {
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onGranted()
        // Android stops showing the dialog after repeated refusals: only the app settings can grant it then.
        else if ((context as? Activity)?.shouldShowRequestPermissionRationale(MusicLibraryRepository.AUDIO_PERMISSION) == false) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)))
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.LibraryMusic,
            contentDescription = null,
            tint = MagmaRed,
            modifier = Modifier.size(52.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.media_grant),
            style = MaterialTheme.typography.titleMedium,
            color = MagmaTextPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.home_access_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MagmaTextSecondary,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = { request.launch(MusicLibraryRepository.AUDIO_PERMISSION) },
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = MagmaRed,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(stringResource(R.string.media_grant_action))
        }
    }
}
