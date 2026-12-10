package org.rainbrook.rainbrook.page

import uniffi.musicindex_ffi.*

data class PageScreenState(
    val header: FeedPageHeader?,
    val rows: List<FeedPageRow>,
    val state: ListState,
    val canPlay: Boolean,
    val actions: List<PageAction>,
    val source: FeedPageView? = null,
) {
    fun showsLoading(row: FeedPageRow): Boolean = row.pending && state !is ListState.Failed

    fun queue(): List<FeedPageItem> = view().queue()
    fun queueFrom(row: FeedPageRow): PageQueue? = view().queueFrom(row)
    private fun view() = FeedPageView(null, state, header, null, rows, canPlay)
}

fun FeedPageView.screenState() = PageScreenState(header, rows, state, canPlay,
    PageActions.shown(header?.actions.orEmpty()), this)
