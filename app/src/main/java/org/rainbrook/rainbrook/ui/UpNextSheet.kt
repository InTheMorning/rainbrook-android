package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.CoverUse
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpNextSheet(queue: QueueView, onClose: () -> Unit, onEvent: (QueueEvent) -> Unit,
    pill: @Composable (Modifier) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val list = rememberLazyListState()
    val edge = with(LocalDensity.current) { 48.dp.toPx() }
    val rows = remember { mutableStateMapOf<String, Rect>() }
    val handles = remember { mutableMapOf<String, Rect>() }
    var listBounds by remember { mutableStateOf(Rect.Zero) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var insertion by remember { mutableStateOf<Int?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    val currentQueue by rememberUpdatedState(queue)
    val send by rememberUpdatedState(onEvent)
    fun updateInsertion() {
        val visible = currentQueue.upNext.mapIndexedNotNull { index, item -> rows[item.id]?.let { index to it } }
        insertion = visible.firstOrNull { pointer.y < it.second.center.y }?.first
            ?: visible.lastOrNull()?.first?.plus(1)
    }
    LaunchedEffect(queue.upNext) { dragged = null; insertion = null }
    LaunchedEffect(dragged) {
        while (dragged != null) {
            val scroll = when {
                pointer.y < listBounds.top + edge -> -edge / 4
                pointer.y > listBounds.bottom - edge -> edge / 4
                else -> 0f
            }
            if (scroll != 0f) list.scrollBy(scroll)
            updateInsertion()
            delay(16)
        }
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, dragHandle = null,
        modifier = Modifier.fillMaxHeight()) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(title = { Text(stringResource(R.string.up_next)) }, actions = {
                TextButton(onClick = onClose) { Text(stringResource(R.string.done)) }
            })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(state = list, contentPadding = PaddingValues(bottom = 88.dp),
                    modifier = Modifier.fillMaxSize().onGloballyPositioned { listBounds = it.boundsInRoot() }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val root = down.position + listBounds.topLeft
                                val id = handles.entries.firstOrNull { it.value.contains(root) }?.key
                                    ?: return@awaitEachGesture
                                val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                                dragged = id
                                pointer = held.position + listBounds.topLeft
                                updateInsertion()
                                val completed = drag(held.id) { change ->
                                    pointer = change.position + listBounds.topLeft
                                    updateInsertion()
                                    change.consume()
                                }
                                if (completed) {
                                    val from = currentQueue.upNext.indexOfFirst { it.id == id }
                                    insertion?.let { to ->
                                        if (from >= 0) send(QueueEvent.MoveUpNext(listOf(from.toUInt()), to.toUInt()))
                                    }
                                }
                                dragged = null
                                insertion = null
                            }
                        }) {
                    queue.current?.let { item { QueueItemRow(it) } }
                    item {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp).heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.up_next), Modifier.weight(1f).semantics { heading() },
                                style = MaterialTheme.typography.titleSmall)
                            if (queue.upNext.isNotEmpty()) TextButton(onClick = { onEvent(QueueEvent.ClearUpNext) }) {
                                Text(stringResource(R.string.clear))
                            }
                        }
                    }
                    if (queue.upNext.isEmpty()) item {
                        Text(stringResource(R.string.up_next_empty), Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    itemsIndexed(queue.upNext, key = { _, item -> "next:${item.id}" }) { index, item ->
                        DisposableEffect(item.id) {
                            onDispose { rows.remove(item.id); handles.remove(item.id) }
                        }
                        val moveUp = stringResource(R.string.move_up)
                        val moveDown = stringResource(R.string.move_down)
                        val remove = stringResource(R.string.remove)
                        val reorder = stringResource(R.string.reorder)
                        val dismiss = rememberSwipeToDismissBoxState()
                        LaunchedEffect(dismiss.currentValue) {
                            if (dismiss.currentValue == SwipeToDismissBoxValue.EndToStart)
                                onEvent(QueueEvent.RemoveUpNext(listOf(index.toUInt())))
                        }
                        Box(Modifier.onGloballyPositioned { rows[item.id] = it.boundsInRoot() }) {
                            SwipeToDismissBox(state = dismiss, enableDismissFromStartToEnd = false,
                                backgroundContent = {
                                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer)
                                        .padding(16.dp), contentAlignment = Alignment.CenterEnd) { Text(remove) }
                                }) {
                                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                                    .semantics(mergeDescendants = true) {
                                        customActions = buildList {
                                            if (index > 0) add(CustomAccessibilityAction(moveUp) {
                                                onEvent(QueueEvent.MoveUpNext(listOf(index.toUInt()), (index - 1).toUInt())); true
                                            })
                                            if (index + 1 < queue.upNext.size) add(CustomAccessibilityAction(moveDown) {
                                                onEvent(QueueEvent.MoveUpNext(listOf(index.toUInt()), (index + 2).toUInt())); true
                                            })
                                            add(CustomAccessibilityAction(remove) {
                                                onEvent(QueueEvent.RemoveUpNext(listOf(index.toUInt()))); true
                                            })
                                        }
                                    }, verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(48.dp).onGloballyPositioned { handles[item.id] = it.boundsInRoot() }
                                        .semantics { contentDescription = reorder }, contentAlignment = Alignment.Center) {
                                        Icon(painterResource(R.drawable.drag_handle_default), null)
                                    }
                                    QueueItemRow(item, Modifier.weight(1f))
                                }
                            }
                            if (dragged != null && insertion == index) HorizontalDivider(
                                Modifier.align(Alignment.TopCenter), thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
                            if (dragged != null && index == queue.upNext.lastIndex && insertion == queue.upNext.size)
                                HorizontalDivider(Modifier.align(Alignment.BottomCenter), thickness = 2.dp,
                                    color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    item {
                        Column(Modifier.padding(16.dp).semantics { heading() }) {
                            Text(stringResource(R.string.playing_from), style = MaterialTheme.typography.titleSmall)
                            queue.contextTitle?.let { Text(it) }
                        }
                    }
                    itemsIndexed(queue.context.drop(queue.contextPosition?.toInt()?.plus(1) ?: 0)) { _, item -> QueueItemRow(item) }
                    item { Text(stringResource(R.string.history), Modifier.padding(16.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall) }
                    itemsIndexed(queue.history) { _, item -> QueueItemRow(item) }
                }
                pill(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
internal fun QueueItemRow(item: QueueItem, modifier: Modifier = Modifier) {
    val wraps = wrapsRowText()
    // The title, the artist and the duration are one focus stop for TalkBack.
    Row(modifier.semantics(mergeDescendants = true) {}.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TrackArtwork(item.imageUrl?.let { Cover(it, CoverSource.Index) }, CoverUse.Page, size = 44.dp,
            shape = MaterialTheme.shapes.small)
        Column(Modifier.weight(1f)) {
            Text(item.title, maxLines = if (wraps) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
            item.artist?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (wraps) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis) }
            if (wraps) item.durationSeconds?.let { RowDuration(it.toLong(), MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (!wraps) item.durationSeconds?.let { RowDuration(it.toLong(), MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
