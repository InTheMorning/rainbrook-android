package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import org.rainbrook.rainbrook.page.inShuffleOrder
import uniffi.musicindex_ffi.*

val LocalPlaylistContent = compositionLocalOf<LibraryContent?> { null }

@Composable
internal fun PlaylistError(library: LibraryContent) {
    val failed by library.playlistError.collectAsState()
    if (failed) Text(stringResource(R.string.playlists_save_error),
        Modifier.padding(16.dp).politeLiveRegion(), color = MaterialTheme.colorScheme.error)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewPlaylistScreen(library: LibraryContent, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.new_playlist)) }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back)) }
        })
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.playlist_name)) },
            modifier = Modifier.fillMaxWidth().padding(16.dp), singleLine = true)
        PlaylistError(library)
        Button(enabled = name.trim().isNotEmpty() && !saving, modifier = Modifier.padding(horizontal = 16.dp), onClick = {
            saving = true
            scope.launch {
                if (library.createPlaylist(name)) { library.playlistDraft = emptyList(); onBack() }
                saving = false
            }
        }) { Text(stringResource(R.string.playlist_create)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPicker(library: LibraryContent, onPage: (Page) -> Unit) {
    val selection by library.playlistSelection.collectAsState()
    val tracks = selection ?: return
    val view by library.playlists.collectAsState()
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = { library.playlistSelection.value = null }) {
        Text(stringResource(R.string.add_to_playlist), Modifier.padding(16.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge)
        PlaylistError(library)
        LazyColumn {
            item { ListItem(modifier = Modifier.clickable(enabled = !saving) {
                library.playlistDraft = tracks
                library.playlistSelection.value = null
                onPage(Page.NewPlaylist)
            }) { Text(stringResource(R.string.new_playlist)) } }
            items(view.playlists, key = { it.id }) { playlist ->
                ListItem(modifier = Modifier.clickable(enabled = !saving) {
                    saving = true
                    scope.launch {
                        if (library.addToPlaylist(playlist.id, tracks)) library.playlistSelection.value = null
                        saving = false
                    }
                }) { Text(playlist.name) }
            }
        }
    }
}

@Composable
fun PersonalPlaylistRow(playlist: PersonalPlaylist, onClick: () -> Unit) {
    ListItem(modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            TrackArtwork(playlist.entries.firstOrNull()?.track?.artworkUrl?.let { Cover(it, keyCoverSource(playlist.entries.firstOrNull()?.track?.feedGuid)) },
                CoverUse.Page, size = 48.dp, shape = MaterialTheme.shapes.small) {
                MarkPlaceholder(EntityColors.color(RowDotColor.PLAYLIST, androidx.compose.foundation.isSystemInDarkTheme()))
            }
        }, supportingContent = {
            Column {
                Text(pluralStringResource(R.plurals.playlist_count, playlist.entries.size, playlist.entries.size))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.lock_default), null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.your_playlist_phone))
                }
            }
        }) { Text(playlist.name) }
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

private fun LibraryTrack.playItem() = FeedPageItem(group, feedGuid, trackGuid, title, artist, artworkUrl, audioUrl, candidates, durationSeconds)

@Composable
fun PersonalPlaylistScreen(page: Page.PersonalPlaylist, library: LibraryContent, onBack: () -> Unit,
    onPlay: (PageQueue) -> Unit, onUpNext: (List<FeedPageItem>, UpNextPlace) -> Unit) {
    val view by library.playlists.collectAsState()
    val playlist = view.playlists.find { it.id == page.id }
    val list = rememberLazyListState()
    var dragging by remember { mutableStateOf<String?>(null) }
    var target by remember { mutableIntStateOf(0) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val entries = playlist?.entries.orEmpty()
    val items = entries.map { it.track.playItem() }
    fun queue(items: List<FeedPageItem>, index: Int) = playlist?.let {
        PageQueue(items, index, keyCoverSource(items.getOrNull(index)?.feedGuid), it.name)
    }
    fun play(index: Int) { queue(items, index)?.let(onPlay) }
    val title = playlist?.name ?: page.name
    // musicindex ADR 0142: a personal playlist has Shuffle and Play, no right button, and no date of the last update.
    val actions = pageActions(PageKind.PERSONAL_PLAYLIST, entries.isNotEmpty(), false, entries.size.toUInt())
    val menu = PageMenu.shown(actions.menu)
    val placeholder = EntityColors.color(RowDotColor.PLAYLIST, isSystemInDarkTheme())
    val first = entries.firstOrNull()?.track
    val cover = first?.artworkUrl?.let { Cover(it, keyCoverSource(first.feedGuid)) }
    val selection = rememberPageSelection(page.id)
    val selectable = entries.map { it.id }.toSet()
    val selected = entries.filter { it.id in selection.value.selected }
    PageScaffold(title, cover, pageSelectionBack(selection, onBack),
        selectionAction = if (selection.value.isActive) { { PageSelectAll(selection, selectable) } } else null,
        bottomBar = if (selection.value.isActive) { { PageSelectionBar(selection, library,
            listOf(LibraryAddTarget.Tracks(selected.map { it.track })), true,
            playlistEntries = selected, playlistId = page.id) } } else null,
        menu = if (playlist == null) null else { close ->
            PageMenuItems(menu, close, { place -> onUpNext(items, place) },
                { library.playlistSelection.value = entries.map { it.track } },
                onSelect = { selection.value = selection.value.start() })
            DropdownMenuItem(text = { Text(stringResource(R.string.delete_playlist)) }, onClick = {
                close(); library.deletePlaylist(playlist)
            })
        },
        header = { titlePlaced ->
            PageHeaderContent(titlePlaced,
                artwork = { PageHeaderArtwork(cover, placeholder) },
                title = title,
                metadata = PageDates.metadataText(playlistMetadataLine(null)),
                play = actions.play,
                onPlay = { play(0) },
                onShuffle = { queue(items.inShuffleOrder(Random.nextLong()), 0)?.let(onPlay) })
        }, list = list) {
        item(key = "playlist-error") { PlaylistError(library) }
        if (playlist == null) item(key = "playlist-deleted") { Text(stringResource(R.string.playlist_deleted), Modifier.padding(16.dp)) }
        else {
            itemsIndexed(playlist.entries, key = { _, entry -> entry.id }) { index, entry ->
                var menuOpen by remember { mutableStateOf(false) }
                val track = entry.track
                // musicindex ADR 0141 R-TRACKROW-4: a personal playlist shows tracks from many releases.
                PageSelectionRow(selection, selectable, entry.id, listOf(track.title, track.artist).joinToString(", ")) {
                    PlaylistTrackRow(TrackRowText.playlist(track.title, track.artist, track.durationSeconds), track.artworkUrl,
                        keyCoverSource(track.feedGuid), EntityColors.color(RowDotColor.TRACK, isSystemInDarkTheme()),
                        playsNow(track.feedGuid, track.trackGuid), LibraryItem.Track(track.feedGuid, track.trackGuid, track.group),
                        trailing = {
                            PlaylistReorderHandle(index, playlist.entries.size, dragging == entry.id,
                                { from, to -> library.movePlaylist(page.id, from, to) },
                                Modifier.pointerInput(entry.id, playlist.entries) {
                                    detectDragGesturesAfterLongPress(onDragStart = {
                                        dragging = entry.id; target = index
                                        dragY = list.layoutInfo.visibleItemsInfo.find { it.key == entry.id }?.let { it.offset + it.size / 2f } ?: 0f
                                    }, onDragCancel = { dragging = null }, onDragEnd = {
                                        if (dragging == entry.id && target != index) library.movePlaylist(page.id, index,
                                            if (target > index) target + 1 else target)
                                        dragging = null
                                    }) { change, amount ->
                                        change.consume()
                                        dragY += amount.y
                                        // The header and the notes are list items too. The key gives the entry.
                                        list.layoutInfo.visibleItemsInfo.find { dragY >= it.offset && dragY < it.offset + it.size }
                                            ?.let { item -> playlist.entries.indexOfFirst { it.id == item.key } }
                                            ?.takeIf { it >= 0 }?.let { target = it }
                                    }
                                })
                        }, more = {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more_named, track.title))
                            }
                            DropdownMenu(menuOpen, { menuOpen = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_play)) }, onClick = { menuOpen = false; play(index) })
                                UpNextMenuItems(true) { menuOpen = false; onUpNext(listOf(entry.track.playItem()), it) }
                                DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, enabled = index > 0,
                                    onClick = { menuOpen = false; library.movePlaylist(page.id, index, index - 1) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, enabled = index + 1 < playlist.entries.size,
                                    onClick = { menuOpen = false; library.movePlaylist(page.id, index, index + 2) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.remove_from_playlist)) }, onClick = {
                                    menuOpen = false; library.removePlaylistEntry(page.id, entry)
                                })
                            }
                        }
                    }) { play(index) }
                }
            }
            // musicindex ADR 0142 R-PAGEHEADER-4: the count and the total time under the last row.
            pageFooter(null, pageTotalText(entries.map { it.track.durationSeconds }))
        }
    }
}
