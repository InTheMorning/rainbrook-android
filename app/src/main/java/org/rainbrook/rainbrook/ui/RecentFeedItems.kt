package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.search.shownNote
import uniffi.musicindex_ffi.*

/** A list loads its next page when this number of items is left. */
internal const val NEAR_ITEMS = 20

/**
 * The key of the last item. `LazyColumn` follows the key of its first visible item.
 * With one key, the first rows go in above this item and the list opens at its end.
 */
internal fun endKey(empty: Boolean) = if (empty) "empty-end" else "end"

/** Asks for more rows while the end of the list is near or with [always], also after a return to the screen. */
@Composable
internal fun <N> NeedAtEnd(state: LazyListState, lastRow: String?, need: (String?) -> N, release: (N) -> Unit, always: Boolean = false) {
    val nearEnd by remember(state) { derivedStateOf {
        val layout = state.layoutInfo
        (layout.visibleItemsInfo.lastOrNull()?.index ?: 0) >= layout.totalItemsCount - 1 - NEAR_ITEMS
    } }
    DisposableEffect(state, nearEnd || always, lastRow) {
        val value = if (nearEnd || always) need(lastRow) else null
        onDispose { value?.let(release) }
    }
}

internal fun LazyListScope.recentFeedItems(
    view: RecentFeedsView,
    onPage: (Page) -> Unit,
    retry: () -> Unit,
    supported: Boolean? = true,
    emptyName: String? = null,
    podcast: Boolean = false,
    optionsFailure: NodeOptionsState.Failed? = null,
    body: LazyListScope.() -> Unit = { recentFeedRows(view.rows, onPage, if (podcast) "podcast" else "release", podcast) },
) {
    view.filter.shownNote()?.let { note -> item(key = "filter") {
        Text(note, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    } }
    // musicindex ADR 0149 R-PODSEARCH-4 item 3: after a 404 the crate gives the note in place of the rows.
    view.note?.let { note -> item(key = "note") {
        Text(note, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    } }
    body()
    item(key = endKey(view.rows.isEmpty())) {
        when {
            supported == false -> Text(stringResource(R.string.index_not_available), Modifier.padding(16.dp).politeLiveRegion())
            optionsFailure != null -> ListFailure(optionsFailure.text, retry)
            supported == null -> CircularProgressIndicator(Modifier.padding(16.dp).loadingLabel())
            emptyName != null && view.state == ListState.Idle && view.rows.isEmpty() && !view.canLoadMore ->
                Text(stringResource(R.string.no_results, emptyName), Modifier.padding(16.dp).politeLiveRegion())
            else -> BrowseListEnd(view.state, retry)
        }
    }
}

@Composable
internal fun BrowseListEnd(state: ListState, retry: () -> Unit) {
    when (state) {
        ListState.Loading -> CircularProgressIndicator(Modifier.padding(16.dp).loadingLabel())
        is ListState.Failed -> ListFailure(state.text, retry)
        else -> Unit
    }
}

@Composable
internal fun NodeOptionsStatus(state: NodeOptionsState, retry: () -> Unit) {
    when (state) {
        NodeOptionsState.Known -> Unit
        is NodeOptionsState.Failed -> ListFailure(state.text, retry)
        else -> BrowseListEnd(ListState.Loading, retry)
    }
}

@Composable
internal fun ListFailure(text: String, retry: () -> Unit) {
    Column(Modifier.padding(vertical = 16.dp)) {
        Text(text, Modifier.padding(horizontal = 16.dp).politeLiveRegion(),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = retry, modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.try_again))
        }
    }
}

internal fun recentFeedKey(prefix: String, id: String) = "$prefix:$id"

internal fun recentFeedEarlyRows(rows: List<RecentFeedRow>, podcast: Boolean = false): List<EarlyRow> {
    val prefix = if (podcast) "podcast" else "release"
    return rows.map { row ->
        earlyCoverRow(recentFeedKey(prefix, row.id)) { row.imageUrl?.let { Cover(it, CoverSource.Index) } }
    }
}

internal fun LazyListScope.recentFeedRows(rows: List<RecentFeedRow>, onPage: (Page) -> Unit,
    prefix: String = "release", podcast: Boolean = false) {
    items(rows, key = { recentFeedKey(prefix, it.id) }) { row ->
        RecentFeedRowContent(row, onPage, podcast)
    }
}

@Composable
internal fun RecentFeedRowContent(row: RecentFeedRow, onPage: (Page) -> Unit, podcast: Boolean = false) =
    RecentFeedRowContent(row.feedGuid, row.title, row.subtitle, row.subtitleIsFallback, row.imageUrl, onPage, podcast,
        row.typeWord, row.isExplicit)

@Composable
internal fun RecentFeedRowContent(feedGuid: String, title: String, subtitle: String?, subtitleIsFallback: Boolean,
    imageUrl: String?, onPage: (Page) -> Unit, podcast: Boolean = false, typeWord: String? = null, isExplicit: Boolean = false) {
    // A show opens its page and adds to the Library in the group podcast (musicindex ADR 0149 open point 4).
    // The crate gives the type word, for example "Album" or "Show" (musicindex ADR 0122 R-CLIENT-2).
    EntityRow(title, subtitle, subtitleIsFallback, imageUrl, null, typeWord, null, RowDotColor.FEED,
        isExplicit = isExplicit, item = LibraryItem.Release(feedGuid, if (podcast) MediumGroup.PODCAST else null)) {
        onPage(if (podcast) Page.Podcast(feedGuid, null, title) else Page.Release(feedGuid, title))
    }
}
