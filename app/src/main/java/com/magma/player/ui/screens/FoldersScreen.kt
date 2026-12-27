package com.magma.player.ui.screens

import com.magma.player.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.magma.player.ui.navigation.LocalDockInset
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import com.magma.player.ui.feedback.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import com.magma.player.ui.feedback.IconButton
import androidx.compose.material3.MaterialTheme
import com.magma.player.ui.feedback.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magma.player.data.model.Folder
import com.magma.player.ui.components.EmptyState
import com.magma.player.ui.player.PlayerViewModel
import com.magma.player.ui.theme.MagmaDeep
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.ui.theme.MagmaRed
import com.magma.player.ui.theme.MagmaSurface
import com.magma.player.ui.theme.MagmaTextPrimary
import com.magma.player.ui.theme.MagmaTextSecondary

@Composable
fun FoldersScreen(
    onOpenNowPlaying: () -> Unit,
    viewModel: FoldersViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let { viewModel.addFolder(it) } }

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
                text = stringResource(R.string.folders_upper),
                style = MaterialTheme.typography.headlineMedium,
                color = MagmaOrange,
            )
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = { folderPicker.launch(null) }) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.media_refresh_folders),
                    tint = if (isScanning) MagmaOrange else MagmaTextSecondary,
                )
            }
        }

        Text(
            text = stringResource(R.string.folder_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = MagmaTextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        OutlinedButton(
            onClick = { folderPicker.launch(null) },
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MagmaOrange,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Icon(Icons.Filled.Folder, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.media_add_folder))
        }

        if (folders.isEmpty()) {
            EmptyState(
                message = stringResource(R.string.media_no_folder),
                hint = stringResource(R.string.folder_empty_hint),
                icon = Icons.Filled.Folder,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp + LocalDockInset.current),
            ) {
                items(folders, key = { it.uri }) { folder ->
                    FolderRow(
                        folder = folder,
                        onPlay = {
                            val list = viewModel.tracksInFolder(folder.uri)
                            if (list.isNotEmpty()) {
                                playerViewModel.controller.playAll(list, 0)
                                onOpenNowPlaying()
                            }
                        },
                        onRemove = { viewModel.removeFolder(folder.uri) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderRow(
    folder: Folder,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MagmaSurface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            tint = MagmaOrange,
            modifier = Modifier.size(32.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleSmall,
                color = MagmaTextPrimary,
                maxLines = 1,
            )
            Text(
                text = pluralStringResource(R.plurals.track_count, folder.trackCount, folder.trackCount),
                style = MaterialTheme.typography.bodySmall,
                color = MagmaTextSecondary,
            )
        }
        Button(
            onClick = onPlay,
            enabled = folder.trackCount > 0,
            colors = ButtonDefaults.buttonColors(
                containerColor = MagmaRed,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MagmaDeep,
                disabledContentColor = MagmaTextSecondary,
            ),
        ) {
            Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.play))
        }
        Spacer(Modifier.width(6.dp))
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = stringResource(R.string.media_remove_folder),
                tint = MagmaTextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
