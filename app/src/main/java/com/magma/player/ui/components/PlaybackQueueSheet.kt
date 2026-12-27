package com.magma.player.ui.components

import com.magma.player.ui.feedback.DropdownMenuItem

import com.magma.player.ui.feedback.IconButton

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import com.magma.player.ui.feedback.tactileClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.magma.player.R
import com.magma.player.player.QueueEntry
import com.magma.player.player.QueueRemoval
import com.magma.player.ui.atmosphere.LocalMagmaMotion
import com.magma.player.ui.feedback.LocalMagmaHaptics
import com.magma.player.ui.feedback.TouchFeedback
import com.magma.player.ui.atmosphere.weatherSurface
import com.magma.player.ui.theme.MagmaOrange
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaybackQueueSheet(
    queue: List<QueueEntry>,
    active: Long?,
    onDismiss: () -> Unit,
    onPlay: (Long) -> Unit,
    onMove: (Long, Long) -> Unit,
    onRemove: (Long) -> QueueRemoval?,
    onRestore: (QueueRemoval) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollbar = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val currentMove by rememberUpdatedState(onMove)
    var dragging by remember { mutableStateOf<Long?>(null) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    var grabPoint by remember { mutableFloatStateOf(0f) }
    val edge = with(LocalDensity.current) { 45.dp.toPx() }
    val removeText = stringResource(R.string.queue_removed)
    val undoText = stringResource(R.string.queue_undo)
    val motion = LocalMagmaMotion.current
    val haptics = LocalMagmaHaptics.current

    fun reorderAtFinger() {
        val id = dragging ?: return
        val items = scrollbar.layoutInfo.visibleItemsInfo
        val origin = items.firstOrNull { it.key == id } ?: return
        val target = items.firstOrNull {
            it.key != id && fingerY >= it.offset && fingerY < it.offset + it.size &&
                if (it.index > origin.index) fingerY > it.offset + it.size * .62f
                else fingerY < it.offset + it.size * .38f
        } ?: return
        haptics.pulse(TouchFeedback.TICK)
        currentMove(id, target.key as Long)
    }

    LaunchedEffect(dragging) {
        if (dragging == null) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val viewport = scrollbar.layoutInfo
            val scroll = when {
                fingerY < viewport.viewportStartOffset + edge ->
                    ((fingerY - viewport.viewportStartOffset - edge) * .17f).coerceIn(-16f, 0f)
                fingerY > viewport.viewportEndOffset - edge ->
                    ((fingerY - viewport.viewportEndOffset + edge) * .17f).coerceIn(0f, 16f)
                else -> 0f
            }
            if (scroll != 0f) {
                scrollbar.scrollBy(scroll)
                reorderAtFinger()
            }
        }
    }

    fun remove(id: Long) {
        val removal = onRemove(id) ?: return
        haptics.pulse(TouchFeedback.CONFIRM)
        scope.launch {
            if (snackbar.showSnackbar(removeText, undoText, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                haptics.pulse(TouchFeedback.CONFIRM)
                onRestore(removal)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        modifier = Modifier.weatherSurface("playback queue sheet", detailed = true),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.queue_sheet_title), Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.headlineSmall)
            Text(pluralStringResource(R.plurals.track_count, queue.size, queue.size),
                Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (queue.isEmpty()) {
                Text(stringResource(R.string.queue_empty), Modifier.padding(24.dp))
            } else {
                LazyColumn(
                    state = scrollbar,
                    modifier = Modifier.heightIn(max = 440.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    itemsIndexed(queue, key = { _, row -> row.id }) { index, row ->
                        val id = row.id
                        val activeRow = active == id
                        val isDragging = dragging == id
                        val backplate by animateColorAsState(
                            if (activeRow) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surface,
                            label = "Queue active row",
                        )
                        val dismiss = rememberSwipeToDismissBoxState(
                            confirmValueChange = { target ->
                                if (target != SwipeToDismissBoxValue.Settled && dragging == null) remove(id)
                                false
                            },
                        )
                        SwipeToDismissBox(
                            dismiss,
                            enableDismissFromStartToEnd = false,
                            enableDismissFromEndToStart = dragging == null,
                            modifier = Modifier
                                .then(if (motion && !isDragging) Modifier.animateItem() else Modifier)
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer {
                                    if (isDragging && motion) {
                                        val layout = scrollbar.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
                                        translationY = fingerY - grabPoint - (layout?.offset ?: 0)
                                        shadowElevation = 6.dp.toPx()
                                    }
                                },
                            backgroundContent = {
                                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer)
                                    .padding(horizontal = 24.dp), contentAlignment = Alignment.CenterEnd) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            },
                        ) {
                            Row(
                                Modifier.fillMaxWidth().background(backplate)
                                    .tactileClickable { onPlay(id) }.padding(start = 14.dp, end = 5.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AlbumArt(
                                    uri = row.track.albumArtUri, identity = row.track.uri,
                                    modifier = Modifier.size(42.dp),
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                    Text(row.track.title, color = if (activeRow) MagmaOrange else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (activeRow) stringResource(R.string.queue_current) else row.track.artist,
                                        style = MaterialTheme.typography.bodySmall, maxLines = 1,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Box(
                                    Modifier.size(48.dp).pointerInput(id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { point ->
                                                val layout = scrollbar.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
                                                if (layout != null) {
                                                    grabPoint = point.y + ((layout.size - size.height) / 2f)
                                                    fingerY = layout.offset + grabPoint
                                                    dragging = id
                                                    haptics.pulse(TouchFeedback.HOLD)
                                                }
                                            },
                                            onDragEnd = { dragging = null },
                                            onDragCancel = { dragging = null },
                                            onDrag = { change, delta: Offset ->
                                                if (dragging == id) {
                                                    change.consume()
                                                    fingerY += delta.y
                                                    reorderAtFinger()
                                                }
                                            },
                                        )
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.DragHandle, contentDescription = stringResource(R.string.queue_drag))
                                }
                                QueueActions(
                                    canMoveUp = index > 0, canMoveDown = index < queue.lastIndex,
                                    onUp = { queue.getOrNull(index - 1)?.let { onMove(id, it.id) } },
                                    onDown = { queue.getOrNull(index + 1)?.let { onMove(id, it.id) } },
                                    onRemove = { remove(id) },
                                )
                            }
                        }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun QueueActions(
    canMoveUp: Boolean, canMoveDown: Boolean, onUp: () -> Unit, onDown: () -> Unit, onRemove: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.queue_actions))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.queue_move_up)) }, enabled = canMoveUp,
                onClick = {
                    open = false
                    onUp()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.queue_move_down)) }, enabled = canMoveDown,
                onClick = {
                    open = false
                    onDown()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.queue_remove)) },
                onClick = {
                    open = false
                    onRemove()
                },
            )
        }
    }
}
