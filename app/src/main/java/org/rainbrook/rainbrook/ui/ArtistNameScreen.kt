package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.ArtistNamePageModel
import uniffi.musicindex_ffi.*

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
    val listState = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(page.name) }, navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
            }
        })
        NeedAtEnd(listState, view.rows.lastOrNull()?.id, model::needRows, model::releaseRows)
        LazyColumn(Modifier.weight(1f), listState) {
            item(key = "follow") { FollowButton(Follow(FollowKind.ARTIST_NAME, page.key, page.name), library) }
            recentFeedItems(view, onPage, model::retry, supported, page.name, heading = true)
        }
    }
}
