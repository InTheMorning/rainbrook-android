package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.ArtistNamePageModel
import org.rainbrook.rainbrook.search.shownNote
import uniffi.musicindex_ffi.*

@Composable
private fun NeedArtistRows(model: ArtistNamePageModel, shown: Int) {
    DisposableEffect(model, shown) {
        val need = model.needRows(shown)
        onDispose { model.releaseRows(need) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistNameScreen(
    page: Page.ArtistName,
    model: ArtistNamePageModel,
    onBack: () -> Unit,
    onPage: (Page) -> Unit,
    library: LibraryContent,
) {
    val view by model.views.collectAsState()
    val supported by model.supported.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(page.name) }, navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
            }
        })
        LazyColumn(Modifier.weight(1f)) {
            item(key = "follow") { FollowButton(Follow(FollowKind.ARTIST_NAME, page.key, page.name), library) }
            view.filter.shownNote()?.let { note -> item(key = "filter") {
                Text(note, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } }
            item(key = "heading") {
                Text(stringResource(R.string.scope_releases), Modifier.padding(16.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium)
            }
            itemsIndexed(view.rows, key = { _, row -> "release:${row.id}" }) { index, row ->
                EntityRow(row.title, row.subtitle, row.subtitleIsFallback, row.imageUrl, null, null, null) {
                    onPage(Page.Release(row.feedGuid, row.title))
                }
                if (index == view.rows.lastIndex) NeedArtistRows(model, view.rows.size)
            }
            if (supported == true && view.rows.isEmpty() && view.canLoadMore) {
                item(key = "more") { NeedArtistRows(model, 0) }
            }
            item(key = "end") {
                when {
                    supported == false -> Text(stringResource(R.string.index_not_available), Modifier.padding(16.dp))
                    supported == null || view.state == ListState.Loading -> CircularProgressIndicator(Modifier.padding(16.dp))
                    view.state is ListState.Failed -> Column(Modifier.padding(16.dp)) {
                        Text((view.state as ListState.Failed).text, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = model::retry) { Text(stringResource(R.string.try_again)) }
                    }
                    view.state == ListState.Idle && view.rows.isEmpty() && !view.canLoadMore ->
                        Text(stringResource(R.string.no_results, page.name), Modifier.padding(16.dp))
                }
            }
        }
    }
}
