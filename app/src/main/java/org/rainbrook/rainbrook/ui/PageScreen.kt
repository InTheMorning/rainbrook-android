package org.rainbrook.rainbrook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.page.PageMenu
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.page.inShuffleOrder
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScreen(page: Page, onBack: () -> Unit, library: LibraryContent) {
    if (page == Page.AddPrivateFeed) { AddPrivateFeedScreen(library, onBack); return }
    if (page == Page.NewPlaylist) { NewPlaylistScreen(library, onBack); return }
    val title = when (page) {
        Page.AddPrivateFeed -> stringResource(R.string.add_private_feed)
        Page.NewPlaylist -> stringResource(R.string.new_playlist)
        is Page.PersonalPlaylist -> page.name
        is Page.PrivateRelease -> page.title
        is Page.Release -> page.title
        is Page.Playlist -> page.title
        is Page.Curator -> page.name
        is Page.ArtistPublisher -> page.name
        is Page.StationEditor, is Page.ArtistName, is Page.Root, Page.SavedFilter, Page.Diagnostics, Page.Playback, Page.PlaybackLog -> error("This page has its own screen")
    }
    val follow = when (page) {
        is Page.Curator -> Follow(FollowKind.CURATOR, page.feedGuid, page.name)
        is Page.ArtistPublisher -> Follow(FollowKind.ARTIST_PUBLISHER, page.feedGuid, page.name)
        else -> null
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(title) }, navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
            }
        })
        if (follow != null) {
            FollowButton(follow, library)
        }

    }
}

@Composable
fun FollowButton(follow: Follow, library: LibraryContent) {
    val selected by remember(library, follow) { library.isFollowed(follow) }.collectAsState(false)
    val label = stringResource(if (selected) R.string.following else R.string.follow)
    Button(onClick = { if (selected) library.unfollow(follow) else library.follow(follow) },
        modifier = Modifier.padding(16.dp).semantics { contentDescription = label; stateDescription = follow.name }) {
        Icon(painterResource(if (selected) R.drawable.check_default else R.drawable.add_default), null)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPrivateFeedScreen(library: LibraryContent, onBack: () -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var operation by remember { mutableStateOf<Job?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val back = { operation?.cancel(); onBack() }
    BackHandler(onBack = back)
    DisposableEffect(Unit) { onDispose { operation?.cancel() } }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.add_private_feed)) }, navigationIcon = {
            IconButton(onClick = back) { Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back)) }
        })
        OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.feed_url)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            readOnly = operation != null, singleLine = true, modifier = Modifier.fillMaxWidth().padding(16.dp))
        Button(enabled = url.trim().isNotEmpty() && operation == null, modifier = Modifier.padding(horizontal = 16.dp), onClick = {
            operation = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val error = library.addPrivateFeed(url)
                    if (error == null) onBack() else failure = privateFeedErrorText(error)
                } catch (error: CancellationException) { throw error
                } catch (_: IOException) { failure = privateFeedErrorText(PrivateFeedFetchError.NETWORK)
                } catch (_: LibraryBindingException) { failure = privateFeedErrorText(PrivateFeedFetchError.UNREADABLE)
                } finally { operation = null }
            }
            operation?.start()
        }) {
            val addLabel = stringResource(R.string.live_add)
            if (operation != null) CircularProgressIndicator(Modifier.size(20.dp).semantics { contentDescription = addLabel }, strokeWidth = 2.dp)
            else Text(stringResource(R.string.live_add))
        }
    }
    failure?.let { text ->
        AlertDialog(onDismissRequest = { failure = null }, title = { Text(privateFeedAlertTitle()) },
            text = { Text(text) }, confirmButton = {
                TextButton(onClick = { failure = null }) { Text(stringResource(android.R.string.ok)) }
            })
    }
}

@Composable
fun PrivateReleaseScreen(page: Page.PrivateRelease, library: LibraryContent, onBack: () -> Unit,
    onPlay: (PageQueue) -> Unit, onUpNext: (List<FeedPageItem>, UpNextPlace) -> Unit) {
    val view by library.views.collectAsState()
    val rowModel = LocalLibraryRows.current
    val release = view.releases.find { it.feedGuid == page.feedGuid }
    val tracks = release?.tracks.orEmpty()
    val items = tracks.map {
        FeedPageItem(it.feedGuid, it.trackGuid, it.title, it.artist, it.artworkUrl, it.audioUrl, it.durationSeconds)
    }
    val title = release?.title ?: page.title
    fun play(index: Int) = onPlay(PageQueue(items, index, CoverSource.PrivateFeed, title))
    val actions = pageActions(PageKind.RELEASE, tracks.isNotEmpty(), false)
    val menu = PageMenu.shown(actions.menu)
    val placeholder = EntityColors.color(RowDotColor.FEED, androidx.compose.foundation.isSystemInDarkTheme())
    val cover = release?.artworkUrl?.let { org.rainbrook.rainbrook.cover.Cover(it, CoverSource.PrivateFeed) }
    PageScaffold(title, cover, onBack,
        menu = if (menu.isEmpty()) null else { close ->
            PageMenuItems(menu, close, { place -> onUpNext(items, place) }, { library.playlistSelection.value = tracks },
                onDownload = rowModel?.let { { it.download(org.rainbrook.rainbrook.library.LibraryItem.Release(page.feedGuid)) } })
        },
        header = { titlePlaced ->
            PageHeaderContent(titlePlaced,
                artwork = { PageHeaderArtwork(cover, placeholder) },
                title = title,
                credit = release?.artist?.takeIf { it.isNotBlank() },
                metadata = releaseMetadataLine(release?.typeWord?.takeIf { it.isNotBlank() }, release?.releaseDate)
                    ?.let { PageDates.metadataText(it) },
                play = actions.play,
                onPlay = { play(0) },
                onShuffle = { onPlay(PageQueue(items.inShuffleOrder(Random.nextLong()), 0, CoverSource.PrivateFeed, title)) },
                right = if (release != null) { {
                    ReleaseStateButton(true, false, {}, { library.removeRelease(release.feedGuid) },
                        org.rainbrook.rainbrook.library.LibraryItem.Release(release.feedGuid), library)
                } } else null)
        }) {
        // musicindex ADR 0141 R-TRACKROW-4: this page shows the tracks of one release.
        val columnText = numberColumnText(1..tracks.size) ?: "00"
        itemsIndexed(tracks, key = { _, track -> track.trackGuid }) { index, track ->
            val item = org.rainbrook.rainbrook.library.LibraryItem.Track(track.feedGuid, track.trackGuid)
            ReleaseTrackRow(TrackRowText.release(index + 1, track.title, track.durationSeconds), columnText,
                playsNow(track.feedGuid, track.trackGuid),
                { edge -> TrackArtwork(track.artworkUrl?.let { org.rainbrook.rainbrook.cover.Cover(it, CoverSource.PrivateFeed) },
                    org.rainbrook.rainbrook.cover.CoverUse.Page, size = edge, shape = MaterialTheme.shapes.small) { MarkPlaceholder(placeholder) } },
                item, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onSurfaceVariant,
                more = { LibraryItemMore(item) { play(index) } }) { play(index) }
        }
        // musicindex ADR 0142 R-PAGEHEADER-4: the date, the count and the total time under the last row.
        if (tracks.isNotEmpty()) pageFooter(release?.releaseDate?.let { PageDates.date(it) },
            pageTotalText(tracks.map { it.durationSeconds }))
    }
}
