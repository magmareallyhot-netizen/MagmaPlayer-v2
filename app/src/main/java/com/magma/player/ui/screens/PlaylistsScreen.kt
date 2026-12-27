package com.magma.player.ui.screens

import com.magma.player.ui.theme.MagmaPanel
import com.magma.player.R
import androidx.compose.ui.res.stringResource
import com.magma.player.ui.navigation.LocalDockInset
import com.magma.player.ui.navigation.trackArtworkMotion
import androidx.compose.ui.res.pluralStringResource

import com.magma.player.ui.navigation.LocalDockInset
import com.magma.player.ui.navigation.trackArtworkMotion
import androidx.compose.foundation.background
import com.magma.player.ui.atmosphere.magmaPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import com.magma.player.ui.feedback.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import com.magma.player.ui.feedback.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import com.magma.player.ui.feedback.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magma.player.data.model.PlaylistTrack
import com.magma.player.data.model.Track
import com.magma.player.ui.components.AlbumArt
import com.magma.player.ui.components.EmptyState
import com.magma.player.ui.components.MenuItem
import com.magma.player.ui.components.TrackRow
import com.magma.player.ui.player.PlayerViewModel
import com.magma.player.ui.theme.MagmaDeep
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.ui.theme.MagmaRed
import com.magma.player.ui.theme.MagmaSurface
import com.magma.player.ui.theme.MagmaTextPrimary
import com.magma.player.ui.theme.MagmaTextSecondary
import com.magma.player.util.formatDuration

/* ------------------------------------------------------------------ */
/* Playlist list                                                       */
/* ------------------------------------------------------------------ */

@Composable
fun PlaylistsScreen(
    onOpenPlaylist: (Long) -> Unit,
    onOpenNowPlaying: () -> Unit,
    viewModel: PlaylistsViewModel = hiltViewModel(),
) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()

    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var deleteTarget by remember { mutableStateOf<com.magma.player.data.model.Playlist?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.playlists_upper),
                style = MaterialTheme.typography.headlineMedium,
                color = MagmaOrange,
            )
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = { showCreate = true }) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.media_new_playlist),
                    tint = MagmaOrange,
                )
            }
        }

        if (playlists.isEmpty()) {
            EmptyState(
                message = stringResource(R.string.media_no_playlists),
                hint = stringResource(R.string.playlist_first_hint),
                icon = Icons.Filled.QueueMusic,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp + LocalDockInset.current),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .magmaPress { onOpenPlaylist(playlist.id) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MagmaPanel),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QueueMusic,
                                contentDescription = null,
                                tint = MagmaOrange,
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MagmaTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = pluralStringResource(com.magma.player.R.plurals.track_count, playlist.trackCount, playlist.trackCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MagmaTextSecondary,
                            )
                        }
                        IconButton(onClick = { renameTarget = playlist.id to playlist.name }) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.media_rename),
                                tint = MagmaTextSecondary,
                            )
                        }
                        IconButton(onClick = { deleteTarget = playlist }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.delete),
                                tint = MagmaTextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        NameDialog(
            title = stringResource(R.string.media_new_playlist),
            initial = "",
            onConfirm = {
                if (it.isNotBlank()) viewModel.create(it.trim())
                showCreate = false
            },
            onDismiss = { showCreate = false },
        )
    }

    renameTarget?.let { (id, current) ->
        NameDialog(
            title = stringResource(R.string.media_rename_playlist),
            initial = current,
            onConfirm = {
                if (it.isNotBlank()) viewModel.rename(id, it.trim())
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { playlist ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = MagmaSurface,
            title = { Text(stringResource(R.string.playlist_delete_title, playlist.name), color = MagmaTextPrimary) },
            text = {
                Text(
                    stringResource(R.string.playlist_delete_hint),
                    color = MagmaTextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(playlist.id)
                    deleteTarget = null
                }) { Text(stringResource(R.string.delete), color = MagmaRed) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel), color = MagmaTextSecondary)
                }
            },
        )
    }
}

/* ------------------------------------------------------------------ */
/* Playlist detail                                                     */
/* ------------------------------------------------------------------ */

@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenNowPlaying: () -> Unit,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()

    val playing by playerViewModel.currentTrack.collectAsStateWithLifecycle()

    var reorderMode by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, stringResource(R.string.navigate_up), tint = MagmaTextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist?.name ?: stringResource(R.string.nav_playlists),
                    style = MaterialTheme.typography.titleLarge,
                    color = MagmaTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pluralStringResource(com.magma.player.R.plurals.track_count, tracks.size, tracks.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MagmaTextSecondary,
                )
            }
            IconButton(onClick = { showRename = true }) {
                Icon(Icons.Filled.Edit, stringResource(R.string.media_rename), tint = MagmaTextSecondary)
            }
            IconButton(onClick = { reorderMode = !reorderMode }) {
                Icon(
                    imageVector = if (reorderMode) Icons.Filled.Close
                    else Icons.Filled.ArrowDownward,
                    contentDescription = stringResource(R.string.media_reorder),
                    tint = if (reorderMode) MagmaOrange else MagmaTextSecondary,
                )
            }
        }

        if (tracks.isEmpty()) {
            EmptyState(
                message = stringResource(R.string.media_playlist_empty),
                hint = stringResource(R.string.playlist_empty_hint),
                icon = Icons.Filled.PlaylistAdd,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        val domain = tracks.map { it.toTrack() }
                        if (domain.isNotEmpty()) {
                            playerViewModel.controller.playAll(domain, 0)
                            onOpenNowPlaying()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MagmaRed,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.media_play_all))
                }
                Button(
                    onClick = {
                        val domain = tracks.map { it.toTrack() }.shuffled()
                        if (domain.isNotEmpty()) {
                            playerViewModel.controller.playAll(domain, 0)
                            if (!playerViewModel.controller.shuffle.value) playerViewModel.controller.toggleShuffle()
                            onOpenNowPlaying()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MagmaPanel,
                        contentColor = MagmaOrange,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.shuffle))
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp + LocalDockInset.current),
            ) {
                items(tracks, key = { it.id }) { row ->
                    PlaylistTrackRow(
                        row = row,
                        reorderMode = reorderMode,
                        isCurrent = row.trackUri == playing?.uri,
                        onClick = {
                            val domain = tracks.map { it.toTrack() }
                            onPlayTrack(row.toTrack(), domain)
                        },
                        onMove = { delta -> viewModel.moveTrack(row.id, delta) },
                        onRemove = { viewModel.removeTrack(row.id) },
                    )
                }
            }
        }
    }

    if (showRename) {
        NameDialog(
            title = stringResource(R.string.media_rename_playlist),
            initial = playlist?.name ?: "",
            onConfirm = {
                if (it.isNotBlank()) viewModel.rename(it.trim())
                showRename = false
            },
            onDismiss = { showRename = false },
        )
    }
}

@Composable
private fun PlaylistTrackRow(
    row: PlaylistTrack,
    reorderMode: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .magmaPress(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(
            uri = if (row.albumId > 0) "content://media/external/audio/albumart/${row.albumId}"
            else null,
            identity = row.trackUri,
            modifier = Modifier.size(44.dp).trackArtworkMotion(row.trackUri),
            cornerRadius = 6.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) MagmaOrange else MagmaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = row.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MagmaTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = formatDuration(row.durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = MagmaTextSecondary,
        )
        if (reorderMode) {
            IconButton(onClick = { onMove(-1) }) {
                Icon(Icons.Filled.ArrowUpward, stringResource(R.string.queue_move_up), tint = MagmaOrange,
                    modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { onMove(1) }) {
                Icon(Icons.Filled.ArrowDownward, stringResource(R.string.queue_move_down), tint = MagmaOrange,
                    modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Delete, stringResource(R.string.media_remove), tint = MagmaRed,
                    modifier = Modifier.size(20.dp))
            }
        } else {
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Close, stringResource(R.string.remove_from_playlist), tint = MagmaTextSecondary,
                    modifier = Modifier.size(18.dp))
            }
        }
    }
}

/* ------------------------------------------------------------------ */

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MagmaSurface,
        title = { Text(title, color = MagmaTextPrimary) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text(stringResource(R.string.media_name)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MagmaTextPrimary,
                    unfocusedTextColor = MagmaTextPrimary,
                    focusedBorderColor = MagmaOrange,
                    unfocusedBorderColor = MagmaTextSecondary,
                    focusedLabelColor = MagmaOrange,
                    unfocusedLabelColor = MagmaTextSecondary,
                    cursorColor = MagmaOrange,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }) {
                Text(stringResource(R.string.save), color = MagmaOrange)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = MagmaTextSecondary)
            }
        },
    )
}
