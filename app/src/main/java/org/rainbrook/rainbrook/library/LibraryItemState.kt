package org.rainbrook.rainbrook.library

import uniffi.musicindex_ffi.LibraryAddTarget
import uniffi.musicindex_ffi.LibraryCuratorData
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.RowDotColor
import uniffi.musicindex_ffi.trackItemState
import uniffi.musicindex_ffi.SearchListRow
import uniffi.musicindex_ffi.SearchListRowTarget
import uniffi.musicindex_ffi.SearchRowEntity

sealed interface LibraryItem {
    val feedGuid: String
    /** The route group of the feed page that gives the item. `null` is the group music. */
    val group: MediumGroup? get() = null
    data class Release(override val feedGuid: String, override val group: MediumGroup? = null) : LibraryItem
    data class Track(override val feedGuid: String, val trackGuid: String, override val group: MediumGroup? = null) : LibraryItem

    /** The add target of the crate, with the group of the record (musicindex ADR 0149 R-PODSEARCH-5). */
    val addTarget: LibraryAddTarget get() = when (this) {
        is Release -> LibraryAddTarget.ReleaseFeed(feedGuid, group ?: MediumGroup.MUSIC)
        is Track -> LibraryAddTarget.Track(feedGuid, trackGuid, group ?: MediumGroup.MUSIC)
    }
}

data class SavedItems(val releases: Set<String> = emptySet(), val tracks: Set<String> = emptySet()) {
    fun state(item: LibraryItem): LibraryItemState = trackItemState(when (item) {
        is LibraryItem.Release -> item.feedGuid in releases
        is LibraryItem.Track -> item.trackGuid in tracks
    }, false, null, null)
}

/** The dot of a curator row (musicindex ADR 0119 R-CURATOR-8). The binding gives the token. The second value is true for a ring. */
fun LibraryCuratorData.dot(): Pair<RowDotColor, Boolean> {
    val token = role ?: return RowDotColor.FEED to true
    val color = RowDotColor.entries.firstOrNull { it.name.equals(token, ignoreCase = true) }
    return (color ?: RowDotColor.FEED) to false
}

// A release row has its feed GUID only in its target. Its `feedGuid` is null.
fun SearchListRow.libraryItem(): LibraryItem? = when (entity) {
    // A show or an episode of the podcast request reads its page in the group podcast (musicindex ADR 0149
    // R-PODSEARCH-1 item 5).
    SearchRowEntity.TRACK -> feedGuid?.let {
        LibraryItem.Track(it, entityId, if (target is SearchListRowTarget.Episode) MediumGroup.PODCAST else null)
    }
    // musicindex ADR 0149 open point 4: the Library keeps a show as a release.
    SearchRowEntity.FEED -> when (val target = target) {
        is SearchListRowTarget.Release -> LibraryItem.Release(target.feedGuid)
        is SearchListRowTarget.Show -> LibraryItem.Release(target.feedGuid, MediumGroup.PODCAST)
        else -> null
    }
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

/**
 * The items of **Download** in the page header ⋯. A release page and a show page download the feed in the group of the
 * page. An episode page downloads its rows, as the iPhone does after `df4a84b`.
 */
fun pageDownloadItems(feedGuid: String, group: MediumGroup?, episode: Boolean,
    rows: List<uniffi.musicindex_ffi.FeedPageItem>): List<LibraryItem> =
    if (episode) rows.map { LibraryItem.Track(it.feedGuid, it.trackGuid, group) }
    else listOf(LibraryItem.Release(feedGuid, group))
