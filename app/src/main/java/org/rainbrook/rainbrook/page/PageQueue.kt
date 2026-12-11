package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.*
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.FeedPageRow
import uniffi.musicindex_ffi.FeedPageView

/** The tracks of a page that a tap plays. [title] is the page title, which Up Next shows under "Playing from". */
data class PageQueue(val items: List<FeedPageItem>, val start: Int, val coverSource: CoverSource, val title: String?)

fun FeedPageView.queue(): List<FeedPageItem> = rows.filter { it.item != null }
    .sortedBy { it.queueIndex }.mapNotNull { it.item }

fun FeedPageView.queueFrom(row: FeedPageRow, coverSource: CoverSource): PageQueue? {
    if (row.item == null) return null
    val start = row.queueIndex ?: return null
    return PageQueue(queue(), start.toInt(), coverSource, header?.title)
}

/** The queue of the page Play button: each track from the first. */
fun FeedPageView.queueFromStart(coverSource: CoverSource) = PageQueue(queue(), 0, coverSource, header?.title)
