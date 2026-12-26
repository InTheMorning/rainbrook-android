package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.*
import org.rainbrook.rainbrook.player.playableCandidates
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.FeedPageRow
import uniffi.musicindex_ffi.FeedPageView
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.PageQueue as BindingPageQueue
import uniffi.musicindex_ffi.pageQueue

/** The tracks of a page that a tap plays. [title] is the page title, which the queue shows in the heading of the context. */
data class PageQueue(val items: List<FeedPageItem>, val start: Int, val coverSource: CoverSource, val title: String?)

fun FeedPageView.queue(): List<FeedPageItem> = pageQueue(rows, null)?.items.orEmpty()

internal fun LibraryTrack.playItem() = FeedPageItem(
    isExplicit = isExplicit, group = group, feedGuid = feedGuid, trackGuid = trackGuid,
    title = title, artist = artist.ifEmpty { null }, imageUrl = artworkUrl, audioUrl = audioUrl,
    candidates = candidates, versions = versions, durationSecs = durationSeconds, pubDate = pubDate,
)

internal fun QueueItem.pageItem() = FeedPageItem(
    isExplicit = isExplicit, group = group, feedGuid = feedGuid, trackGuid = trackGuid,
    title = title, artist = artist, imageUrl = imageUrl, audioUrl = audioUrl,
    candidates = candidates, versions = versions, durationSecs = durationSeconds?.toLong(),
)

internal fun FeedPageItem.isPlayable(): Boolean =
    candidates.isEmpty() || playableCandidates(candidates).isNotEmpty()

internal fun List<FeedPageRow>.playbackQueue(rowId: ULong? = null): BindingPageQueue? =
    pageQueue(map { row ->
        if (row.id != rowId && row.item?.isPlayable() == false) row.copy(item = null) else row
    }, rowId)

internal fun BindingPageQueue.withPage(coverSource: CoverSource, title: String?): PageQueue =
    PageQueue(items, start.toInt(), coverSource, title)
