package org.rainbrook.rainbrook.library

import uniffi.musicindex_ffi.SearchListRow
import uniffi.musicindex_ffi.SearchListRowTarget
import uniffi.musicindex_ffi.SearchRowEntity

sealed interface LibraryItemState {
    data object NotInLibrary : LibraryItemState
    data object InLibrary : LibraryItemState
    data object Queued : LibraryItemState
    data class Downloading(val fraction: Float) : LibraryItemState
    data class Partly(val count: Int, val total: Int) : LibraryItemState
    data object Downloaded : LibraryItemState
    data object Failed : LibraryItemState
}

sealed interface LibraryItem {
    val feedGuid: String
    data class Release(override val feedGuid: String) : LibraryItem
    data class Track(override val feedGuid: String, val trackGuid: String) : LibraryItem
}

data class SavedItems(val releases: Set<String> = emptySet(), val tracks: Set<String> = emptySet()) {
    fun state(item: LibraryItem): LibraryItemState = if (when (item) {
        is LibraryItem.Release -> item.feedGuid in releases
        is LibraryItem.Track -> item.trackGuid in tracks
    }) LibraryItemState.InLibrary else LibraryItemState.NotInLibrary
}

// A release row has its feed GUID only in its target. Its `feedGuid` is null.
fun SearchListRow.libraryItem(): LibraryItem? = when (entity) {
    SearchRowEntity.TRACK -> feedGuid?.let { LibraryItem.Track(it, entityId) }
    SearchRowEntity.FEED -> (target as? SearchListRowTarget.Release)?.let { LibraryItem.Release(it.feedGuid) }
    else -> null
}
