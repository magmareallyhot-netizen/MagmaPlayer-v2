package com.magma.player.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.magma.player.R
import com.magma.player.ui.feedback.tactileClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.AlertDialog
import com.magma.player.ui.atmosphere.weatherSurface
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.magma.player.data.model.Playlist
import com.magma.player.data.model.Track
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.ui.theme.MagmaSurface
import com.magma.player.ui.theme.MagmaTextPrimary
import com.magma.player.ui.theme.MagmaTextSecondary

/**
 * Reusable "add to playlist" flow: pick an existing playlist or create one.
 * Used by Home, Library and Playlist screens so behaviour is identical.
 */
@Composable
fun AddToPlaylistDialog(
    track: Track?,
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onAddTo: (Long) -> Unit,
    onCreateAndAdd: (String) -> Unit,
) {
    if (track == null) return
    var showCreate by remember { mutableStateOf(playlists.isEmpty()) }
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        modifier = Modifier.weatherSurface("playlist dialog", detailed = true),
        onDismissRequest = onDismiss,
        containerColor = MagmaSurface,
        title = {
            Text(
                text = if (showCreate) stringResource(R.string.media_new_playlist) else stringResource(R.string.add_to_playlist),
                color = MagmaTextPrimary,
            )
        },
        text = {
            if (showCreate) {
                androidx.compose.foundation.layout.Column {
                    Text(
                        text = stringResource(R.string.playlist_track_label, track.title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MagmaTextSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.playlist_name_label)) },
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
                }
            } else {
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(playlists, key = { it.id }) { playlist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tactileClickable {
                                    onAddTo(playlist.id)
                                    onDismiss()
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QueueMusic,
                                contentDescription = null,
                                tint = MagmaOrange,
                            )
                            Spacer(Modifier.width(12.dp))
                            androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    color = MagmaTextPrimary,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = pluralStringResource(R.plurals.track_count, playlist.trackCount, playlist.trackCount),
                                    color = MagmaTextSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (showCreate) {
                TextButton(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onCreateAndAdd(newName.trim())
                            onDismiss()
                        }
                    },
                ) { Text(stringResource(R.string.playlist_create_add), color = MagmaOrange) }
            } else {
                TextButton(onClick = { showCreate = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = MagmaOrange)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.playlist_new_action), color = MagmaOrange)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = MagmaTextSecondary) }
        },
    )
}

/** Tiny helper kept for readability of the dialog layout. */
