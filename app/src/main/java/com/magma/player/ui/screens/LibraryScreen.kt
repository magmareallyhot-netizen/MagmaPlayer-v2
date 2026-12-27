package com.magma.player.ui.screens

import androidx.compose.ui.res.stringResource
import com.magma.player.ui.navigation.LocalDockInset
import androidx.compose.ui.res.pluralStringResource
import com.magma.player.R

import com.magma.player.ui.navigation.LocalDockInset
import androidx.compose.foundation.background
import com.magma.player.ui.atmosphere.magmaPress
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.DropdownMenu
import com.magma.player.ui.feedback.DropdownMenuItem
import androidx.compose.material3.Icon
import com.magma.player.ui.feedback.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magma.player.data.model.Track
import com.magma.player.data.repository.PrefsStore
import com.magma.player.ui.components.AddToPlaylistDialog
import com.magma.player.ui.components.AlbumArt
import com.magma.player.ui.components.EmptyState
import com.magma.player.ui.components.MenuItem
import com.magma.player.ui.components.TrackRow
import com.magma.player.ui.player.PlayerViewModel
import com.magma.player.ui.theme.MagmaDeep
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.ui.theme.MagmaSurface
import com.magma.player.ui.theme.MagmaTextPrimary
import com.magma.player.ui.theme.MagmaTextSecondary

private val tabs = listOf(
    PrefsStore.TAB_TRACKS to R.string.media_tracks,
    PrefsStore.TAB_ALBUMS to R.string.media_albums,
    PrefsStore.TAB_ARTISTS to R.string.media_artists,
)

private val sortLabels = mapOf(
    PrefsStore.SORT_TITLE to R.string.media_title,
    PrefsStore.SORT_ARTIST to R.string.media_artist,
    PrefsStore.SORT_ALBUM to R.string.media_albums,
    PrefsStore.SORT_DURATION to R.string.media_duration,
    PrefsStore.SORT_NEWEST to R.string.media_newest,
)

@Composable
fun LibraryScreen(
    initialTab: String?,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenNowPlaying: () -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val tracks by viewModel.visibleTracks.collectAsStateWithLifecycle()
    val allTracks by viewModel.tracks.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val isLoaded by viewModel.isLoaded.collectAsStateWithLifecycle()
    val hasPermission by viewModel.hasPermission.collectAsStateWithLifecycle()

    var playlistTarget by remember { mutableStateOf<Track?>(null) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    // Apply the deep link tab (?tab=albums) once.
    var appliedInitialTab by remember { mutableStateOf(false) }
    if (!appliedInitialTab && initialTab != null) {
        appliedInitialTab = true
        when (initialTab) {
            PrefsStore.TAB_ALBUMS, PrefsStore.TAB_ARTISTS, PrefsStore.TAB_TRACKS ->
                viewModel.onTabChange(initialTab)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        /* ---- header ---- */
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.library_upper),
                style = MaterialTheme.typography.headlineMedium,
                color = MagmaOrange,
            )
            Spacer(modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { sortMenuOpen = true }) {
                    Icon(
                        imageVector = Icons.Filled.UnfoldMore,
                        contentDescription = stringResource(R.string.media_sort),
                        tint = MagmaTextSecondary,
                    )
                }
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false },
                ) {
                    sortLabels.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(label),
                                    color = if (value == sortMode) MagmaOrange
                                    else MagmaTextPrimary,
                                )
                            },
                            onClick = {
                                viewModel.onSortChange(value)
                                sortMenuOpen = false
                            },
                        )
                    }
                }
            }
            IconButton(onClick = viewModel::refresh) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.common_refresh),
                    tint = if (isScanning) MagmaOrange else MagmaTextSecondary,
                )
            }
        }

        /* ---- search ---- */
        OutlinedTextField(
            value = query,
            onValueChange = viewModel::onQueryChange,
            singleLine = true,
            placeholder = { Text(stringResource(R.string.search_hint), color = MagmaTextSecondary) },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = MagmaTextSecondary)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                        Icon(
                            Icons.Filled.Clear,
                            contentDescription = stringResource(R.string.media_clear_search),
                            tint = MagmaTextSecondary,
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MagmaOrange,
                unfocusedBorderColor = MagmaTextSecondary.copy(alpha = 0.4f),
                focusedTextColor = MagmaTextPrimary,
                unfocusedTextColor = MagmaTextPrimary,
                cursorColor = MagmaOrange,
                focusedContainerColor = MagmaSurface,
                unfocusedContainerColor = MagmaSurface,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )

        /* ---- tabs ---- */
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tabs.forEach { (value, label) ->
                val selected = tab == value
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MagmaOrange else MagmaTextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) MagmaSurface else MagmaDeep)
                        .magmaPress { viewModel.onTabChange(value) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        /* ---- content ---- */
        if (!hasPermission) {
            PermissionCard(onRequest = viewModel::refresh)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp + LocalDockInset.current),
            ) {
                when (tab) {
                    PrefsStore.TAB_ALBUMS -> {
                        if (albums.isEmpty()) {
                            item { EmptyState(stringResource(R.string.media_no_album)) }
                        }
                        items(albums, key = { it.album.key }) { entry ->
                            LibraryAlbumRow(
                                artUri = entry.album.artUri,
                                title = entry.album.title,
                                subtitle = listOf(entry.album.artist, pluralStringResource(R.plurals.track_count, entry.tracks.size, entry.tracks.size)).joinToString(" · "),
                                onClick = {
                                    onPlayTrack(entry.tracks.first(), entry.tracks)
                                },
                            )
                        }
                    }

                    PrefsStore.TAB_ARTISTS -> {
                        if (artists.isEmpty()) {
                            item { EmptyState(stringResource(R.string.media_no_artist)) }
                        }
                        items(artists, key = { it.artist.name }) { entry ->
                            LibraryAlbumRow(
                                artUri = entry.tracks.firstOrNull()?.albumArtUri,
                                title = entry.artist.name,
                                subtitle = "${entry.artist.albumCount} album · " +
                                    pluralStringResource(R.plurals.track_count, entry.artist.trackCount, entry.artist.trackCount),
                                round = true,
                                onClick = {
                                    onPlayTrack(entry.tracks.first(), entry.tracks)
                                },
                            )
                        }
                    }

                    else -> {
                        if (tracks.isEmpty()) {
                            item {
                                if (isScanning || !isLoaded) {
                                    Spacer(modifier = Modifier.height(48.dp))
                                    androidx.compose.material3.CircularProgressIndicator(
                                        color = MagmaOrange,
                                        modifier = Modifier.size(36.dp),
                                    )
                                } else if (query.isNotBlank()) {
                                    EmptyState(
                                        message = stringResource(R.string.library_no_results, query),
                                        icon = Icons.Filled.Search,
                                    )
                                } else {
                                    EmptyState(
                                        message = stringResource(R.string.media_empty_library),
                                        hint = stringResource(R.string.library_empty_hint),
                                        icon = Icons.Filled.Album,
                                    )
                                }
                            }
                        }
                        items(tracks, key = { it.uri }) { track ->
                            TrackRow(
                                track = track,
                                isCurrent = false,
                                onClick = { onPlayTrack(track, tracks) },
                                menuItems = listOf(
                                    MenuItem(stringResource(R.string.media_play_next), Icons.Filled.SkipNext) {
                                        playerViewModel.controller.addToQueue(
                                            track,
                                            playNext = true,
                                        )
                                    },
                                    MenuItem(stringResource(R.string.media_add_queue), Icons.Filled.PlaylistAdd) {
                                        playerViewModel.controller.addToQueue(
                                            track,
                                            playNext = false,
                                        )
                                    },
                                    MenuItem(stringResource(R.string.add_to_playlist), Icons.Filled.QueueMusic) {
                                        playlistTarget = track
                                    },
                                ),
                            )
                        }
                    }
                }

                if (tab == PrefsStore.TAB_TRACKS && tracks.isNotEmpty()) {
                    item {
                        Text(
                            text = pluralStringResource(R.plurals.track_count, tracks.size, tracks.size) +
                                if (allTracks.size != tracks.size) {
                                    " su ${allTracks.size}"
                                } else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MagmaTextSecondary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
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

@Composable
private fun LibraryAlbumRow(
    artUri: String?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    round: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .magmaPress(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(
            uri = artUri,
            identity = "|",
            modifier = Modifier.size(48.dp),
            cornerRadius = if (round) 24.dp else 8.dp,
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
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
        Icon(
            imageVector = if (round) Icons.Filled.Person else Icons.Filled.Album,
            contentDescription = null,
            tint = MagmaTextSecondary.copy(alpha = 0.5f),
            modifier = Modifier.size(18.dp),
        )
    }
}
