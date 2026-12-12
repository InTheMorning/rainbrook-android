package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.cover.*
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.page.PageScreenState
import org.rainbrook.rainbrook.search.page
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedPageScreen(state: PageScreenState, onBack: () -> Unit, onRetry: () -> Unit,
    onOpen: (Page) -> Unit, onPlay: (PageQueue) -> Unit, library: LibraryContent, feedGuid: String?,
    onUpNext: (List<FeedPageItem>, UpNextPlace) -> Unit,
    onPlaylist: (List<FeedPageItem>, FeedPageView?) -> Unit) {
    val containsFeed by remember(library, feedGuid) { library.containsFeed(feedGuid.orEmpty()) }.collectAsState(false)
    val rowModel = LocalLibraryRows.current
    val playlistFailed = rowModel?.playlistFailure?.collectAsState()?.value == true
    val playlistLoading = rowModel?.playlistLoading?.collectAsState()?.value == true
    val dark = isSystemInDarkTheme()
    val background = SuiteColors.value("background", dark)
    val muted = SuiteColors.value("text-muted", dark)
    val entity = EntityColors.color(if (state.header?.kind == PageKind.PUBLIC_PLAYLIST)
        RowDotColor.PLAYLIST else RowDotColor.FEED, dark)
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 } }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize().background(background), state = list) {
        item {
            Box {
                HeaderGlow(state.header?.imageUrl?.let { Cover(it, state.coverSource) }, dark, Modifier.matchParentSize())
                Column {
                    TopAppBar(title = {}, navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
                        }
                    }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent))
                    state.header?.let { header ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            PageArtwork(header.imageUrl?.let { Cover(it, state.coverSource) }, 160, entity)
                            header.typeWord?.let { word ->
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(EntityColors.dotSize.dp).background(entity, CircleShape))
                                    Text(word, style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold, color = SuiteColors.value("text", dark))
                                }
                            }
                            Text(header.title, Modifier.padding(horizontal = 16.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center, color = SuiteColors.value("text", dark))
                            header.subtitle?.let { subtitle ->
                                val link = subtitle.link
                                Text(subtitle.text,
                                    modifier = Modifier.padding(horizontal = 16.dp).then(if (link != null)
                                        Modifier.heightIn(min = 48.dp).clickable { onOpen(link.page()) }
                                            .wrapContentHeight(Alignment.CenterVertically) else Modifier),
                                    color = muted, textAlign = TextAlign.Center,
                                    textDecoration = if (link != null) TextDecoration.Underline else null)
                            }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically) {
                                state.actions.forEach { action ->
                                    when (action) {
                                        PageAction.PLAY -> Button(onClick = { onPlay(state.queueFromStart()) },
                                            enabled = state.canPlay, modifier = Modifier.heightIn(min = 48.dp)) {
                                            Icon(painterResource(R.drawable.play_arrow_fill1), null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(stringResource(R.string.action_play))
                                        }
                                        PageAction.LIBRARY -> if (feedGuid != null) {
                                            LibraryHeaderAction(containsFeed, state.canAddRelease,
                                                { state.source?.let { library.add(LibraryAddTarget.ReleaseFeed(feedGuid), it) } },
                                                { library.removeRelease(feedGuid) }, dark)
                                        }
                                        PageAction.SUPPORT_LINKS -> SupportLinks(header.fundingLinks, dark)
                                        else -> Unit
                                    }
                                }
                                UpNextMoreMenu(state.queue().isNotEmpty(), {
                                    onPlaylist(state.queue(), state.source)
                                }) { place -> onUpNext(state.queue(), place) }
                            }
                        }
                    }
                }
            }
        }
        if (playlistFailed) item { Text(stringResource(R.string.index_not_available), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        if (playlistLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (state.state == ListState.Loading && state.rows.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            } }
        }
        (state.state as? ListState.Failed)?.let { failed ->
            item { Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(failed.text, color = muted, textAlign = TextAlign.Center)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
            } }
        }
        itemsIndexed(state.rows, key = { _, row -> row.id.toString() }) { index, row ->
            val unavailable = row.item == null && !row.pending
            val secondary = if (unavailable) muted.copy(alpha = .6f) else muted
            val wraps = wrapsRowText()
            val lines = if (wraps) Int.MAX_VALUE else 1
            val duration: @Composable () -> Unit = {
                if (state.showsLoading(row)) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else row.durationSecs?.let { RowDuration(it, MaterialTheme.typography.bodySmall, secondary) }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .clickable(enabled = row.item != null) { state.queueFrom(row)?.let(onPlay) }
                .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text((index + 1).toString(), style = MaterialTheme.typography.bodySmall, color = muted)
                PageArtwork(row.imageUrl?.let { Cover(it, state.coverSource) }, 44, entity)
                Column(Modifier.weight(1f)) {
                    Text(row.title, style = MaterialTheme.typography.bodyLarge,
                        color = if (unavailable || row.titleIsFallback) secondary else SuiteColors.value("text", dark),
                        maxLines = lines, overflow = TextOverflow.Ellipsis)
                    row.artist?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                        color = secondary, maxLines = lines, overflow = TextOverflow.Ellipsis) }
                    if (wraps) duration()
                }
                if (!wraps) duration()
                row.item?.let { track ->
                    val containsTrack by remember(library, track.trackGuid) { library.containsTrack(track.trackGuid) }.collectAsState(false)
                    LibraryTrackMenu(containsTrack, state.canAddTrack, feedGuid != null,
                        { place -> onUpNext(listOf(track), place) },
                        { state.source?.let { library.add(LibraryAddTarget.Track(track.feedGuid, track.trackGuid), it) } },
                        { library.removeTrack(track.trackGuid) }, {
                            onPlaylist(listOf(track), state.source)
                        })
                }
            }
        }
    }
    // The status bar shows over the page background when the header is not at the top.
    if (scrolled) Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(background))
    }
}

@Composable
private fun PageArtwork(cover: Cover?, edge: Int, entity: Color) {
    TrackArtwork(cover, CoverUse.Page, size = edge.dp, shape = RoundedCornerShape((edge * .06f).dp)) {
        MarkPlaceholder(entity)
    }
}

@Composable
private fun SupportLinks(links: List<RelaySupportLink>, dark: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    Box {
        TintedButton({ expanded = true }, dark, plate = true) {
            Icon(painterResource(R.drawable.link_default), null)
            Text(stringResource(R.string.support_links))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            links.forEach { link ->
                DropdownMenuItem(text = { Text(link.shownText) }, onClick = {
                    expanded = false
                    uriHandler.openUri(link.url)
                })
            }
        }
    }
}

@Composable
private fun HeaderGlow(cover: Cover?, dark: Boolean, modifier: Modifier) {
    val background = SuiteColors.value("background", dark)
    // The glow has the height of the header and stays in it. The veil ends at the page background.
    BoxWithConstraints(modifier.clipToBounds()) {
        if (cover != null && Build.VERSION.SDK_INT >= 31) {
            TrackArtwork(cover, CoverUse.Page, side = 192, size = 700.dp, shape = RoundedCornerShape(0.dp), placeholder = {},
                modifier = Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                    .requiredSize(maxWidth + 160.dp, 700.dp)
                    .offset(x = (-80).dp, y = (-200).dp).blur(PageGlow.blur.dp).alpha(PageGlow.safeOpacity(dark)),
                colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(PageGlow.saturation) }))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to background.copy(alpha = PageGlow.veilTop(dark)),
            PageGlow.midStop to background.copy(alpha = PageGlow.veilMid(dark)),
            1f to background)))
    }
}


@Composable
private fun LibraryHeaderAction(contains: Boolean, canAdd: Boolean, add: () -> Unit, remove: () -> Unit, dark: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        if (contains) TintedButton({ expanded = true }, dark, plate = true) {
            Icon(painterResource(R.drawable.check_default), null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.library_in))
        } else Button(onClick = add, enabled = canAdd) {
            Icon(painterResource(R.drawable.add_default), null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.library_add))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.library_remove)) },
                onClick = { expanded = false; remove() })
        }
    }
}

@Composable
private fun LibraryTrackMenu(contains: Boolean, canAdd: Boolean, showsLibrary: Boolean,
    upNext: (UpNextPlace) -> Unit, add: () -> Unit, remove: () -> Unit, playlist: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            UpNextMenuItems(true) { expanded = false; upNext(it) }
            DropdownMenuItem(text = { Text(stringResource(R.string.add_to_playlist)) }, onClick = { expanded = false; playlist() })
            if (showsLibrary) DropdownMenuItem(text = { Text(stringResource(if (contains) R.string.library_remove else R.string.library_add)) },
                enabled = contains || canAdd,
                onClick = { expanded = false; if (contains) remove() else add() })
        }
    }
}

@Composable
private fun UpNextMoreMenu(enabled: Boolean, playlist: () -> Unit, onUpNext: (UpNextPlace) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            UpNextMenuItems(enabled) { expanded = false; onUpNext(it) }
            DropdownMenuItem(text = { Text(stringResource(R.string.add_to_playlist)) }, enabled = enabled,
                onClick = { expanded = false; playlist() })
        }
    }
}

@Composable
internal fun UpNextMenuItems(enabled: Boolean, onUpNext: (UpNextPlace) -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(R.string.play_next)) }, enabled = enabled,
        onClick = { onUpNext(UpNextPlace.NEXT) })
    DropdownMenuItem(text = { Text(stringResource(R.string.add_to_queue)) }, enabled = enabled,
        onClick = { onUpNext(UpNextPlace.END) })
}
