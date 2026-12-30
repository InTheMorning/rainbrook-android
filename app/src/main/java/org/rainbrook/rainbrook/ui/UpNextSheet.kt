package org.rainbrook.rainbrook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.UUID
import kotlinx.coroutines.delay
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.QueueAlbumFailure
import kotlin.random.Random
import uniffi.musicindex_ffi.*

private const val CURRENT_QUEUE_KEY = "current"
private const val QUEUE_REASON_MILLIS = 3_000L

/** From this font scale, "File d’attente" does not fit between the two buttons of the top bar at 360 dp. */
private const val STACKED_BAR_SCALE = 1.3f

@Composable
private fun stacksBars(): Boolean = LocalDensity.current.fontScale >= STACKED_BAR_SCALE

private fun QueueItem.rowCover() = imageUrl?.let { Cover(it, keyCoverSource(feedGuid)) }
private fun queueEarlyRow(key: String, item: QueueItem) = earlyCoverRow(key, 44.dp, item::rowCover)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpNextSheet(queue: QueueView, rows: List<QueueRow>, select: (List<QueueSelectedRow>, String) -> QueueSelection,
    onClose: () -> Unit, onEvent: (QueueEvent) -> Unit, pill: @Composable (Modifier) -> Unit, canShuffleUpNext: Boolean,
    randomAlbum: RandomAlbum, onAddRandomAlbum: () -> Unit,
    more: QueueMore, history: QueueHistory, readingAlbum: Boolean,
    onMoreFrom: (QueueMoreAlbum?, (QueueAlbumFailure) -> Unit) -> Unit, blockNoticeVisible: Boolean = false) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val list = rememberLazyListState()
    val upNextRows = rows.filter { it.section == QueueSection.UP_NEXT }
    val contextRows = rows.filter { it.section == QueueSection.CONTEXT }
    val historyRows = (history as? QueueHistory.Available)?.rows.orEmpty()
    val listRows = upNextRows + contextRows
    var historyOpen by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf<QueueToolReason?>(null) }
    LaunchedEffect(blockNoticeVisible) { if (blockNoticeVisible) reason = null }
    LaunchedEffect(reason) {
        if (reason != null) {
            delay(QUEUE_REASON_MILLIS)
            reason = null
        }
    }
    val failure = remember(queue.current?.id) { mutableStateOf<QueueAlbumFailure?>(null) }
    val earlyRows = remember(queue.current, listRows) {
        buildList {
            queue.current?.let { add(queueEarlyRow(CURRENT_QUEUE_KEY, it)) }
            listRows.forEach { add(queueEarlyRow(it.id, it.item)) }
        }
    }
    // Select mode is on when this list is not null.
    var selectedIds by remember { mutableStateOf<List<String>?>(null) }
    val model = LocalLibraryRows.current
    model?.views?.collectAsState()?.value
    model?.downloadRevision?.collectAsState()?.value
    val language = stringResource(R.string.language_tag)
    val byId = listRows.associateBy { it.id }
    val selectedRows = selectedIds.orEmpty().map { id ->
        val state = byId[id]?.item?.let { model?.state(LibraryItem.Track(it.feedGuid, it.trackGuid, it.group)) }
        QueueSelectedRow(id, state ?: LibraryItemState.NotInLibrary)
    }
    val selection = selectedIds?.let { select(selectedRows, language) }
    LaunchedEffect(listRows) { if (selectedIds != null) selectedIds = selection?.rows }
    val edge = with(LocalDensity.current) { 48.dp.toPx() }
    val rowBounds = remember { mutableStateMapOf<String, Rect>() }
    val handles = remember { mutableMapOf<String, Rect>() }
    var listBounds by remember { mutableStateOf(Rect.Zero) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var insertion by remember { mutableStateOf<Int?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    val currentQueue by rememberUpdatedState(queue)
    val send by rememberUpdatedState(onEvent)
    fun updateInsertion() {
        val visible = currentQueue.upNext.mapIndexedNotNull { index, item -> rowBounds[item.id]?.let { index to it } }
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
        // The rows have this color, also behind the handle.
        containerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxHeight()) {
        BackHandler(enabled = selectedIds != null) { selectedIds = null }
        Column(Modifier.fillMaxSize()) {
            QueueTopBar(selecting = selectedIds != null, canSelect = listRows.isNotEmpty(), onSelect = {
                dragged = null
                insertion = null
                selectedIds = emptyList()
            }, onCancel = { selectedIds = null }, onClose = onClose)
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
                                if (selectedIds != null) return@awaitEachGesture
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
                                if (completed && selectedIds == null) {
                                    val from = currentQueue.upNext.indexOfFirst { it.id == id }
                                    insertion?.let { to ->
                                        if (from >= 0) send(QueueEvent.MoveUpNext(listOf(from.toUInt()), to.toUInt()))
                                    }
                                }
                                dragged = null
                                insertion = null
                            }
                        }) {
                    queue.current?.let { current ->
                        item(key = CURRENT_QUEUE_KEY) {
                            val block = queue.currentBlock
                            val modifier = if (block == null) Modifier else {
                                Modifier.clickable(onClick = trackClick(block) {}).blockedTrackSemantics(block)
                            }
                            QueueItemRow(current, modifier, playBlock = block)
                        }
                    }
                    item {
                        UpNextHeader(selectedIds == null && upNextRows.isNotEmpty(), canShuffleUpNext, onEvent)
                    }
                    if (upNextRows.isEmpty()) item {
                        Text(stringResource(R.string.queue_empty), Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    fun toggle(id: String) {
                        selectedIds = selectedIds?.let { if (id in it) it - id else it + id }
                    }
                    items(upNextRows, key = { it.id }) { row ->
                        val item = row.item
                        val index = row.index.toInt()
                        DisposableEffect(item.id) {
                            onDispose { rowBounds.remove(item.id) }
                        }
                        val selected = selectedIds
                        if (selected != null) {
                            QueueSelectRow(item, row.playBlock, row.id in selected) { toggle(row.id) }
                            return@items
                        }
                        val moveUp = stringResource(R.string.move_up)
                        val moveDown = stringResource(R.string.move_down)
                        val reorder = stringResource(R.string.reorder)
                        val moves = buildList {
                            if (index > 0) add(CustomAccessibilityAction(moveUp) {
                                onEvent(QueueEvent.MoveUpNext(listOf(row.index), (index - 1).toUInt()))
                                true
                            })
                            if (index + 1 < queue.upNext.size) add(CustomAccessibilityAction(moveDown) {
                                onEvent(QueueEvent.MoveUpNext(listOf(row.index), (index + 2).toUInt()))
                                true
                            })
                        }
                        Box(Modifier.onGloballyPositioned { rowBounds[item.id] = it.boundsInRoot() }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                QueueTrackRow(item, row.playBlock, TrackRowPlace.UP_NEXT, Modifier.weight(1f), moves,
                                    removeFromPlace = { onEvent(QueueEvent.RemoveUpNext(listOf(row.index))) },
                                    onPlay = { onEvent(QueueEvent.PlayRow(row.section, row.index)) })
                                DisposableEffect(item.id) {
                                    onDispose { handles.remove(item.id) }
                                }
                                Box(Modifier.size(48.dp).onGloballyPositioned { handles[item.id] = it.boundsInRoot() }
                                    .semantics { contentDescription = reorder }, contentAlignment = Alignment.Center) {
                                    Icon(painterResource(R.drawable.drag_handle_default), null)
                                }
                            }
                            if (dragged != null && insertion == index) HorizontalDivider(
                                Modifier.align(Alignment.TopCenter), thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
                            if (dragged != null && index == queue.upNext.lastIndex && insertion == queue.upNext.size)
                                HorizontalDivider(Modifier.align(Alignment.BottomCenter), thickness = 2.dp,
                                    color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (contextRows.isNotEmpty()) item {
                        val heading = queue.contextTitle?.let { stringResource(R.string.next_from, it) }
                            ?: stringResource(R.string.queue_next)
                        Text(heading, Modifier.fillMaxWidth().padding(16.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = if (wrapsRowText()) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                    }
                    items(contextRows, key = { it.id }) { row ->
                        val selected = selectedIds
                        if (selected != null) QueueSelectRow(row.item, row.playBlock, row.id in selected) { toggle(row.id) }
                        else QueueTrackRow(row.item, row.playBlock, TrackRowPlace.CONTEXT,
                            onPlay = { onEvent(QueueEvent.PlayRow(row.section, row.index)) })
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val shownReason = reason
                    if (shownReason != null && !historyOpen && !blockNoticeVisible) {
                        Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).widthIn(max = 480.dp)) {
                            MessagePill(queueToolReasonText(shownReason), action = null) {}
                        }
                    } else {
                        if (!historyOpen) pill(Modifier)
                        if (selection == null) failure.value?.let { error ->
                            val text = when (error) {
                                is QueueAlbumFailure.Read -> error.text ?: stringResource(R.string.index_not_available)
                                QueueAlbumFailure.NoOtherTracks -> stringResource(R.string.release_no_other_tracks)
                                QueueAlbumFailure.AllTracksInQueue -> stringResource(R.string.release_all_tracks_in_queue)
                            }
                            FailureText(text, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                    }
                }
            }
            if (selection == null) {
                QueueToolBar(randomAlbum, more, readingAlbum, history, onUnavailable = { reason = it },
                    onRandomAlbum = {
                        reason = null
                        failure.value = null
                        onAddRandomAlbum()
                    },
                    onOpenMore = {
                        reason = null
                        failure.value = null
                    },
                    onMoreFrom = { album -> onMoreFrom(album) { failure.value = it } },
                    onHistory = {
                        reason = null
                        historyOpen = true
                    })
            } else {
                QueueSelectionBar(selection) { action ->
                    onEvent(QueueEvent.Batch(action, selectedRows, UUID.randomUUID().toString()))
                    selectedIds = null
                }
            }
        }
        if (historyOpen) QueueHistorySheet(historyRows, onEvent, pill, onClose = { historyOpen = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueHistorySheet(rows: List<QueueRow>, onEvent: (QueueEvent) -> Unit,
    pill: @Composable (Modifier) -> Unit, onClose: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val list = rememberLazyListState()
    val earlyRows = remember(rows) { rows.map { queueEarlyRow(it.id, it.item) } }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxHeight()) {
        Column(Modifier.fillMaxSize().testTag("queue-history-sheet")) {
            CenterAlignedTopAppBar(title = { SmallBarTitle(stringResource(R.string.history)) }, actions = {
                TextButton(onClick = onClose) { Text(stringResource(R.string.done)) }
            })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                EarlyCovers(list, earlyRows)
                LazyColumn(state = list, contentPadding = PaddingValues(bottom = 88.dp),
                    modifier = Modifier.fillMaxSize()) {
                    items(rows, key = { it.id }) { row ->
                        QueueTrackRow(row.item, row.playBlock, TrackRowPlace.HISTORY,
                            onPlay = { onEvent(QueueEvent.PlayRow(row.section, row.index)) })
                    }
                }
                pill(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
private fun UpNextHeader(showActions: Boolean, canShuffle: Boolean, onEvent: (QueueEvent) -> Unit) {
    val heading: @Composable (Modifier) -> Unit = { modifier ->
        Text(stringResource(R.string.queue), modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
    }
    val actions: @Composable () -> Unit = {
        if (showActions) {
            TextButton(enabled = canShuffle, onClick = { onEvent(QueueEvent.ShuffleUpNext(Random.nextLong().toULong())) }) {
                Text(stringResource(R.string.shuffle))
            }
            TextButton(onClick = { onEvent(QueueEvent.ClearUpNext) }) { Text(stringResource(R.string.clear)) }
        }
    }
    val modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp)
    if (showActions && stacksBars()) {
        Column(modifier.padding(top = 8.dp)) {
            heading(Modifier)
            Row(Modifier.align(Alignment.End)) { actions() }
        }
    } else {
        Row(modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            heading(Modifier.weight(1f))
            actions()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueTopBar(selecting: Boolean, canSelect: Boolean, onSelect: () -> Unit, onCancel: () -> Unit,
    onClose: () -> Unit) {
    val start: @Composable () -> Unit = {
        if (selecting) TextButton(onClick = onCancel) { Text(stringResource(R.string.boost_override_cancel)) }
        else TextButton(onClick = onSelect, enabled = canSelect) { Text(stringResource(R.string.select)) }
    }
    val end: @Composable () -> Unit = { TextButton(onClick = onClose) { Text(stringResource(R.string.done)) } }
    val title = stringResource(R.string.queue)
    if (stacksBars()) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                start()
                end()
            }
            Text(title, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.titleLarge)
        }
    } else {
        CenterAlignedTopAppBar(title = { SmallBarTitle(title) }, navigationIcon = start, actions = { end() })
    }
}

@Composable
private fun QueueSelectionBar(selection: QueueSelection, onAction: (QueueBatchAction) -> Unit) {
    val stacked = stacksBars()
    var menu by remember { mutableStateOf(false) }
    val remove: @Composable () -> Unit = {
        TextButton(onClick = { onAction(selection.remove.action) }, enabled = selection.remove.active,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
            Text(selection.remove.label)
        }
    }
    val actions: @Composable () -> Unit = {
        Box {
            TextButton(onClick = { menu = true }, enabled = selection.actionsActive) {
                Text(stringResource(R.string.queue_actions))
            }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                selection.actions.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item.label) },
                        leadingIcon = { Icon(painterResource(requireNotNull(item.action.rowAction().glyph().drawable)), null) },
                        enabled = item.active,
                        onClick = {
                            menu = false
                            onAction(item.action)
                        },
                    )
                }
            }
        }
    }
    val count: @Composable (Modifier) -> Unit = {
        Text(selection.countText, it.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center)
    }
    QueueBottomBar(Modifier.testTag("queue-selection-bar")) {
        if (stacked) count(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            remove()
            if (!stacked) count(Modifier.weight(1f))
            actions()
        }
    }
}

@Composable
private fun QueueToolBar(randomAlbum: RandomAlbum, more: QueueMore, readingAlbum: Boolean, history: QueueHistory,
    onUnavailable: (QueueToolReason) -> Unit, onRandomAlbum: () -> Unit, onOpenMore: () -> Unit,
    onMoreFrom: (QueueMoreAlbum?) -> Unit, onHistory: () -> Unit) {
    var menu by remember { mutableStateOf<QueueMore?>(null) }
    QueueBottomBar(Modifier.testTag("queue-tool-bar")) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            QueueTool(R.string.random_album, R.drawable.casino_default, Modifier.weight(1f),
                (randomAlbum as? RandomAlbum.NotAvailable)?.reason, onUnavailable, onRandomAlbum,
                description = stringResource(R.string.add_random_album))
            Box(Modifier.weight(1f).fillMaxHeight()) {
                QueueTool(R.string.more_from, R.drawable.album_square, Modifier.fillMaxWidth(),
                    (more as? QueueMore.NotAvailable)?.reason, onUnavailable, onClick = {
                        onOpenMore()
                        menu = more
                    }, loading = readingAlbum)
                DropdownMenu(menu != null, onDismissRequest = { menu = null }) {
                    val choice = menu
                    (choice as? QueueMore.Album)?.album?.let { album ->
                        DropdownMenuItem(
                            text = { MoreFromText(if (album.title == null) R.string.more_from_this_album
                                else R.string.more_from_album, album.title) },
                            leadingIcon = { Icon(painterResource(R.drawable.album_square), null) },
                            onClick = {
                                menu = null
                                onMoreFrom(album)
                            },
                        )
                    }
                    val artist = when (choice) {
                        is QueueMore.Album -> choice.artistRelease
                        is QueueMore.Artist -> choice.release
                        is QueueMore.NotAvailable, null -> null
                    }
                    artist?.let { release ->
                        DropdownMenuItem(
                            text = { MoreFromText(R.string.more_from_artist, release.artist) },
                            leadingIcon = { Icon(painterResource(R.drawable.artist_default), null) },
                            onClick = {
                                menu = null
                                onMoreFrom(null)
                            },
                        )
                    }
                }
            }
            QueueTool(R.string.history, R.drawable.history_default, Modifier.weight(1f),
                (history as? QueueHistory.NotAvailable)?.reason, onUnavailable, onHistory)
        }
    }
}

/** A language can put the name on a second line, after a line break in its text (docs/tasks/queue-bar-task-002.md). */
@Composable
private fun MoreFromText(label: Int, name: String?) {
    val parts = stringResource(label).split('\n', limit = 2)
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(name?.let(parts.first()::format) ?: parts.first())
        parts.getOrNull(1)?.let {
            Text(it.format(name.orEmpty()), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun queueToolReasonText(reason: QueueToolReason): String = stringResource(when (reason) {
    QueueToolReason.LIBRARY_NOT_READ -> R.string.queue_reason_library_not_read
    QueueToolReason.NO_ALBUM_IN_LIBRARY -> R.string.queue_reason_no_album_in_library
    QueueToolReason.ALL_ALBUMS_IN_QUEUE -> R.string.queue_reason_all_albums_in_queue
    QueueToolReason.NO_CURRENT_ITEM -> R.string.queue_reason_no_current_item
    QueueToolReason.EPISODE -> R.string.queue_reason_episode
    QueueToolReason.ARTIST_RELEASES_IN_QUEUE -> R.string.queue_reason_artist_releases_in_queue
    QueueToolReason.ALBUM_IN_QUEUE -> R.string.queue_reason_album_in_queue
    QueueToolReason.NOTHING_TO_ADD -> R.string.queue_reason_nothing_to_add
    QueueToolReason.HISTORY_EMPTY -> R.string.queue_reason_history_empty
})

@Composable
private fun QueueTool(label: Int, icon: Int, modifier: Modifier, reason: QueueToolReason?,
    onUnavailable: (QueueToolReason) -> Unit, onClick: () -> Unit, description: String? = null,
    loading: Boolean = false) {
    val colors = ButtonDefaults.textButtonColors()
    val color = if (reason == null && !loading) colors.contentColor else colors.disabledContentColor
    val unavailable = if (reason != null) stringResource(R.string.queue_tool_unavailable) else null
    val action = if (loading) {
        Modifier.semantics(mergeDescendants = true) {
            role = Role.Button
            disabled()
        }
    } else {
        Modifier.clickable(role = Role.Button) {
            if (reason == null) onClick() else onUnavailable(reason)
        }
    }
    Column(modifier.fillMaxHeight().heightIn(min = 48.dp)
        .then(action)
        .semantics {
            if (description != null) contentDescription = description
            if (!loading && unavailable != null) stateDescription = unavailable
        }
        .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(24.dp).loadingLabel(), strokeWidth = 2.dp)
        } else {
            Icon(painterResource(icon), null, Modifier.size(24.dp), tint = color)
        }
        Spacer(Modifier.height(3.dp))
        LimitedFontScale(1.5f) {
            Box(if (description == null) Modifier else Modifier.clearAndSetSemantics {}) {
                Text(stringResource(label), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                    color = color)
            }
        }
    }
}

@Composable
private fun QueueBottomBar(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).navigationBarsPadding()) {
        HorizontalDivider()
        content()
    }
}

private fun QueueBatchAction.rowAction() = when (this) {
    QueueBatchAction.REMOVE -> TrackRowAction.REMOVE_FROM_UP_NEXT
    QueueBatchAction.PLAY_NEXT -> TrackRowAction.PLAY_NEXT
    QueueBatchAction.ADD_TO_QUEUE -> TrackRowAction.ADD_TO_QUEUE
    QueueBatchAction.ADD_TO_PLAYLIST -> TrackRowAction.ADD_TO_PLAYLIST
    QueueBatchAction.ADD_TO_LIBRARY -> TrackRowAction.ADD_TO_LIBRARY
    QueueBatchAction.DOWNLOAD -> TrackRowAction.DOWNLOAD
}

@Composable
private fun QueueSelectRow(item: QueueItem, block: PlayBlock?, selected: Boolean, toggle: () -> Unit) {
    val label = listOfNotNull(item.title.withExplicitLabel(item.isExplicit), privateRowMark(item.feedGuid), item.artist)
        .joinToString(", ")
    SelectableRow(ItemSelect(selected, enabled = true, label, toggle)) { QueueItemRow(item, playBlock = block) }
}

@Composable
private fun QueueTrackRow(
    item: QueueItem,
    block: PlayBlock?,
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
        playBlock = block,
        title = item.title,
        removeFromPlace = removeFromPlace,
    )
    val click = trackClick(block, onPlay)
    TrackRowSlide(controls.actions, controls.privateItem, controls.run, modifier, moves) { slideModifier ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // The space around the icon of the More button is the space after the text.
            QueueItemRow(item, slideModifier.weight(1f).clickable(role = Role.Button, onClick = click).blockedTrackSemantics(block),
                playBlock = block,
                endPadding = if (controls.actions.menu.isEmpty()) 16.dp else 0.dp)
            LibraryTrackMenu(item.title, controls.actions, controls.privateItem, controls.run)
        }
    }
}

@Composable
internal fun QueueItemRow(item: QueueItem, modifier: Modifier = Modifier, endPadding: Dp = 16.dp, playBlock: PlayBlock? = null) {
    val muted = if (playBlock != null) blockedTrackColor() else null
    val wraps = wrapsRowText()
    // The title and the artist are one focus stop for TalkBack.
    Row(modifier.semantics(mergeDescendants = true) {}.fillMaxWidth().heightIn(min = 56.dp)
        .padding(start = 16.dp, top = 6.dp, end = endPadding, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        TrackArtwork(item.rowCover(), CoverUse.Page, size = 44.dp)
        Column(Modifier.weight(1f)) {
            ExplicitTitle(item.title, item.isExplicit, color = muted ?: androidx.compose.ui.graphics.Color.Unspecified,
                markColor = muted ?: androidx.compose.ui.graphics.Color.Unspecified, maxLines = if (wraps) Int.MAX_VALUE else 1)
            item.artist?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (wraps) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis) }
            privateRowMark(item.feedGuid)?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = muted ?: MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
