package org.rainbrook.rainbrook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.*
import uniffi.musicindex_ffi.*

private val pageSelectionSaver = listSaver<LibrarySelection, String>(
    save = { listOf(it.isActive.toString()) + it.selected },
    restore = { LibrarySelection(it.first().toBoolean(), it.drop(1).toSet()) },
)

/**
 * A Library list or a page keeps its selection through a configuration change (Rainbrook ADR 0044 items 17 to 24).
 * A change of a key ends the selection.
 */
@Composable
internal fun rememberPageSelection(vararg keys: Any?): MutableState<LibrarySelection> =
    rememberSaveable(*keys, stateSaver = pageSelectionSaver) { mutableStateOf(LibrarySelection()) }

/** Keep the selected IDs that are in the loaded list (Rainbrook ADR 0044 item 17). */
@Composable
internal fun KeepSelection(selection: MutableState<LibrarySelection>, ids: Set<String>?) {
    LaunchedEffect(ids) {
        if (ids != null) selection.value = selection.value.keep(ids)
    }
}

@Composable
internal fun PageSelectAll(selection: MutableState<LibrarySelection>, selectable: Set<String>) {
    TextButton(onClick = { selection.value = selection.value.toggleAll(selectable) }) {
        Text(stringResource(if (selection.value.allSelected(selectable)) R.string.clear_selection else R.string.select_all))
    }
}

@Composable
internal fun pageSelectionBack(selection: MutableState<LibrarySelection>, onBack: () -> Unit): () -> Unit {
    val back = { if (selection.value.isActive) selection.value = selection.value.end() else onBack() }
    BackHandler(selection.value.isActive, back)
    return back
}

@Composable
internal fun PageSelectionRow(selection: MutableState<LibrarySelection>, selectable: Set<String>, id: String,
    label: String, row: @Composable () -> Unit) {
    if (selection.value.isActive) SelectableRow(ItemSelect(id in selection.value.selected, id in selectable, label,
        { selection.value = selection.value.toggle(id, selectable) }), row)
    else row()
}

/** Each page button ends the selection. A playlist removal uses entry ids, also when two entries have the same track. */
@Composable
internal fun PageSelectionBar(selection: MutableState<LibrarySelection>, library: LibraryContent,
    targets: List<LibraryAddTarget>, canAdd: Boolean, source: FeedPageView? = null,
    playlistEntries: List<PersonalPlaylistEntry>? = null, playlistId: String? = null,
    showsAdd: Boolean = true, items: List<FeedPageItem> = emptyList()) {
    val rows = LocalLibraryRows.current
    val view by library.views.collectAsState()
    library.downloads?.revision?.collectAsState()?.value
    val tracks = targets.flatMap { target ->
        when (target) {
            is LibraryAddTarget.Tracks -> target.tracks
            is LibraryAddTarget.Track -> view.allTracks.filter { it.trackGuid == target.trackGuid }
            else -> emptyList()
        }
    }
    val guids = targets.flatMap { target -> when (target) {
        is LibraryAddTarget.Track -> listOf(target.trackGuid)
        is LibraryAddTarget.Tracks -> target.tracks.map { it.trackGuid }
        else -> emptyList()
    } }
    val missing = guids.any { guid -> view.allTracks.none { it.trackGuid == guid } }
    val removable = tracks.filter { track -> view.allTracks.any { it.trackGuid == track.trackGuid } }
    val downloadable = guids.any { guid ->
        if (view.allTracks.none { it.trackGuid == guid }) canAdd else library.downloads?.canDownload(guid) == true
    }
    fun add(download: Boolean) {
        val selected = selection.value.selected.size
        if (items.isNotEmpty() && rows != null) rows.addTracks(items, source, download, selected)
        else library.add(targets, source, download, selected)
    }
    fun finish(action: () -> Unit) { action(); selection.value = selection.value.end() }
    val count = boostCountText(selection.value.selected.size.toLong(), CountUnit.TRACK, stringResource(R.string.language_tag))
    LibrarySelectionBar(count,
        canDownload = downloadable,
        canRemoveDownload = guids.any { library.downloads?.hasDownload(it) == true },
        canRemove = if (playlistId != null) !playlistEntries.isNullOrEmpty() else removable.isNotEmpty(),
        onDone = { selection.value = selection.value.end() },
        onDownload = { finish { add(true) } },
        onRemoveDownload = { finish { library.removeSelectedDownloads(tracks, tracks.map { it.title }) } },
        onRemove = { finish {
            if (playlistId != null) library.removePlaylistEntry(playlistId, playlistEntries.orEmpty())
            else library.removeSelection(LibrarySelectionItems.Tracks(removable.map { it.trackGuid }, removable.map { it.title }))
        } },
        canAdd = if (showsAdd) canAdd && missing else null,
        onAdd = { finish { add(false) } },
        removesFromPlaylist = playlistId != null,
        removesPrivate = removable.any { isPrivateKey(it.feedGuid) })
}
