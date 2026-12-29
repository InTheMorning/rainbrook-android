package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.*
import org.rainbrook.rainbrook.player.PlayButtonAction
import org.rainbrook.rainbrook.player.playableCandidates
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.FeedPageRow
import uniffi.musicindex_ffi.FeedPageView
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.QueuePage
import uniffi.musicindex_ffi.PageQueue as BindingPageQueue
import uniffi.musicindex_ffi.pageQueue

/** The tracks of a page that a tap plays. [title] is the page title, which the queue shows in the heading of the context. */
data class PageQueue(
    val items: List<FeedPageItem>,
    val start: Int,
    val coverSource: CoverSource,
    val title: String?,
    val action: PageQueueAction = PageQueueAction.TRACK,
    val page: QueuePage? = null,
) {
    internal fun startContext(items: List<QueueItem>) =
        QueueEvent.StartContext(items, start.toUInt(), title, clearUpNext = action == PageQueueAction.PLAY, page = page)
}

enum class PageQueueAction { TRACK, PLAY, PLAY_NEXT, ADD_TO_QUEUE }

internal fun PlayButtonAction.pageQueueAction(): PageQueueAction = when (this) {
    PlayButtonAction.PLAY -> PageQueueAction.PLAY
    PlayButtonAction.PLAY_NEXT -> PageQueueAction.PLAY_NEXT
    PlayButtonAction.ADD_TO_QUEUE -> PageQueueAction.ADD_TO_QUEUE
}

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
