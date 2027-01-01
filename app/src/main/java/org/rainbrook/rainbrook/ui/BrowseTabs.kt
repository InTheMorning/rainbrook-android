package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.EntityArtworkInput
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.search.*
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseTabs(model: SearchModel, states: Map<BrowseTab, LazyListState>, onPage: (Page) -> Unit, onSearch: (String) -> Unit) {
    val language = stringResource(R.string.language_tag)
    val tab by model.browseTab.collectAsState()
    val tabs by model.browseTabs.collectAsState()
    val tracks by model.tracks.collectAsState()
    val releasesState = states.getValue(BrowseTab.RELEASES)
    val tracksState = states.getValue(BrowseTab.TRACKS)
    val podcastsState = states.getValue(BrowseTab.PODCASTS)
    val podcasts by model.podcasts.collectAsState()
    val recent by model.recent.collectAsState()
    val filter by model.browseFilter.collectAsState()
    val artistState = rememberSaveableStateHolder()
    Tray(tabs, tab, label = { browseTabTitle(it, language) }, onSelect = model::selectBrowse,
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp), fitLabels = true)
    val optionsView by model.optionsView.collectAsState()
    if (optionsView.state != NodeOptionsState.Known) {
        NodeOptionsStatus(optionsView.state, model::retryOptions)
        return
    }
    when (tab) {
        BrowseTab.RELEASES -> {
            NeedAtEnd(releasesState, recent.rows.lastOrNull()?.id, model::needRecentRows, model::releaseRecentRows)
            // musicindex ADR 0169 R-SINGLES-4: a node without the filters gives no options, and the kind row does not show.
            val options = recent.releaseFilters
            options.firstOrNull { it.selected }?.let { selected ->
                Tray(options.map { it.filter }, selected.filter, label = { kind -> options.first { it.filter == kind }.label },
                    onSelect = {
                        if (it != selected.filter) releasesState.requestScrollToItem(0)
                        model.selectReleases(it)
                    }, modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp), fitLabels = true)
            }
            val releasesLayout = recent.layout.libraryLayout
            val lines = remember(recent.items, recent.rows, releasesLayout) { releaseLines(recent, releasesLayout) }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val sizes = libraryCoverSizes(releasesLayout, constraints.maxWidth)
                EarlyCovers(releasesState, remember(lines, sizes) { releaseEarlyRows(recent, lines, sizes) })
                LazyColumn(state = releasesState, modifier = Modifier.fillMaxSize()) {
                    recentFeedItems(recent, onPage, model::retryRecent) { releaseItems(recent, lines, releasesLayout, onPage) }
                }
            }
        }
        BrowseTab.PODCASTS -> {
            NeedAtEnd(podcastsState, podcasts.rows.lastOrNull()?.id, model::needPodcastRows, model::releasePodcastRows)
            val layout = podcasts.layout.libraryLayout
            val lines = remember(podcasts.rows, layout) {
                libraryLines(podcasts.rows, { recentFeedKey("podcast", it.id) }, emptyList(), layout)
            }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val sizes = libraryCoverSizes(layout, constraints.maxWidth)
                EarlyCovers(podcastsState, remember(lines, sizes) { lines.earlyRows(sizes) { it.coverArt() } })
                LazyColumn(state = podcastsState, modifier = Modifier.fillMaxSize()) {
                    recentFeedItems(podcasts, onPage, model::retryPodcasts, podcast = true) {
                        recentFeedLines(lines, layout, onPage, podcast = true)
                    }
                }
            }
        }
        BrowseTab.TRACKS -> {
            NeedAtEnd(tracksState, tracks.rows.lastOrNull()?.id, model::needTrackRows, model::releaseTrackRows)
            EarlyCovers(tracksState, remember(tracks.rows) {
                tracks.rows.map { row ->
                    val edge = if (row.target is SearchListRowTarget.Episode) EPISODE_COVER_SIZE else 48.dp
                    earlyCoverRow(row.id, edge) { row.imageUrl?.let { Cover(it, CoverSource.Index) } }
                }
            })
            LazyColumn(state = tracksState, modifier = Modifier.fillMaxSize()) {
                tracks.filter.shownNote()?.let { note -> item(key = "filter") {
                    Text(note, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                items(tracks.rows, key = { it.id }) { row ->
                    BrowseTrackRow(row) { row.target.open(onPage, onSearch) }
                }
                item(key = endKey(tracks.rows.isEmpty())) { BrowseListEnd(tracks.state, model::retryTracks) }
            }
        }
        BrowseTab.ARTISTS, BrowseTab.BACKSTAGE -> artistState.SaveableStateProvider(tab.name) {
            val browser = requireNotNull(model.artistBrowser(tab))
            val view by browser.views.collectAsState()
            val shown = view
            if (shown != null) ArtistBrowseRows(browser, shown, states.getValue(tab), filter, onPage, onSearch)
            else CircularProgressIndicator(Modifier.padding(16.dp).loadingLabel())
        }
    }
}

@Composable
internal fun BrowseTrackRow(row: RecentTrackRow, onClick: () -> Unit) {
    if (row.target is SearchListRowTarget.Episode) {
        DiscoveryEpisodeRow(row.title, row.isExplicit, row.lines, notStartedEpisodeLook(),
            row.imageUrl?.let { Cover(it, CoverSource.Index) },
            LibraryItem.Track(row.feedGuid, row.trackGuid, MediumGroup.PODCAST), onClick = onClick)
    } else EntityRow(row.title, row.lines, row.imageUrl, entity = RowDotColor.TRACK,
        item = LibraryItem.Track(row.feedGuid, row.trackGuid), isExplicit = row.isExplicit, onClick = onClick)
}

@Composable
private fun ArtistBrowseRows(model: ArtistBrowseModel, view: ArtistBrowseView, state: LazyListState, filter: String, onPage: (Page) -> Unit, onSearch: (String) -> Unit) {
    val layout = view.layout.libraryLayout
    val reverse = view.sort == ListSort.Z_TO_A
    val lines = remember(view.rows, view.groups, layout) {
        browseItems(view.rows, view.groups, tiles = layout == LibraryLayout.Tiles)
    }
    val note = view.filter.shownNote()
    val earlierFailure = view.earlierState as? ListState.Failed
    val prefix = (if (note != null) 1 else 0) + (if (earlierFailure != null) 1 else 0)
    val ends by remember(state) { derivedStateOf {
        val layout = state.layoutInfo
        val first = layout.visibleItemsInfo.firstOrNull()?.index ?: 0
        val last = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
        (first <= NEAR_ITEMS) to (last >= layout.totalItemsCount - 1 - NEAR_ITEMS)
    } }
    DisposableEffect(model, ends, view.rows.firstOrNull()?.id, view.rows.lastOrNull()?.id) {
        val need = model.needRows(
            if (ends.first) ListEdge(view.rows.firstOrNull()?.id) else null,
            if (ends.second) ListEdge(view.rows.lastOrNull()?.id) else null)
        onDispose { model.releaseRows(need) }
    }
    var previousLines by remember(view.sort, layout) { mutableStateOf(lines) }
    SideEffect {
        if (lines !== previousLines) {
            previousLines = lines
            val anchor = state.layoutInfo.visibleItemsInfo.firstOrNull { visible ->
                lines.any { it is BrowseItem.Row && (it.key == visible.key || it.second?.id == visible.key) }
            }
            if (anchor != null) {
                val index = lines.indexOfFirst { it is BrowseItem.Row && (it.key == anchor.key || it.second?.id == anchor.key) }
                if (index + prefix != anchor.index) state.requestScrollToItem(index + prefix, -anchor.offset)
            }
        }
    }
    var selected by rememberSaveable(filter, view.sort) { mutableStateOf<String?>(null) }
    var settledKey by rememberSaveable(filter, view.sort) { mutableStateOf<String?>(null) }
    var jumping by rememberSaveable(filter, view.sort) { mutableStateOf(false) }
    val firstKey by remember(state) { derivedStateOf { state.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String } }
    val firstLetter = when (val first = lines.firstOrNull { it.key == firstKey }) {
        is BrowseItem.Heading -> first.letter
        is BrowseItem.Row -> first.row.heading
        null -> view.rows.firstOrNull()?.heading
    }
    // With no row on the screen, the rail keeps the requested letter.
    val requested = selected.takeIf { jumping || firstLetter == null }
    val marked = requested ?: firstLetter ?: railLetterAt(0.0, reverse)
    val value = requested ?: railLetter(selected, settledKey, firstKey, firstLetter ?: marked)
    val jump: (String) -> Unit = { selected = it; jumping = true; model.jump(it) }
    LaunchedEffect(view.jump) {
        view.jump?.let { target ->
            val index = jumpIndex(lines, target.rowId)
            if (index != null && model.takeJump(target)) {
                selected = model.requestedLetter
                state.scrollToItem(index + prefix)
                settledKey = state.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
            }
            jumping = false
        }
    }
    LaunchedEffect(view.state) {
        if (view.state is ListState.Failed || (view.state == ListState.Idle && view.rows.isEmpty())) jumping = false
    }
    Row(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val sizes = libraryCoverSizes(layout, constraints.maxWidth)
            EarlyCovers(state, remember(lines, sizes, layout) {
                lines.filterIsInstance<BrowseItem.Row>().map { row ->
                    LibraryLine(row.key, "", row.entries)
                }.earlyRows(sizes) { row ->
                    if (layout == LibraryLayout.Tiles) row.tileArtwork()
                    else row.imageUrl?.let { EntityCoverArt.Image(Cover(it, CoverSource.Index)) } ?: EntityCoverArt.Placeholder
                }
            })
            LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                note?.let { item(key = "filter") {
                    Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                earlierFailure?.let { item(key = "earlier-failure") {
                    ListFailure(it.text, model::retry)
                } }
                items(lines, key = { it.key }) { line ->
                    when (line) {
                        is BrowseItem.Heading -> Text(line.letter, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            .semantics { heading() }, color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleSmall)
                        is BrowseItem.Row -> if (layout == LibraryLayout.Tiles) LibraryTileRow(line.entries.map { row -> {
                            with(row) {
                                LibraryTile(name, this.lines, null, dot, { target.open(onPage, onSearch) },
                                    linkState = linkState, artwork = remember(row) { row.tileArtwork() },
                                    isExplicit = isExplicit)
                            }
                        } })
                        else with(line.row) {
                            EntityRow(name, this.lines, imageUrl, entity = dot, linkState = linkState,
                                isExplicit = isExplicit) { target.open(onPage, onSearch) }
                        }
                    }
                }
                item(key = endKey(view.rows.isEmpty())) {
                    BrowseListEnd(view.state, model::retry)
                }
            }
        }
        if (view.showsLetterRail) {
            LetterRail(marked, value, { selected = it; settledKey = firstKey }, jump, reverse)
        }
    }
}

private fun ArtistBrowseRow.tileArtwork(): EntityCoverArt {
    val releases = EntityArtworkInput.namedArtist(coverImageUrls).resolve()
    val own = EntityArtworkInput.publisherArtist(imageUrl, null).resolve() as? EntityCoverArt.Image
    return own?.copy(next = releases) ?: releases
}
