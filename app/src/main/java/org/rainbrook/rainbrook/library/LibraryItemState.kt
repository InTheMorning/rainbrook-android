package org.rainbrook.rainbrook.library

import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.trackItemState
import uniffi.musicindex_ffi.SearchListRow
import uniffi.musicindex_ffi.SearchListRowTarget
import uniffi.musicindex_ffi.SearchRowEntity

sealed interface LibraryItem {
    val feedGuid: String
    data class Release(override val feedGuid: String) : LibraryItem
    data class Track(override val feedGuid: String, val trackGuid: String) : LibraryItem
}

data class SavedItems(val releases: Set<String> = emptySet(), val tracks: Set<String> = emptySet()) {
    fun state(item: LibraryItem): LibraryItemState = trackItemState(when (item) {
        is LibraryItem.Release -> item.feedGuid in releases
        is LibraryItem.Track -> item.trackGuid in tracks
    }, false, null, null)
}

// A release row has its feed GUID only in its target. Its `feedGuid` is null.
fun SearchListRow.libraryItem(): LibraryItem? = when (entity) {
    SearchRowEntity.TRACK -> feedGuid?.let { LibraryItem.Track(it, entityId) }
    SearchRowEntity.FEED -> (target as? SearchListRowTarget.Release)?.let { LibraryItem.Release(it.feedGuid) }
    else -> null
}

fun performLibraryItemTap(state: LibraryItemState, add: () -> Unit, more: () -> Unit,
    stop: () -> Unit, retry: () -> Unit) {
    when (uniffi.musicindex_ffi.libraryItemTap(state)) {
        uniffi.musicindex_ffi.DownloadTap.ADD_TO_LIBRARY -> add()
        uniffi.musicindex_ffi.DownloadTap.MORE -> more()
        uniffi.musicindex_ffi.DownloadTap.STOP_DOWNLOAD -> stop()
        uniffi.musicindex_ffi.DownloadTap.RETRY_DOWNLOAD -> retry()
    }
}
