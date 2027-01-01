package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.*
import org.rainbrook.rainbrook.ui.lines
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
    /** The page shows the stored release, because the index gave no header. */
    val isStored: Boolean = false,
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
        val completeTracks = isStored || (source?.completeTracks ?: true)
        val hasFunding = it.fundingLinks.isNotEmpty()
        val actions = pageActions(it.kind, group, hasItems, hasFunding, it.information != null, count, completeTracks, downloads, library, privateFeed = coverSource == CoverSource.PrivateFeed, language = language)
        if (canPlay == hasItems) actions else {
            val playback = pageActions(it.kind, group, canPlay, hasFunding, it.information != null, count, completeTracks, downloads, library, privateFeed = coverSource == CoverSource.PrivateFeed, language = language)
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

/**
 * The state of a public release page. With no header from the index, [stored] gives the header and the rows, so the menu
 * and Play work with no network (Rainbrook ADR 0044 §The Library item 4). The request state stays, for **Try Again**.
 */
fun FeedPageView.releaseState(stored: LibraryRelease?, showExplicit: Boolean, language: String): PageScreenState {
    val page = screenState(CoverSource.Index)
    if (header != null || isWithheld || stored == null || stored.tracks.isEmpty()) return page
    val rows = stored.tracks.mapIndexed { index, track ->
        FeedPageRow(playBlock = playBlock(track.isExplicit, showExplicit), isExplicit = track.isExplicit, id = index.toULong(),
            feedGuid = track.feedGuid, trackGuid = track.trackGuid, title = track.title, titleIsFallback = false,
            artist = track.artist.ifBlank { null }, artistIsFallback = false, durationSecs = track.durationSeconds,
            imageUrl = track.artworkUrl, pending = false, item = track.playItem(), queueIndex = index.toULong(),
            lines = track.lines(RowList.ReleasePage, language))
    }
    val canPlay = rows.any { it.playBlock == null && it.item?.isPlayable() == true }
    val word = stored.typeWord.ifBlank { null }?.let { storedTypeWordText(it, language) }
    val storedHeader = FeedPageHeader(information = null, isExplicit = stored.isExplicit, kind = PageKind.RELEASE,
        title = stored.title, typeWord = word, metadataLine = releaseMetadataLine(word, stored.releaseDate), description = null,
        subtitle = stored.artist.ifBlank { null }?.let { PageSubtitle(it, isFallback = false, link = null) },
        imageUrl = stored.artworkUrl, fundingLinks = emptyList(),
        actions = pageActions(PageKind.RELEASE, stored.group, canPlay, false, false, rows.size.toUInt(), true, null, null, privateFeed = false, language = language))
    val footer = pageTotalText(stored.tracks.map { it.durationSeconds }, language = language)?.let { PageFooter(stored.releaseDate, it) }
    return page.copy(group = stored.group, header = storedHeader, rows = rows, canPlay = canPlay, canAddRelease = false,
        footer = footer, isStored = true)
}
