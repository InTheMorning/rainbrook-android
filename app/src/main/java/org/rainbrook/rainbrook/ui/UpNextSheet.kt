package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.library.LibraryItem
import uniffi.musicindex_ffi.*

private const val CURRENT_QUEUE_KEY = "current"
private fun nextQueueKey(item: QueueItem) = "next:${item.id}"
private fun contextQueueKey(index: Int) = "context:$index"
private fun historyQueueKey(index: Int, item: QueueItem) = "history:$index:${item.id}"
private fun QueueItem.rowCover() = imageUrl?.let { Cover(it, keyCoverSource(feedGuid)) }
private fun queueEarlyRow(key: String, item: QueueItem) = earlyCoverRow(key, 44.dp, item::rowCover)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpNextSheet(queue: QueueView, onClose: () -> Unit, onEvent: (QueueEvent) -> Unit,
    pill: @Composable (Modifier) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val list = rememberLazyListState()
    val contextStart = queue.contextPosition?.toInt()?.plus(1) ?: 0
    val contextItems = remember(queue.context, contextStart) {
        queue.context.drop(contextStart)
    }
    val earlyRows = remember(queue.current, queue.upNext, contextItems, contextStart, queue.history) {
        buildList {
            queue.current?.let { add(queueEarlyRow(CURRENT_QUEUE_KEY, it)) }
            queue.upNext.forEach { add(queueEarlyRow(nextQueueKey(it), it)) }
            contextItems.forEachIndexed { index, item -> add(queueEarlyRow(contextQueueKey(contextStart + index), item)) }
            queue.history.forEachIndexed { index, item -> add(queueEarlyRow(historyQueueKey(index, item), item)) }
        }
    }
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
                EarlyCovers(list, earlyRows)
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
                                var completed = false
                                while (true) {
                                    // In the initial pass, this list gets each movement before its own scroll gesture.
                                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                                        .firstOrNull { it.id == held.id } ?: break
                                    if (change.isConsumed) break
                                    change.consume()
                                    if (!change.pressed) {
                                        completed = true
                                        break
                                    }
                                    pointer = change.position + listBounds.topLeft
                                    updateInsertion()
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
                    queue.current?.let { item(key = CURRENT_QUEUE_KEY) { QueueItemRow(it) } }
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
                    itemsIndexed(queue.upNext, key = { _, item -> nextQueueKey(item) }) { index, item ->
                        DisposableEffect(item.id) {
                            onDispose { rows.remove(item.id); handles.remove(item.id) }
                        }
                        val moveUp = stringResource(R.string.move_up)
                        val moveDown = stringResource(R.string.move_down)
                        val reorder = stringResource(R.string.reorder)
                        val moves = buildList {
                            if (index > 0) add(CustomAccessibilityAction(moveUp) {
                                onEvent(QueueEvent.MoveUpNext(listOf(index.toUInt()), (index - 1).toUInt()))
                                true
                            })
                            if (index + 1 < queue.upNext.size) add(CustomAccessibilityAction(moveDown) {
                                onEvent(QueueEvent.MoveUpNext(listOf(index.toUInt()), (index + 2).toUInt()))
                                true
                            })
                        }
                        Box(Modifier.onGloballyPositioned { rows[item.id] = it.boundsInRoot() }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(48.dp).onGloballyPositioned { handles[item.id] = it.boundsInRoot() }
                                    .semantics { contentDescription = reorder }, contentAlignment = Alignment.Center) {
                                    Icon(painterResource(R.drawable.drag_handle_default), null)
                                }
                                QueueTrackRow(item, TrackRowPlace.UP_NEXT, Modifier.weight(1f), moves,
                                    removeFromPlace = { onEvent(QueueEvent.RemoveUpNext(listOf(index.toUInt()))) },
                                    onPlay = { onEvent(QueueEvent.PlayRow(QueueSection.UP_NEXT, index.toUInt())) })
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
                    itemsIndexed(contextItems, key = { index, _ -> contextQueueKey(contextStart + index) }) { index, item ->
                        QueueTrackRow(item, TrackRowPlace.CONTEXT,
                            onPlay = { onEvent(QueueEvent.PlayRow(QueueSection.CONTEXT, (contextStart + index).toUInt())) })
                    }
                    item { Text(stringResource(R.string.history), Modifier.padding(16.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall) }
                    itemsIndexed(queue.history, key = ::historyQueueKey) { index, item ->
                        QueueTrackRow(item, TrackRowPlace.HISTORY,
                            onPlay = { onEvent(QueueEvent.PlayRow(QueueSection.HISTORY, index.toUInt())) })
                    }
                }
                pill(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
private fun QueueTrackRow(
    item: QueueItem,
    place: TrackRowPlace,
    modifier: Modifier = Modifier,
    moves: List<CustomAccessibilityAction> = emptyList(),
    removeFromPlace: () -> Unit = {},
    onPlay: () -> Unit,
) {
    val controls = trackRowControls(
        LibraryItem.Track(item.feedGuid, item.trackGuid, item.group),
        playable = item.audioUrl.isNotBlank() || item.candidates.isNotEmpty(),
        place = place,
        title = item.title,
        removeFromPlace = removeFromPlace,
    )
    TrackRowSlide(controls.actions, controls.run, modifier, moves) { slideModifier ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            QueueItemRow(item, slideModifier.weight(1f).clickable(role = Role.Button, onClick = onPlay))
            LibraryTrackMenu(item.title, controls.actions, controls.run)
        }
    }
}

@Composable
internal fun QueueItemRow(item: QueueItem, modifier: Modifier = Modifier) {
    val wraps = wrapsRowText()
    // The title, the artist and the duration are one focus stop for TalkBack.
    Row(modifier.semantics(mergeDescendants = true) {}.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TrackArtwork(item.rowCover(), CoverUse.Page, size = 44.dp,
            shape = MaterialTheme.shapes.small)
        Column(Modifier.weight(1f)) {
            ExplicitTitle(item.title, item.isExplicit, maxLines = if (wraps) Int.MAX_VALUE else 1)
            item.artist?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (wraps) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis) }
            privateRowMark(item.feedGuid)?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (wraps) item.durationSeconds?.let { RowDuration(it.toLong(), MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (!wraps) item.durationSeconds?.let { RowDuration(it.toLong(), MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
