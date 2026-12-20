package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.EntityArtworkInput
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.ArtistNamePageModel
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.page.PageMenu
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.page.inShuffleOrder
import uniffi.musicindex_ffi.*

/**
 * The artist page (musicindex ADR 0142): a circular image, the name, "Artist · N releases", Shuffle, Play and Follow,
 * then the releases. Play and Shuffle load each page of the list and use the tracks of all releases, newest release
 * first.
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
) {
    val view by model.views.collectAsState()
    val supported by model.supported.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    val canPlay = view.rows.isNotEmpty() && !reading
    val actions = pageActions(PageKind.ARTIST, view.rows.isNotEmpty(), false, view.rows.size.toUInt())
    // The node gives no release count. The page knows the count only after the last page of the list.
    val count = view.rows.size.toLong().takeIf { !view.hasMore && view.state == ListState.Idle }
    val metadata = PageDates.metadataText(artistMetadataLine(count))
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
    NeedAtEnd(listState, view.rows.lastOrNull()?.id, model::needRows, model::releaseRows)
    PageScaffold(page.name, null, onBack,
        menu = if (menu.isEmpty()) null else { close ->
            PageMenuItems(menu, close, { place -> withItems { onUpNext(it, place) } }, {})
        },
        header = { titlePlaced ->
            PageHeaderContent(titlePlaced,
                artwork = { PageHeaderArtwork(artwork, EntityColors.color(RowDotColor.ARTIST, isSystemInDarkTheme()), circle = true) },
                title = page.name,
                metadata = metadata,
                play = if (canPlay) actions.play else PagePlay.NOT_AVAILABLE,
                onPlay = { withItems { onPlay(PageQueue(it, 0, CoverSource.Index, page.name)) } },
                onShuffle = { withItems { onPlay(PageQueue(it.inShuffleOrder(Random.nextLong()), 0, CoverSource.Index, page.name)) } },
                right = { FollowCircleButton(Follow(FollowKind.ARTIST_NAME, page.key, page.name), library) },
                below = { if (reading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp).loadingLabel()) })
        }, list = listState) {
        recentFeedItems(view, onPage, model::retry, supported, page.name, heading = true)
    }
}
