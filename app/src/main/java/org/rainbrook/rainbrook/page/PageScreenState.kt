package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.*
import uniffi.musicindex_ffi.*

data class PageScreenState(
    val coverSource: CoverSource,
    val header: FeedPageHeader?,
    val rows: List<FeedPageRow>,
    val state: ListState,
    val canPlay: Boolean,
    val actions: List<PageAction>,
    val canAddRelease: Boolean,
    val source: FeedPageView? = null,
) {
    fun showsLoading(row: FeedPageRow): Boolean = row.pending && state !is ListState.Failed

    /** The binding refuses a track add from a failed page (musicindex ADR 0125 R-API-1). */
    val canAddTrack: Boolean get() = state !is ListState.Failed

    fun queue(): List<FeedPageItem> = view().queue()
    fun queueFrom(row: FeedPageRow): PageQueue? = view().queueFrom(row, coverSource)
    fun queueFromStart(): PageQueue = view().queueFromStart(coverSource)
    private fun view() = FeedPageView(null, state, header, null, rows, canPlay, canAddRelease)
}

fun FeedPageView.screenState(coverSource: CoverSource) = PageScreenState(coverSource, header, rows, state, canPlay,
    PageActions.shown(header?.actions.orEmpty()), canAddRelease, this)
