package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.*
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryItem
import androidx.compose.foundation.isSystemInDarkTheme
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.page.PageMenu
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.page.PageQueueAction
import org.rainbrook.rainbrook.page.rowOrder
import org.rainbrook.rainbrook.page.inShuffleOrder
import org.rainbrook.rainbrook.page.pageQueueAction
import org.rainbrook.rainbrook.page.playItem
import uniffi.musicindex_ffi.*

val LocalPlaylistContent = compositionLocalOf<LibraryContent?> { null }

@Composable
internal fun PlaylistError(library: LibraryContent) {
    val failed by library.playlistError.collectAsState()
    if (failed) Text(stringResource(R.string.playlists_save_error),
        Modifier.padding(16.dp).politeLiveRegion(), color = MaterialTheme.colorScheme.error)
}

@Composable
fun NewPlaylistScreen(library: LibraryContent, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        PageBar(stringResource(R.string.new_playlist), onBack)
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.playlist_name)) },
            modifier = Modifier.fillMaxWidth().padding(16.dp), singleLine = true)
        PlaylistError(library)
        Button(enabled = name.trim().isNotEmpty() && !saving, modifier = Modifier.padding(horizontal = 16.dp), onClick = {
            saving = true
            scope.launch {
                if (library.createPlaylist(name)) { library.playlistDraft = null; onBack() }
                saving = false
            }
        }) { Text(stringResource(R.string.playlist_create)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPicker(library: LibraryContent, onPage: (Page) -> Unit) {
    val picked by library.playlistSelection.collectAsState()
    val selection = picked ?: return
    val view by library.playlists.collectAsState()
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = { library.playlistSelection.value = null }) {
        Text(stringResource(R.string.add_to_playlist), Modifier.padding(16.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge)
        PlaylistError(library)
        LazyColumn {
            item { ListItem(modifier = Modifier.clickable(enabled = !saving) {
                library.playlistDraft = selection
                library.playlistSelection.value = null
                onPage(Page.NewPlaylist)
            }) { Text(stringResource(R.string.new_playlist)) } }
            items(view.playlists, key = { it.id }) { playlist ->
                ListItem(modifier = Modifier.clickable(enabled = !saving) {
                    saving = true
                    scope.launch {
                        if (library.addToPlaylist(playlist.id, selection.tracks, selection.selected)) library.playlistSelection.value = null
                        saving = false
                    }
                }) { PlaylistName(playlist.name) }
            }
        }
    }
}

@Composable
private fun PlaylistName(name: String, maxLines: Int = 2) {
    Text(name, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

@Composable
fun PersonalPlaylistRow(playlist: PersonalPlaylist, onClick: () -> Unit) {
    val artwork = remember(playlist) { EntityArtworkInput.personalPlaylist(playlist).resolve() }
    val color = EntityColors.color(RowDotColor.PLAYLIST, isSystemInDarkTheme())
    val lines = playlist.lines(stringResource(R.string.language_tag))
    ListItem(modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            EntityArtworkView(artwork, 48.dp, color) {
                MarkPlaceholder(color)
            }
        }, supportingContent = if (lines.isEmpty()) null else { {
            Column { lines.forEach { RowTextLine(it) } }
        } }) { PlaylistName(playlist.name, if (wrapsRowText()) Int.MAX_VALUE else 2) }
}

/**
 * The drag handle of a personal playlist row. A drag gesture is not available to TalkBack, so the handle gives the
 * moves of the row menu as custom actions. [move] takes the index of the row and the index of the gap to put it in.
 * [modifier] holds the drag gesture.
 */
@Composable
internal fun PlaylistReorderHandle(index: Int, count: Int, active: Boolean, move: (Int, Int) -> Unit,
    modifier: Modifier = Modifier) {
    val dragLabel = stringResource(R.string.reorder)
    val moveUp = stringResource(R.string.move_up)
    val moveDown = stringResource(R.string.move_down)
    Box(modifier.size(48.dp).semantics {
        contentDescription = dragLabel
        customActions = listOfNotNull(
            if (index > 0) CustomAccessibilityAction(moveUp) { move(index, index - 1); true } else null,
            if (index + 1 < count) CustomAccessibilityAction(moveDown) { move(index, index + 2); true } else null)
    }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.drag_handle_default), null,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


@Composable
fun PersonalPlaylistScreen(page: Page.PersonalPlaylist, library: LibraryContent, onBack: () -> Unit,
    onPlay: (PageQueue) -> Unit, onUpNext: (List<FeedPageItem>, UpNextPlace) -> Unit,
    onDeleted: () -> Unit = onBack) {
    val language = stringResource(R.string.language_tag)
    val view by library.playlists.collectAsState()
    val playlist = view.playlists.find { it.id == page.id }
    val list = rememberLazyListState()
    val entries = playlist?.entries.orEmpty()
    val kind = PageKind.PERSONAL_PLAYLIST
    var reversed by rememberSaveable(page.id) { mutableStateOf(false) }
    val movable = canMoveRows(kind, reversed)
    val ordered = remember(entries, reversed) { rowOrder(kind, entries.size, reversed).map { entries[it] } }
    val playIndexes = remember(ordered) { ordered.mapIndexed { index, entry -> entry.id to index }.toMap() }
    val reorder = remember(page.id) { ListReorder(entries.map { it.id }) }
    LaunchedEffect(entries) { reorder.reset(entries.map { it.id }) }
    val items = ordered.map { it.track.playItem() }
    fun queue(items: List<FeedPageItem>, index: Int) = playlist?.let {
        PageQueue(items, index, keyCoverSource(items.getOrNull(index)?.feedGuid), it.name)
    }
    fun play(index: Int) { queue(items, index)?.let(onPlay) }
    val title = playlist?.name ?: page.name
    // musicindex ADR 0166: a personal playlist has Shuffle and Play, no right button, and no date of the last update.
    val tracks = entries.map { it.track }
    val newTracks = library.views.collectAsState().value.lists.new.trackGuids()
    library.downloads?.revision?.collectAsState()?.value
    val showExplicit by library.showExplicit.collectAsState()
    val downloads = library.pageDownloads(tracks.map {
        LibraryItem.Track(it.feedGuid, it.trackGuid, it.group) to playBlock(it.isExplicit, showExplicit)
    },
        complete = playlist != null)
    val trackCount = entries.size.toUInt()
    val actions = pageActions(PageKind.PERSONAL_PLAYLIST, MediumGroup.MUSIC, downloads.states.any { it.playBlock == null }, false, false, trackCount, true, downloads, library = null, privateFeed = false, language = language)
    val menu = PageMenu.shown(actions.menu)
    val placeholder = EntityColors.color(RowDotColor.PLAYLIST, isSystemInDarkTheme())
    val artwork = remember(playlist) {
        playlist?.let { EntityArtworkInput.personalPlaylist(it).resolve() } ?: EntityCoverArt.Placeholder
    }
    val cover = when (artwork) {
        is EntityCoverArt.Image -> artwork.cover
        is EntityCoverArt.Mosaic -> artwork.cells.firstOrNull()
        EntityCoverArt.Placeholder -> null
    }
    val selection = rememberPageSelection(page.id)
    val selectable = entries.filter { playBlock(it.track.isExplicit, showExplicit) == null }.map { it.id }.toSet()
    KeepSelection(selection, selectable.takeIf { playlist != null })
    val selected = entries.filter { it.id in selection.value.selected }
    val byId = remember(entries) { entries.associateBy { it.id } }
    val order = reorder.keys
    val shown = if (movable) remember(order, byId) { order.mapNotNull { byId[it] } } else ordered
    PageScaffold(title, cover, pageSelectionBack(selection, onBack),
        earlyRows = remember(shown) {
            shown.map { entry ->
                earlyCoverRow(entry.id) { entry.track.artworkUrl?.let { Cover(it, keyCoverSource(entry.track.feedGuid)) } }
            }
        },
        selectionAction = if (selection.value.isActive) { { PageSelectAll(selection, selectable) } } else null,
        bottomBar = if (selection.value.isActive) { { PageSelectionBar(selection, library,
            listOf(LibraryAddTarget.Tracks(selected.map { it.track })), true,
            playlistEntries = selected, playlistId = page.id) } } else null,
        menu = if (playlist == null || menu.isEmpty()) null else { close ->
            PageMenuItems(menu, close, { place -> onUpNext(items, place) },
                { library.selectPlaylist(tracks) },
                onDownload = { library.add(LibraryAddTarget.Tracks(tracks), download = true) },
                downloadWord = actions.downloadWord, removeDownloadsWord = actions.removeDownloadsWord,
                onRemoveDownloads = { library.removePageDownloads(tracks.map { it.trackGuid }, title, all = trackCount != 1u) },
                onSelect = { selection.value = selection.value.start() },
                reverse = pageReverseItem(kind, trackCount, reversed, language),
                onReverse = {
                    reorder.cancel()
                    reversed = !reversed
                    list.requestScrollToItem(0)
                },
                onDeletePlaylist = { library.deletePlaylist(playlist, onDeleted) })
        },
        header = { titlePlaced ->
            PageHeaderContent(titlePlaced,
                artwork = { PageHeaderArtwork(artwork, placeholder) },
                title = title,
                metadata = PageDates.metadataText(playlistMetadataLine(null, language), labelLocale(), language),
                play = actions.play,
                onPlay = { action -> queue(items, 0)?.copy(action = action.pageQueueAction())?.let(onPlay) },
                onShuffle = { queue(items.inShuffleOrder(Random.nextLong()), 0)?.copy(action = PageQueueAction.PLAY)?.let(onPlay) })
        }, list = list) {
        item(key = "playlist-error") { PlaylistError(library) }
        if (playlist == null) item(key = "playlist-deleted") { Text(stringResource(R.string.playlist_deleted), Modifier.padding(16.dp)) }
        else {
            // The rows show the order of the drag. The lib keeps the order, and the index of each action is its index there.
            items(shown, key = { entry -> entry.id }) { entry ->
                val index = playlist.entries.indexOf(entry)
                val playIndex = playIndexes.getValue(entry.id)
                val track = entry.track
                val lifted = movable && reorder.dragged == entry.id
                // The lifted row follows the finger with elevation, and the other rows move aside with an animation.
                Surface(Modifier.then(if (lifted) Modifier.zIndex(1f).graphicsLayer { translationY = reorder.translation }
                    else Modifier.animateItem()), shadowElevation = if (lifted) 8.dp else 0.dp) {
                    val isNew = track.trackGuid in newTracks
                    val privateText = privateTrackText(track, language)
                    val mark = privateText?.mark
                    val title = privateText?.title ?: track.title
                    val lines = track.lines(RowList.PlaylistPage, language)
                    val label = listOfNotNull(title.withExplicitLabel(track.isExplicit), mark, lines.spoken())
                        .joinToString(", ").withNewTrackLabel(isNew)
                    CompositionLocalProvider(LocalLibraryList provides true) {
                        PageSelectionRow(selection, selectable, entry.id, label) {
                            val item = LibraryItem.Track(track.feedGuid, track.trackGuid, track.group)
                            val block = playBlock(track.isExplicit, showExplicit)
                            val controls = trackRowControls(item, track.audioUrl.isNotBlank() || track.candidates.isNotEmpty(),
                                playBlock = block,
                                place = TrackRowPlace.PLAYLIST, title = track.title,
                                upNext = { onUpNext(listOf(items[playIndex]), it) },
                                playlist = { library.selectPlaylist(listOf(track)) },
                                download = {
                                    if (library.tracks(item).isEmpty()) {
                                        library.add(LibraryAddTarget.Tracks(listOf(track)), download = true)
                                    } else library.downloadStored(item)
                                },
                                removeFromPlace = { library.removePlaylistEntry(page.id, entry) })
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TrackRowSlide(controls.actions, controls.privateItem, controls.run, Modifier.weight(1f)) { modifier ->
                                    PlaylistTrackRow(title, track.isExplicit, lines,
                                        track.artworkUrl, keyCoverSource(track.feedGuid),
                                        EntityColors.color(RowDotColor.TRACK, isSystemInDarkTheme()),
                                        playsNow(track.feedGuid, track.trackGuid), item, privateMark = mark, isNew = isNew, playBlock = block,
                                        more = { LibraryTrackMenu(track.title, controls.actions, controls.privateItem, controls.run) { close ->
                                            ActionMenuItem(stringResource(R.string.action_play), R.drawable.play_arrow_default) { close(); play(playIndex) }
                                            if (movable) {
                                                ActionMenuItem(stringResource(R.string.move_up), R.drawable.arrow_upward_default, enabled = index > 0) {
                                                    close()
                                                    library.movePlaylist(page.id, index, index - 1)
                                                }
                                                ActionMenuItem(stringResource(R.string.move_down), R.drawable.arrow_downward_default,
                                                    enabled = index + 1 < playlist.entries.size) {
                                                    close()
                                                    library.movePlaylist(page.id, index, index + 2)
                                                }
                                            }
                                        } }, modifier = modifier) { play(playIndex) }
                                }
                                if (movable && !LocalSelecting.current) PlaylistReorderHandle(index, playlist.entries.size, lifted,
                                    { from, to -> library.movePlaylist(page.id, from, to) },
                                    Modifier.pointerInput(entry.id) {
                                        fun slots() = list.layoutInfo.visibleItemsInfo.map { ReorderSlot(it.key, it.offset, it.size) }
                                        detectDragGestures(onDragStart = {
                                            slots().find { it.key == entry.id }?.let { reorder.start(entry.id, it) }
                                        }, onDragCancel = { reorder.cancel() }, onDragEnd = {
                                            reorder.end()?.let { (from, to) -> library.movePlaylist(page.id, from, to) }
                                        }) { change, amount ->
                                            change.consume()
                                            reorder.dragBy(amount.y, slots())
                                        }
                                    })
                            }
                        }
                    }
                }
            }
            // musicindex ADR 0166 R-PAGEHEADER-4: the count and the total time under the last row.
            pageFooter(null, pageTotalText(entries.map { it.track.durationSeconds }, language = language))
        }
    }
}
