package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.*
import uniffi.musicindex_ffi.*

data class PageScreenState(
    val coverSource: CoverSource,
    val group: MediumGroup,
    val header: FeedPageHeader?,
    val rows: List<FeedPageRow>,
    val state: ListState,
    val canPlay: Boolean,
    val canAddRelease: Boolean,
    val footer: PageFooter? = null,
    val source: FeedPageView? = null,
) {
    fun showsLoading(row: FeedPageRow): Boolean = row.pending && state !is ListState.Failed

    /** The binding refuses a track add from a failed page (musicindex ADR 0125 R-API-1). */
    val canAddTrack: Boolean get() = state !is ListState.Failed

    /** The items of ⋯ that this app shows (musicindex ADR 0142 R-PAGEHEADER-1 item 3). */
    val menu: List<PageMenuItem> get() = PageMenu.shown(header?.actions?.menu.orEmpty())

    fun queue(): List<FeedPageItem> = view().queue()
    fun queueFrom(row: FeedPageRow): PageQueue? = view().queueFrom(row, coverSource)
    fun queueFromStart(): PageQueue = view().queueFromStart(coverSource)
    fun shuffledQueue(seed: Long): PageQueue = queueFromStart().let { it.copy(items = it.items.inShuffleOrder(seed)) }
    private fun view() = FeedPageView(group, null, state, header, footer, null, rows, canPlay, canAddRelease)
}

fun FeedPageView.screenState(coverSource: CoverSource) = PageScreenState(coverSource, group, header, rows, state, canPlay,
    canAddRelease, footer, this)
