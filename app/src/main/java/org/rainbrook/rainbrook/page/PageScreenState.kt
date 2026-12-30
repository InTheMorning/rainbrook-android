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

    /** The items of ⋯ that this app shows (musicindex ADR 0166 R-PAGEHEADER-1 item 3). */
    val menu: List<PageMenuItem> get() = PageMenu.shown(header?.actions?.menu.orEmpty())

    /** [library] has the Library facts of a public release page, and null for each other page. */
    fun actions(downloads: PageDownloads, language: String, library: PageLibrary? = null): PageActions? = header?.let {
        if (source?.isWithheld == true) return it.actions
        val hasItems = rows.any { row -> row.item != null }
        val count = rows.size.toUInt()
        val hasFunding = it.fundingLinks.isNotEmpty()
        val actions = pageActions(it.kind, hasItems, hasFunding, it.information != null, count, downloads, library, privateFeed = coverSource == CoverSource.PrivateFeed, language = language)
        if (canPlay == hasItems) actions else {
            val playback = pageActions(it.kind, canPlay, hasFunding, it.information != null, count, downloads, library, privateFeed = coverSource == CoverSource.PrivateFeed, language = language)
            actions.copy(play = playback.play, menu = actions.menu.filterNot { item ->
                item == PageMenuItem.PLAY_NEXT || item == PageMenuItem.ADD_TO_QUEUE
            })
        }
    }

    fun queue(): List<FeedPageItem> = pageQueue(rows, null)?.items.orEmpty()
    fun queueFrom(row: FeedPageRow): PageQueue? = rows.playbackQueue(row.id)?.withPage(coverSource, header?.title)
    fun queueFromStart(): PageQueue? = rows.playbackQueue()?.withPage(coverSource, header?.title)
    fun shuffledQueue(seed: Long): PageQueue? = queueFromStart()?.let { it.copy(items = it.items.inShuffleOrder(seed), action = PageQueueAction.PLAY) }
}

fun FeedPageView.screenState(coverSource: CoverSource) = PageScreenState(coverSource, group, header, rows, state,
    canPlay && rows.any { it.item?.isPlayable() == true }, canAddRelease, footer, this)
