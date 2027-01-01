package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.random.Random
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.EntityArtworkInput
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.library.defaultListSelections
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.navigation.atSingles
import org.rainbrook.rainbrook.navigation.singlesContextPage
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.page.PageQueueAction
import org.rainbrook.rainbrook.page.SinglesPageModel
import org.rainbrook.rainbrook.page.inShuffleOrder
import org.rainbrook.rainbrook.page.isPlayable
import org.rainbrook.rainbrook.search.open
import uniffi.musicindex_ffi.*

/** The lines of the browse tab Releases. The list and the early covers use the same lines. */
internal fun releaseLines(view: RecentFeedsView, layout: LibraryLayout): List<LibraryLine<RecentFeedItem>> =
    libraryLines(view.items, { item ->
        when (item) {
            is RecentFeedItem.Release -> recentFeedKey("release", view.rows[item.row.toInt()].id)
            is RecentFeedItem.Singles -> item.group.id
        }
    }, emptyList(), layout)

internal fun releaseEarlyRows(view: RecentFeedsView, lines: List<LibraryLine<RecentFeedItem>>, sizes: List<Dp>) =
    lines.earlyRows(sizes) { item ->
        when (item) {
            is RecentFeedItem.Release -> view.rows[item.row.toInt()].imageUrl
                ?.let { EntityCoverArt.Image(Cover(it, CoverSource.Index)) } ?: EntityCoverArt.Placeholder
            is RecentFeedItem.Singles -> item.group.artwork()
        }
    }

private fun SinglesGroup.artwork() = EntityArtworkInput.namedArtist(coverImageUrls).resolve()

/** The releases and the groups of singles, in rows or in tiles (musicindex ADR 0169 R-SINGLES-4 items 5 and 6). */
internal fun LazyListScope.releaseItems(view: RecentFeedsView, lines: List<LibraryLine<RecentFeedItem>>,
    layout: LibraryLayout, onPage: (Page) -> Unit) {
    items(lines, key = { it.key }) { line ->
        if (layout == LibraryLayout.Rows) when (val item = line.entries.single()) {
            is RecentFeedItem.Release -> RecentFeedRowContent(view.rows[item.row.toInt()], onPage)
            is RecentFeedItem.Singles -> SinglesGroupEntry(item.group, layout, onPage)
        } else LibraryTileRow(line.entries.map { item -> {
            when (item) {
                is RecentFeedItem.Release -> RecentFeedTile(view.rows[item.row.toInt()], onPage)
                is RecentFeedItem.Singles -> SinglesGroupEntry(item.group, layout, onPage)
            }
        } })
    }
}

@Composable
internal fun RecentFeedTile(row: RecentFeedRow, onPage: (Page) -> Unit, podcast: Boolean = false) {
    val item = LibraryItem.Release(row.feedGuid, if (podcast) MediumGroup.PODCAST else null)
    val target = if (podcast) Page.Podcast(row.feedGuid, null, row.title) else Page.Release(row.feedGuid, row.title)
    LibraryTile(row.title, row.lines, row.imageUrl?.let { Cover(it, CoverSource.Index) }, RowDotColor.FEED,
        { onPage(target) }, item = item, isExplicit = row.isExplicit) {
        EntityStateIcon(item)
    }
}

/** The row or the tile of a group: the artist, the count and the date range. TalkBack reads the label of the crate. */
@Composable
internal fun SinglesGroupEntry(group: SinglesGroup, layout: LibraryLayout, onPage: (Page) -> Unit) {
    val language = stringResource(R.string.language_tag)
    val dates = PageDates.span(group.oldestDate, group.newestDate, labelLocale(), language)
    val label = singlesGroupLabel(group, dates, language)
    val artwork = remember(group.coverImageUrls) { group.artwork() }
    val open = { onPage(Page.Singles(group.id, group.artist)) }
    Box(Modifier.clearAndSetSemantics {
        contentDescription = label
        role = Role.Button
        onClick { open(); true }
    }) {
        if (layout == LibraryLayout.Rows) EntityRow(group.artist, group.lines, null, entity = RowDotColor.FEED,
            artwork = artwork, onClick = open)
        else SinglesGroupTile(group, artwork, open)
    }
}

/** The tile of a group uses the same parts as its row. */
@Composable
internal fun SinglesGroupTile(group: SinglesGroup, artwork: EntityCoverArt, onClick: () -> Unit) {
    val lines = group.lines.flatMap { line ->
        line.parts.mapIndexed { index, part -> RowLine(line.dot.takeIf { index == 0 }, listOf(part)) }
    }
    LibraryTile(group.artist, lines, null, RowDotColor.FEED, onClick, artwork = artwork)
}

/**
 * The page of a group of singles (musicindex ADR 0169 R-SINGLES-6): the artist, the date range, "Play n Singles", the
 * link to all singles of the artist and the list of singles.
 */
@Composable
internal fun SinglesScreen(page: Page.Singles, model: SinglesPageModel, onBack: () -> Unit, onPage: (Page) -> Unit,
    onSearch: (String) -> Unit, onPlay: (PageQueue) -> Unit, playItems: suspend (List<RecentFeedRow>) -> List<FeedPageItem>) {
    val view by model.views.collectAsState()
    val missing by model.missing.collectAsState()
    LaunchedEffect(missing) { if (missing) onBack() }
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    val language = stringResource(R.string.language_tag)
    val locale = labelLocale()
    fun playSingles(rows: List<RecentFeedRow>, artist: String, allTarget: SearchListRowTarget, shuffle: Boolean) {
        if (reading) return
        reading = true
        scope.launch {
            try {
                val tracks = playItems(rows).filter(FeedPageItem::isPlayable)
                if (tracks.isNotEmpty()) {
                    val items = if (shuffle) tracks.inShuffleOrder(Random.nextLong()) else tracks
                    onPlay(PageQueue(items, 0, CoverSource.Index, artist, PageQueueAction.PLAY, allTarget.singlesContextPage()))
                }
            } finally {
                reading = false
            }
        }
    }
    val shown = view
    val store = LocalListSelections.current
    val defaults = remember { defaultListSelections() }
    val selections by (store?.selections ?: defaults).collectAsState()
    val arrangement = remember(shown, selections, language) { shown?.let { singlesPageList(it, selections, language) } }
    val rows = remember(shown, arrangement) { arrangement?.order.orEmpty().map { requireNotNull(shown).rows[it.toInt()] } }
    val layout = arrangement?.layout?.libraryLayout ?: LibraryLayout.Rows
    val lines = remember(rows, layout) { libraryLines(rows, { recentFeedKey("release", it.id) }, emptyList(), layout) }
    val list = rememberLazyListState()
    val artwork = remember(shown?.rows) { EntityArtworkInput.namedArtist(shown?.rows.orEmpty().map { it.imageUrl }).resolve() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sizes = libraryCoverSizes(layout, constraints.maxWidth)
        val early = remember(lines, sizes) { lines.earlyRows(sizes) { it.coverArt() } }
        PageScaffold(page.artist, null, onBack, menu = null, list = list, earlyRows = early,
            listMenu = arrangement?.menu?.let { menu -> {
                PhoneListMenu(PhoneList.SINGLES_GROUP, menu, inPageBar = true) { list.requestScrollToItem(0) }
            } },
            header = { titlePlaced ->
                if (shown != null) PageHeaderContent(titlePlaced,
                    artwork = { PageHeaderArtwork(artwork, EntityColors.color(RowDotColor.FEED, androidx.compose.foundation.isSystemInDarkTheme())) },
                    title = shown.artist,
                    metadata = PageDates.span(shown.oldestDate, shown.newestDate, locale, language),
                    play = if (reading) PagePlay.NOT_AVAILABLE else PagePlay.AVAILABLE,
                    playLabel = shown.playLabel,
                    onPlay = { playSingles(rows, shown.artist, shown.allTarget, shuffle = false) },
                    onShuffle = { playSingles(shown.rows, shown.artist, shown.allTarget, shuffle = true) },
                    below = {
                        TextButton(onClick = { shown.allTarget.open({ onPage(it.atSingles()) }, onSearch) },
                            modifier = Modifier.heightIn(min = 48.dp)) { Text(shown.allLabel) }
                        if (reading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp).loadingLabel())
                    })
            }) {
            recentFeedLines(lines, layout, onPage)
        }
    }
}

internal fun RecentFeedRow.coverArt(): EntityCoverArt =
    imageUrl?.let { EntityCoverArt.Image(Cover(it, CoverSource.Index)) } ?: EntityCoverArt.Placeholder

internal fun LazyListScope.recentFeedLines(lines: List<LibraryLine<RecentFeedRow>>, layout: LibraryLayout,
    onPage: (Page) -> Unit, podcast: Boolean = false) {
    items(lines, key = { it.key }) { line ->
        if (layout == LibraryLayout.Rows) RecentFeedRowContent(line.entries.single(), onPage, podcast)
        else LibraryTileRow(line.entries.map { row -> { RecentFeedTile(row, onPage, podcast) } })
    }
}
