package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.search.*
import uniffi.musicindex_ffi.*

private const val LARGE_TEXT_SCALE = 1.5f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseTabs(model: SearchModel, states: Map<BrowseTab, LazyListState>, onPage: (Page) -> Unit) {
    val tab by model.browseTab.collectAsState()
    val tabs by model.browseTabs.collectAsState()
    val tracks by model.tracks.collectAsState()
    val releasesState = states.getValue(BrowseTab.Releases)
    val artistsState = states.getValue(BrowseTab.Artists)
    val tracksState = states.getValue(BrowseTab.Tracks)
    val recent by model.recent.collectAsState()
    val artists by model.artists.views.collectAsState()
    val filter by model.browseFilter.collectAsState()
    val labels: @Composable () -> Unit = {
        tabs.forEach { value ->
            Tab(selected = tab == value, onClick = { model.selectBrowse(value) },
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant, text = {
                Text(stringResource(when (value) {
                    BrowseTab.Releases -> R.string.scope_releases
                    BrowseTab.Artists -> R.string.scope_artists
                    BrowseTab.Tracks -> R.string.scope_tracks
                }))
            })
        }
    }
    // Equal widths break a label into two lines at a large text size.
    if (LocalDensity.current.fontScale >= LARGE_TEXT_SCALE) PrimaryScrollableTabRow(tabs.indexOf(tab), edgePadding = 0.dp, minTabWidth = 0.dp, tabs = labels)
    else PrimaryTabRow(tabs.indexOf(tab), tabs = labels)
    when (tab) {
        BrowseTab.Releases -> {
            NeedAtEnd(releasesState, recent.rows.size, model::needRecentRows, model::releaseRecentRows)
            LazyColumn(state = releasesState, modifier = Modifier.fillMaxSize()) {
                recentFeedItems(recent, onPage, model::retryRecent)
            }
        }
        BrowseTab.Tracks -> {
            NeedAtEnd(tracksState, tracks.rows.size, model::needTrackRows, model::releaseTrackRows)
            LazyColumn(state = tracksState, modifier = Modifier.fillMaxSize()) {
                tracks.filter.shownNote()?.let { note -> item(key = "filter") {
                    Text(note, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                items(tracks.rows, key = { it.id }) { row ->
                    EntityRow(row.title, row.subtitle, row.subtitleIsFallback, row.imageUrl,
                        RowDotColor.TRACK to false, null, row.durationSecs) { onPage(row.target.page()) }
                }
                item(key = endKey(tracks.rows.isEmpty())) { BrowseListEnd(tracks.state, model::retryTracks) }
            }
        }
        BrowseTab.Artists -> artists?.let { ArtistBrowseRows(model.artists, it, artistsState, filter, onPage) }
            ?: CircularProgressIndicator(Modifier.padding(16.dp))
    }
}

@Composable
private fun ArtistBrowseRows(model: ArtistBrowseModel, view: ArtistBrowseView, state: LazyListState, filter: String, onPage: (Page) -> Unit) {
    val items = remember(view.rows) { browseItems(view.rows) }
    val note = view.filter.shownNote()
    val earlierFailure = view.earlierState as? ListState.Failed
    val prefix = (if (note != null) 1 else 0) + (if (earlierFailure != null) 1 else 0)
    val ends by remember(state) { derivedStateOf {
        val layout = state.layoutInfo
        val first = layout.visibleItemsInfo.firstOrNull()?.index ?: 0
        val last = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
        (first <= NEAR_ITEMS) to (last >= layout.totalItemsCount - 1 - NEAR_ITEMS)
    } }
    DisposableEffect(model, ends, view.rows.size) {
        val need = model.needRows(ends.first, ends.second, view.rows.size)
        onDispose { model.releaseRows(need) }
    }
    var previousFirstRow by remember { mutableStateOf(view.rows.firstOrNull()?.id) }
    SideEffect {
        val firstRow = view.rows.firstOrNull()?.id
        if (firstRow != previousFirstRow && previousFirstRow != null && view.rows.any { it.id == previousFirstRow }) {
            val anchor = state.layoutInfo.visibleItemsInfo.firstOrNull()
            val index = anchorIndex(items, anchor?.key as? String)
            // After a large earlier page, the lazy list's key map can have no entry for this key.
            if (anchor != null && index != null && index + prefix != anchor.index) {
                state.requestScrollToItem(index + prefix, state.firstVisibleItemScrollOffset)
            }
        }
        previousFirstRow = firstRow
    }
    var selected by rememberSaveable(filter, view.sort) { mutableStateOf<String?>(null) }
    var settledKey by rememberSaveable(filter, view.sort) { mutableStateOf<String?>(null) }
    var jumping by rememberSaveable(filter, view.sort) { mutableStateOf(false) }
    val firstKey by remember(state) { derivedStateOf { state.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String } }
    val firstItem = items.firstOrNull { it.key == firstKey }
    val firstLetter = when (firstItem) {
        is BrowseItem.Heading -> firstItem.letter
        is BrowseItem.Row -> firstItem.row.heading
        null -> view.rows.firstOrNull()?.heading
    }
    val letter = if (jumping) selected ?: firstLetter ?: "#" else railLetter(selected, settledKey, firstKey, firstLetter)
    val jump: (String) -> Unit = { selected = it; jumping = true; model.jump(it) }
    LaunchedEffect(view.jump) {
        view.jump?.let { target ->
            val index = jumpIndex(items, target.rowId)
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
        LazyColumn(state = state, modifier = Modifier.weight(1f).fillMaxHeight()) {
            note?.let { item(key = "filter") {
                Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } }
            earlierFailure?.let { item(key = "earlier-failure") {
                Column(Modifier.padding(16.dp)) {
                    Text(it.text, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = model::retry) { Text(stringResource(R.string.try_again)) }
                }
            } }
            items(items, key = { it.key }) { item ->
                when (item) {
                    is BrowseItem.Heading -> Text(item.letter, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { heading() }, color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleSmall)
                    is BrowseItem.Row -> with(item.row) {
                        EntityRow(name, subtitle, false, imageUrl, dot to hollow, null, null) { onPage(target.page()) }
                    }
                }
            }
            item(key = endKey(view.rows.isEmpty())) {
                BrowseListEnd(view.state, model::retry)
            }
        }
        if (showLetterRail(view.sort, view.rows.isNotEmpty(), jumping)) {
            LetterRail(letter, { selected = it; settledKey = firstKey }, jump)
        }
    }
}
