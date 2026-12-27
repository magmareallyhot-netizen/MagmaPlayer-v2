package com.magma.player.ui.components

import com.magma.player.ui.feedback.Switch
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SwipeLeft
import androidx.compose.material.icons.filled.SwipeRight
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.magma.player.R
import com.magma.player.ui.feedback.TextButton
import com.magma.player.ui.feedback.tactileSelectable
import com.magma.player.ui.feedback.tactileToggleable
import com.magma.player.ui.theme.MagmaOrange

internal enum class PlayerMode(@StringRes val title: Int, @StringRes val detail: Int) {
    CLASSIC(R.string.player_mode_classic, R.string.player_mode_classic_detail),
    VINYL(R.string.player_mode_vinyl, R.string.player_mode_vinyl_detail);

    companion object {
        fun read(saved: String?): PlayerMode? = entries.firstOrNull { it.name == saved }
    }
}

internal val LocalPlayerMode = staticCompositionLocalOf { PlayerMode.CLASSIC }

@Composable
internal fun FirstPlayerChoice(onSelect: (PlayerMode) -> Unit) {
    AlertDialog(
        onDismissRequest = { onSelect(PlayerMode.CLASSIC) },
        title = { Text(stringResource(R.string.player_mode_choose)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.player_mode_choose_detail))
                PlayerMode.entries.forEach { option ->
                    ModeChoice(option, selected = false) { onSelect(option) }
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
internal fun VinylTutorial(onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.player_tutorial_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                GestureLine(Icons.Filled.TouchApp, R.string.player_guide_tap)
                GestureLine(Icons.Filled.SwipeLeft, R.string.player_guide_left)
                GestureLine(Icons.Filled.SwipeRight, R.string.player_guide_right)
                Text(stringResource(R.string.player_guide_seek), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.player_guide_done)) } },
    )
}

@Composable
internal fun PlayerInteractionSettings(
    mode: PlayerMode, haptics: Boolean, onMode: (PlayerMode) -> Unit,
    onHaptics: (Boolean) -> Unit, onTutorial: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.player_mode_settings), style = MaterialTheme.typography.titleLarge)
        Column(Modifier.selectableGroup()) {
            PlayerMode.entries.forEach { option ->
                ModeChoice(option, selected = mode == option) { onMode(option) }
            }
        }
        TextButton(onClick = onTutorial) { Text(stringResource(R.string.player_tutorial_title)) }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .tactileToggleable(haptics, role = Role.Switch, onValueChange = onHaptics),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.player_haptics), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.player_haptics_detail), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = haptics, onCheckedChange = null)
        }
    }
}

@Composable
private fun ModeChoice(mode: PlayerMode, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .tactileSelectable(selected, Role.RadioButton, onClick)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (selected) RadioButton(selected = true, onClick = null)
            else Icon(if (mode == PlayerMode.CLASSIC) Icons.Filled.PlayCircle else Icons.Filled.TouchApp,
                contentDescription = null, tint = MagmaOrange)
        }
        Column {
            Text(stringResource(mode.title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(mode.detail), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GestureLine(icon: ImageVector, @StringRes description: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        Icon(icon, contentDescription = null, tint = MagmaOrange)
        Text(stringResource(description))
    }
}

