package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.EntityArtworkInput
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.ArtistNamePageModel
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.page.PageMenu
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.page.PageQueueAction
import org.rainbrook.rainbrook.page.inShuffleOrder
import org.rainbrook.rainbrook.page.isPlayable
import org.rainbrook.rainbrook.page.pageQueueAction
import org.rainbrook.rainbrook.search.shownNote
import uniffi.musicindex_ffi.playBlock
import uniffi.musicindex_ffi.*

/**
 * The artist page (musicindex ADR 0166): a circular image, the name, "Artist · N releases", Shuffle, Play and Follow,
 * then the section "Live" (Rainbrook ADR 0058 item 34) and the sections "Albums and EPs" and "Singles" (musicindex ADR
 * 0169 R-SINGLES-5). Play and Shuffle load each page
 * of the list and use the tracks of all releases, newest release first.
 */
@Composable
fun ArtistNameScreen(
    page: Page.ArtistName,
    model: ArtistNamePageModel,
    onBack: () -> Unit,
    onPage: (Page) -> Unit,
    library: LibraryContent,
    onPlay: (PageQueue) -> Unit,
    onUpNext: (List<FeedPageItem>, UpNextPlace) -> Unit,
    playItems: suspend (List<RecentFeedRow>) -> List<FeedPageItem>,
    liveTab: Flow<LiveTabView>,
    onLivePlay: (LiveTabRow) -> Unit,
) {
    val view by model.views.collectAsState()
    val supported by model.supported.collectAsState()
    val optionsFailure = model.optionsView?.collectAsState()?.value?.state as? NodeOptionsState.Failed
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    val canPlay = view.rows.isNotEmpty()
    val rowModel = LocalLibraryRows.current
    val complete = !view.hasMore && view.state == ListState.Idle
    val downloads = artistPageDownloads(library, view.rows.map { it.feedGuid }, complete)
    val actions = pageActions(PageKind.ARTIST, MediumGroup.MUSIC, canPlay, false, false, downloads.trackCount, complete, downloads.states, library = null, privateFeed = false, language = stringResource(R.string.language_tag))
    // The node gives no release count. The page knows the count only after the last page of the list.
    val count = view.rows.size.toLong().takeIf { complete }
    val language = stringResource(R.string.language_tag)
    val metadata = PageDates.metadataText(artistMetadataLine(count, language), labelLocale(), language)
    val artwork = remember(view.rows) {
        EntityArtworkInput.namedArtist(view.rows.map { it.imageUrl }).resolve()
    }
    fun withItems(use: (List<FeedPageItem>) -> Unit) {
        if (reading) return
        reading = true
        scope.launch {
            try { playItems(model.allRows()).takeIf { it.isNotEmpty() }?.let(use) } finally { reading = false }
        }
    }
    val menu = PageMenu.shown(actions.menu)
    val follow = Follow(FollowKind.ARTIST_NAME, page.key, page.name)
    val liveRows by remember(library, follow, liveTab) { library.liveRows(follow, liveTab) }.collectAsState(emptyList())
    val beforeSections = 1 + listOfNotNull(view.filter.shownNote(), view.note).size + liveRows.sectionSize()
    val scrollSection = sectionScroll(listState, view.sections, beforeSections)
    val waiting = rememberSinglesScroll(page.singles, listState, view.sections,
        before = beforeSections,
        loading = (supported == null && optionsFailure == null) || (supported == true && !complete && view.state !is ListState.Failed))
    NeedAtEnd(listState, view.rows.lastOrNull()?.id, model::needRows, model::releaseRows, always = waiting)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sizes = libraryCoverSizes(LibraryLayout.Tiles, constraints.maxWidth)
        val rowKey: (RecentFeedRow) -> String = { recentFeedKey("release", it.id) }
        PageScaffold(page.name, null, onBack,
            menu = if (menu.isEmpty()) null else { close ->
                PageMenuItems(menu, close, { place -> withItems { onUpNext(it, place) } }, {},
                    onDownload = rowModel?.let { rows ->
                        {
                            withItems { items ->
                                rows.downloadTracks(items, null)
                            }
                        }
                    },
                    report = ReportSubject(ReportKind.ARTIST, page.name, null, null),
                    downloadWord = actions.downloadWord, removeDownloadsWord = actions.removeDownloadsWord,
                    onRemoveDownloads = {
                        library.removePageDownloads(downloads.trackGuids, page.name, all = downloads.trackCount != 1u)
                    })
            },
            header = { titlePlaced ->
                PageHeaderContent(titlePlaced,
                    artwork = { PageHeaderArtwork(artwork, EntityColors.color(RowDotColor.ARTIST, isSystemInDarkTheme()), circle = true) },
                    title = page.name,
                    metadata = metadata,
                    play = if (reading) PagePlay.NOT_AVAILABLE else actions.play,
                    onPlay = { action -> withItems { onPlay(PageQueue(it, 0, CoverSource.Index, page.name, action.pageQueueAction())) } },
                    onShuffle = { withItems { items ->
                        val shuffled = items.filter(FeedPageItem::isPlayable).inShuffleOrder(Random.nextLong())
                        onPlay(PageQueue(shuffled, 0, CoverSource.Index, page.name, PageQueueAction.PLAY))
                    } },
                    right = { FollowCircleButton(follow, library) },
                    below = { if (reading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp).loadingLabel()) })
            }, list = listState, earlyRows = remember(view.rows, view.sections, liveRows, sizes) {
                artistLiveEarlyRows(liveRows) + view.sections.sectionEarlyRows(view.rows, rowKey, sizes) {
                    it.imageUrl?.let { url -> Cover(url, CoverSource.Index) }
                }
            }) {
            recentFeedItems(view, onPage, model::retry, supported, page.name, optionsFailure = optionsFailure) {
                artistLiveSection(liveRows, onLivePlay, onPage)
                releaseSections(view.sections, view.rows, rowKey, scrollSection, tile = { RecentFeedTile(it, onPage) }) {
                    RecentFeedRowContent(it, onPage)
                }
            }
        }
    }
}

internal data class ArtistPageDownloads(val trackGuids: List<String>, val states: PageDownloads) {
    val trackCount get() = trackGuids.size.toUInt()
}

@Composable
internal fun artistPageDownloads(
    library: LibraryContent, feedGuids: List<String>, complete: Boolean,
): ArtistPageDownloads {
    val view by library.views.collectAsState()
    library.downloads?.revision?.collectAsState()?.value
    val releases = feedGuids.mapNotNull { guid -> view.releases.find { it.feedGuid == guid } }
    val tracks = artistPageTracks(view, feedGuids)
    val showExplicit by library.showExplicit.collectAsState()
    val hasAllTracks = complete && releases.size == feedGuids.size &&
        releases.all { it.trackCount == it.tracks.size.toLong() }
    return ArtistPageDownloads(tracks.map { it.trackGuid }, library.pageDownloads(tracks.map { item ->
        LibraryItem.Track(item.feedGuid, item.trackGuid, item.group) to playBlock(item.isExplicit, showExplicit)
    }, hasAllTracks))
}

internal fun artistPageTracks(view: LibraryView, feedGuids: List<String>): List<uniffi.musicindex_ffi.LibraryTrack> {
    val listed = feedGuids.toSet()
    return view.allTracks.filter { it.feedGuid in listed }
}
