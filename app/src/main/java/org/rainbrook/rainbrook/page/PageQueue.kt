package org.rainbrook.rainbrook.page

import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.FeedPageRow
import uniffi.musicindex_ffi.FeedPageView

data class PageQueue(val items: List<FeedPageItem>, val start: Int)

fun FeedPageView.queue(): List<FeedPageItem> = rows.filter { it.item != null }
    .sortedBy { it.queueIndex }.mapNotNull { it.item }

fun FeedPageView.queueFrom(row: FeedPageRow): PageQueue? {
    if (row.item == null) return null
    val start = row.queueIndex ?: return null
    return PageQueue(queue(), start.toInt())
}
