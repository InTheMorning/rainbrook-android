package org.rainbrook.rainbrook.ui

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.Flow
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
import org.rainbrook.rainbrook.boost.BoostSettingsModel
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.cover.EntityArtworkInput
import org.rainbrook.rainbrook.library.isSavedShow
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.library.defaultListSelections
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.page.PageMenu
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.page.PageQueueAction
import org.rainbrook.rainbrook.page.inShuffleOrder
import org.rainbrook.rainbrook.page.isPlayable
import org.rainbrook.rainbrook.page.pageQueueAction
import org.rainbrook.rainbrook.page.playItem
import org.rainbrook.rainbrook.page.rowOrder
import org.rainbrook.rainbrook.search.open
import uniffi.musicindex_ffi.*

@Composable
fun PageScreen(page: Page, onBack: () -> Unit, library: LibraryContent) {
    if (page == Page.AddPrivateFeed) { AddPrivateFeedScreen(library, onBack); return }
    if (page == Page.NewPlaylist) { NewPlaylistScreen(library, onBack); return }
    error("This page has its own screen")
}

@Composable
private fun AddPrivateFeedScreen(library: LibraryContent, onBack: () -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var operation by remember { mutableStateOf<Job?>(null) }
    var failure by rememberSaveable { mutableStateOf<PrivateFeedFetchError?>(null) }
    val scope = rememberCoroutineScope()
    val back = { operation?.cancel(); onBack() }
    BackHandler(onBack = back)
    DisposableEffect(Unit) { onDispose { operation?.cancel() } }
    Column(Modifier.fillMaxSize()) {
        PageBar(stringResource(R.string.add_private_feed), back)
        OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.feed_url)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            readOnly = operation != null, singleLine = true, modifier = Modifier.fillMaxWidth().padding(16.dp))
        val loadingLabel = stringResource(R.string.loading_state)
        Button(enabled = url.trim().isNotEmpty() && operation == null,
            modifier = Modifier.padding(horizontal = 16.dp).semantics { if (operation != null) stateDescription = loadingLabel },
            onClick = {
            operation = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val error = library.addPrivateFeed(url)
                    if (error == null) onBack() else failure = error
                } catch (error: CancellationException) { throw error
                } catch (_: IOException) { failure = PrivateFeedFetchError.NETWORK
                } catch (_: LibraryBindingException) { failure = PrivateFeedFetchError.UNREADABLE
                } finally { operation = null }
            }
            operation?.start()
        }) {
            val addLabel = stringResource(R.string.live_add)
            if (operation != null) CircularProgressIndicator(Modifier.size(20.dp).semantics { contentDescription = addLabel }, strokeWidth = 2.dp)
            else Text(stringResource(R.string.live_add))
        }
    }
    failure?.let { error ->
        AlertDialog(onDismissRequest = { failure = null }, title = { Text(privateFeedAlertTitle(stringResource(R.string.language_tag))) },
            text = { Text(privateFeedErrorText(error, stringResource(R.string.language_tag))) }, confirmButton = {
                TextButton(onClick = { failure = null }) { Text(stringResource(android.R.string.ok)) }
            })
    }
}

internal fun privateReleaseTracks(view: LibraryView, feedGuid: String): List<LibraryTrack> =
    view.allTracks.filter { it.feedGuid == feedGuid }

@Composable
fun PrivateReleaseScreen(page: Page.PrivateRelease, library: LibraryContent, onBack: () -> Unit,
    onPlay: (PageQueue) -> Unit, onUpNext: (List<FeedPageItem>, UpNextPlace) -> Unit) {
    val language = stringResource(R.string.language_tag)
    val view by library.views.collectAsState()
    val newTracks = view.lists.new.trackGuids()
    val release = view.releases.find { it.feedGuid == page.feedGuid }
    val tracks = privateReleaseTracks(view, page.feedGuid)
    ClosePageAfterRemoval(page.feedGuid, release != null, library, onBack)
    val locale = labelLocale()
    val items = tracks.map(LibraryTrack::playItem)
    val title = release?.title ?: page.title
    fun play(index: Int, action: PageQueueAction = PageQueueAction.TRACK) =
        onPlay(PageQueue(items, index, CoverSource.PrivateFeed, title, action))
    library.downloads?.revision?.collectAsState()?.value
    val showExplicit by library.showExplicit.collectAsState()
    val downloads = library.pageDownloads(tracks.map {
        LibraryItem.Track(it.feedGuid, it.trackGuid, it.group) to playBlock(it.isExplicit, showExplicit)
    },
        complete = tracks.isNotEmpty())
    val trackCount = tracks.size.toUInt()
    val facts = PageLibrary(inLibrary = release != null, canAdd = false)
    val trackGuids = tracks.map { it.trackGuid }
    val onRemove = { library.removeRelease(page.feedGuid) }
    val onRemoveDownloads = { library.removePageDownloads(trackGuids, title, all = trackCount != 1u) }
    val group = release?.group ?: tracks.firstOrNull()?.group ?: MediumGroup.MUSIC
    val actions = pageActions(PageKind.RELEASE, group, downloads.states.any { it.playBlock == null }, false, false, trackCount, true, downloads, library = facts, privateFeed = true, language = language)
    val menu = PageMenu.shown(actions.menu)
    val placeholder = EntityColors.color(RowDotColor.FEED, androidx.compose.foundation.isSystemInDarkTheme())
    val cover = (release?.artworkUrl ?: tracks.firstOrNull()?.artworkUrl)?.let { Cover(it, CoverSource.PrivateFeed) }
    val selection = rememberPageSelection(page.feedGuid)
    var reversed by rememberSaveable(page.feedGuid) { mutableStateOf(false) }
    val selectable = tracks.filter { playBlock(it.isExplicit, showExplicit) == null }.map { it.trackGuid }.toSet()
    KeepSelection(selection, selectable.takeIf { release != null })
    val selected = tracks.filter { it.trackGuid in selection.value.selected }
    PageScaffold(title, cover, pageSelectionBack(selection, onBack),
        selectionAction = if (selection.value.isActive) { { PageSelectAll(selection, selectable) } } else null,
        bottomBar = if (selection.value.isActive) { { PageSelectionBar(selection, library,
            listOf(LibraryAddTarget.Tracks(selected)), false, showsAdd = false) } } else null,
        menu = if (menu.isEmpty()) null else { close ->
            PageMenuItems(menu, close, { place -> onUpNext(items, place) }, { library.selectPlaylist(tracks) },
                onDownload = { library.downloadTracks(tracks) },
                downloadWord = actions.downloadWord, removeDownloadsWord = actions.removeDownloadsWord,
                onRemoveDownloads = onRemoveDownloads,
                stopDownloadsWord = actions.stopDownloadsWord, onStopDownloads = { library.stopDownloads(trackGuids) },
                onRemoveFromLibrary = onRemove,
                onSelect = { selection.value = selection.value.start() },
                reverse = pageReverseItem(PageKind.RELEASE, tracks.size.toUInt(), reversed, language), onReverse = { reversed = !reversed })
        },
        header = { titlePlaced ->
            PageHeaderContent(titlePlaced,
                artwork = { PageHeaderArtwork(cover, placeholder) },
                title = title,
                isExplicit = release?.isExplicit == true,
                credit = release?.artist?.takeIf { it.isNotBlank() },
                metadata = releaseMetadataLine(release?.typeWord?.takeIf { it.isNotBlank() }?.let { storedTypeWordText(it, language) }, release?.releaseDate)
                    ?.let { PageDates.metadataText(it, locale, language) },
                play = actions.play,
                onPlay = { play(0, it.pageQueueAction()) },
                onShuffle = { onPlay(PageQueue(items.inShuffleOrder(Random.nextLong()), 0, CoverSource.PrivateFeed, title, PageQueueAction.PLAY)) },
                right = if (release != null) { {
                    val itemState = library.pageReleaseState(LibraryItem.Release(release.feedGuid, release.group), facts.inLibrary, trackGuids)
                    ReleaseStateControl(PageButtonState.Release(itemState, facts, null, trackCount),
                        onAdd = {}, onRemove = onRemove, onRemoveDownloads = onRemoveDownloads,
                        waitReason = library.downloads?.releaseWaitReason(trackGuids, language))
                } } else null)
        }) {
        val show = release?.isSavedShow() == true
        if (tracks.isEmpty() && show) item { NoEpisodes() }
        // musicindex ADR 0141 R-TRACKROW-4: this page shows the tracks of one release.
        val columnText = if (show) null else numberColumnText(1..tracks.size) ?: "00"
        items(rowOrder(PageKind.RELEASE, tracks.size, reversed), key = { tracks[it].trackGuid }) { index ->
            val track = tracks[index]
            val item = org.rainbrook.rainbrook.library.LibraryItem.Track(track.feedGuid, track.trackGuid, track.group)
            val isNew = track.trackGuid in newTracks
            val lines = track.lines(if (show) RowList.ShowPage else RowList.ReleasePage, language)
            val privateText = privateTrackText(track, language)
            val title = privateText?.title ?: track.title
            val label = listOfNotNull(title.withExplicitLabel(track.isExplicit), privateText?.mark, lines.spoken())
                .joinToString(", ").withNewTrackLabel(isNew)
            CompositionLocalProvider(LocalLibraryList provides true) {
                PageSelectionRow(selection, selectable, track.trackGuid, label) {
                    val block = playBlock(track.isExplicit, showExplicit)
                    val controls = trackRowControls(item, track.audioUrl.isNotBlank() || track.candidates.isNotEmpty(),
                        playBlock = block, title = track.title,
                        upNext = { onUpNext(listOf(items[index]), it) },
                        playlist = { library.selectPlaylist(listOf(track)) })
                    TrackRowSlide(controls.actions, controls.privateItem, controls.run) { modifier ->
                        val cover = track.artworkUrl?.let { Cover(it, CoverSource.PrivateFeed) }
                        val playing = playsNow(track.feedGuid, track.trackGuid)
                        val more: @Composable () -> Unit = {
                            LibraryTrackMenu(track.title, controls.actions, controls.privateItem, controls.run) { close ->
                                ActionMenuItem(stringResource(R.string.action_play), R.drawable.play_arrow_default) { close(); play(index) }
                            }
                        }
                        if (columnText == null) {
                            EpisodeRow(title, track.isExplicit, lines, notStartedEpisodeLook(), cover, placeholder, item,
                                modifier, playing = playing, privateMark = privateText?.mark,
                                isNew = isNew, playBlock = block, more = more) { play(index) }
                        } else ReleaseTrackRow(title, track.isExplicit, lines, index + 1, columnText, playing,
                            { edge -> TrackArtwork(cover, CoverUse.Page, size = edge) { MarkPlaceholder(placeholder) } },
                            item, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onSurfaceVariant,
                            privateMark = privateText?.mark, isNew = isNew, playBlock = block, more = more, modifier = modifier) { play(index) }
                    }
                }
            }
        }
        // musicindex ADR 0166 R-PAGEHEADER-4: the date, the count and the total time under the last row.
        if (tracks.isNotEmpty()) pageFooter(release?.releaseDate?.let { PageDates.date(it, locale) },
            pageTotalText(tracks.map { it.durationSeconds }, language = language))
    }
}

/**
 * Closes the page of a private release after the release leaves the Library (Rainbrook ADR 0045 item 18). A private show
 * uses the same page. A page that opens before the Library loads stays.
 */
@Composable
private fun ClosePageAfterRemoval(feedGuid: String, inLibrary: Boolean, library: LibraryContent, onBack: () -> Unit) {
    var wasInLibrary by rememberSaveable(feedGuid) { mutableStateOf(false) }
    val close by rememberUpdatedState(onBack)
    LaunchedEffect(feedGuid, inLibrary) {
        if (inLibrary) wasInLibrary = true
        else if (wasInLibrary) {
            library.awaitLoaded()
            if (library.views.value.releases.none { it.feedGuid == feedGuid }) {
                wasInLibrary = false
                close()
            }
        }
    }
}

@Composable
fun LibraryShowScreen(page: Page.LibraryShow, library: LibraryContent, boosts: BoostSettingsModel, onBack: () -> Unit,
    onPlay: (PageQueue) -> Unit, onUpNext: (List<FeedPageItem>, UpNextPlace) -> Unit) {
    val language = stringResource(R.string.language_tag)
    val view by library.views.collectAsState()
    val show = view.lists.podcasts.shows.find { it.feedGuid == page.feedGuid }
    ClosePageAfterRemoval(page.feedGuid, show?.isSavedShow == true, library, onBack)
    val episodes by remember(library, page.feedGuid) { library.showEpisodes(page.feedGuid) }.collectAsState(null)
    val tracks = episodes.orEmpty()
    val items = remember(tracks) {
        tracks.map(LibraryTrack::playItem)
    }
    val title = show?.title ?: page.title
    val defaults = remember { defaultListSelections() }
    val selections by (LocalListSelections.current?.selections ?: defaults).collectAsState()
    val arrangement = remember(tracks, selections, language) { libraryEpisodesList(tracks, selections, language) }
    val order = arrangement.order.map(UInt::toInt)
    val list = rememberLazyListState()
    fun play(index: Int, action: PageQueueAction = PageQueueAction.TRACK) =
        onPlay(PageQueue(items, index, CoverSource.Index, title, action))
    val rowModel = LocalLibraryRows.current
    val release = LibraryItem.Release(page.feedGuid, MediumGroup.PODCAST)
    library.downloads?.revision?.collectAsState()?.value
    val showExplicit by library.showExplicit.collectAsState()
    val downloads = library.pageDownloads(tracks.map {
        LibraryItem.Track(it.feedGuid, it.trackGuid, it.group) to playBlock(it.isExplicit, showExplicit)
    },
        complete = episodes != null)
    val trackCount = tracks.size.toUInt()
    val adding = rowModel?.addingItems?.collectAsState()?.value?.contains(release) == true
    val facts = PageLibrary(inLibrary = show?.isSavedShow == true, canAdd = rowModel != null && !adding)
    val trackGuids = tracks.map { it.trackGuid }
    val onAdd: () -> Unit = { rowModel?.add(release) }
    val onRemove = { library.removeRelease(page.feedGuid) }
    val onRemoveDownloads = { library.removePageDownloads(trackGuids, title, all = trackCount != 1u) }
    val actions = pageActions(PageKind.RELEASE, MediumGroup.PODCAST, downloads.states.any { it.playBlock == null }, false, false, trackCount, true, downloads, facts, privateFeed = false, language = language)
    val menu = PageMenu.shown(actions.menu)
    val cover = show?.artworkUrl?.let { Cover(it, CoverSource.Index) }
    val placeholder = EntityColors.color(RowDotColor.FEED, androidx.compose.foundation.isSystemInDarkTheme())
    val target = BoostOverrideTarget.Release(page.feedGuid)
    val boostState by boosts.state.collectAsState()
    val choice = boostState.overrides.firstOrNull { it.target == target }?.choice
    val overrideLabel = boostOverrideMenuLabel(androidx.compose.ui.platform.LocalResources.current, choice, language)
    val selection = rememberPageSelection(page.feedGuid)
    val selectable = tracks.filter { playBlock(it.isExplicit, showExplicit) == null }.map { it.trackGuid }.toSet()
    KeepSelection(selection, selectable.takeIf { show != null && episodes != null })
    val selected = tracks.filter { it.trackGuid in selection.value.selected }
    PageScaffold(title, cover, pageSelectionBack(selection, onBack), list = list,
        listMenu = arrangement.menu?.let { menu -> {
            PhoneListMenu(PhoneList.EPISODES, menu) { list.requestScrollToItem(0) }
        } },
        earlyRows = remember(tracks, order) {
            order.map { index ->
                val track = tracks[index]
                earlyCoverRow(track.trackGuid, EPISODE_COVER_SIZE) {
                    track.artworkUrl?.let { Cover(it, CoverSource.Index) }
                }
            }
        },
        selectionAction = if (selection.value.isActive) { { PageSelectAll(selection, selectable) } } else null,
        bottomBar = if (selection.value.isActive) { { PageSelectionBar(selection, library,
            listOf(LibraryAddTarget.Tracks(selected)), false, showsAdd = false) } } else null,
        menu = if (menu.isEmpty()) null else { close ->
            PageMenuItems(menu, close, { place -> onUpNext(items, place) }, { library.selectPlaylist(tracks) },
                onDownload = if (tracks.isNotEmpty()) { { library.downloadTracks(tracks) } } else null,
                downloadWord = actions.downloadWord, removeDownloadsWord = actions.removeDownloadsWord,
                onRemoveDownloads = onRemoveDownloads,
                stopDownloadsWord = actions.stopDownloadsWord, onStopDownloads = { library.stopDownloads(trackGuids) },
                onAddToLibrary = onAdd, onRemoveFromLibrary = onRemove,
                onAutoBoost = { boosts.openOverride(target, title) },
                autoBoostLabel = overrideLabel, onSelect = { selection.value = selection.value.start() },
                report = ReportSubject(ReportKind.PODCAST, title, page.feedGuid, null))
        },
        header = { titlePlaced ->
            PageHeaderContent(titlePlaced,
                artwork = { PageHeaderArtwork(cover, placeholder) },
                title = title,
                isExplicit = show?.isExplicit == true,
                credit = show?.artist?.takeIf { it.isNotBlank() },
                play = actions.play,
                onPlay = { play(0, it.pageQueueAction()) },
                onShuffle = { onPlay(PageQueue(items.inShuffleOrder(Random.nextLong()), 0, CoverSource.Index, title, PageQueueAction.PLAY)) },
                right = {
                    val itemState = library.pageReleaseState(release, facts.inLibrary, trackGuids)
                    ReleaseStateControl(PageButtonState.Release(itemState, facts, null, trackCount),
                        onAdd, onRemove, onRemoveDownloads, adding, library.downloads?.releaseWaitReason(trackGuids, language))
                },
                below = { RowFailureText(release, 0.dp) })
        }) {
        if (episodes?.isEmpty() == true) item { NoEpisodes() }
        items(order, key = { tracks[it].trackGuid }) { index ->
            val track = tracks[index]
            val item = LibraryItem.Track(track.feedGuid, track.trackGuid, track.group)
            val lines = track.lines(RowList.ShowPage, language)
            val selectionLabel = listOfNotNull(track.title.withExplicitLabel(track.isExplicit), lines.spoken()).joinToString(", ")
            PageSelectionRow(selection, selectable, track.trackGuid, selectionLabel) {
                val block = playBlock(track.isExplicit, showExplicit)
                val controls = trackRowControls(item, track.audioUrl.isNotBlank() || track.candidates.isNotEmpty(),
                    playBlock = block, title = track.title,
                    upNext = { onUpNext(listOf(items[index]), it) },
                    playlist = { library.selectPlaylist(listOf(track)) })
                CompositionLocalProvider(LocalLibraryList provides true) {
                    TrackRowSlide(controls.actions, controls.privateItem, controls.run) { modifier ->
                        EpisodeRow(track.title, track.isExplicit, lines, notStartedEpisodeLook(),
                            track.artworkUrl?.let { Cover(it, CoverSource.Index) }, placeholder, item, modifier,
                            playing = playsNow(track.feedGuid, track.trackGuid), playBlock = block,
                            more = { LibraryTrackMenu(track.title, controls.actions, controls.privateItem, controls.run) }) { play(index) }
                    }
                }
            }
        }
        if (tracks.isNotEmpty()) pageFooter(null, pageTotalText(tracks.map { it.durationSeconds }, language = language))
    }
}

@Composable
fun PublisherPageScreen(
    page: Page,
    model: org.rainbrook.rainbrook.page.FeedPageModel,
    onBack: () -> Unit,
    onPage: (Page) -> Unit,
    onSearch: (String) -> Unit,
    library: LibraryContent,
    onPlay: (PageQueue) -> Unit,
    onUpNext: (List<FeedPageItem>, UpNextPlace) -> Unit,
    playItems: suspend (List<PageWork>) -> List<FeedPageItem>,
    liveTab: Flow<LiveTabView>,
    onLivePlay: (LiveTabRow) -> Unit,
) {
    val view by model.views.collectAsState()
    val header = view.header
    val locale = labelLocale()
    val language = stringResource(R.string.language_tag)
    val works = view.works
    val follow = when (page) {
        is Page.ArtistPublisher -> Follow(FollowKind.ARTIST_PUBLISHER, page.feedGuid, page.name)
        is Page.Curator -> Follow(FollowKind.CURATOR, page.feedGuid, page.name)
        else -> error("This page has no publisher")
    }
    // Only an artist page has the section Live, and a withheld page has only its header and its note.
    val followLive by remember(library, follow, liveTab) {
        if (follow.kind == FollowKind.ARTIST_PUBLISHER) library.liveRows(follow, liveTab) else flowOf(emptyList())
    }.collectAsState(emptyList())
    val liveRows = if (view.isWithheld) emptyList() else followLive
    val dot = if (page is Page.ArtistPublisher) RowDotColor.ARTIST else RowDotColor.CURATOR
    val color = EntityColors.color(dot, androidx.compose.foundation.isSystemInDarkTheme())
    val cover = header?.imageUrl?.let { org.rainbrook.rainbrook.cover.Cover(it, CoverSource.Index) }
    val artistArtwork = remember(page, header?.imageUrl, works) {
        if (page is Page.ArtistPublisher) EntityArtworkInput.publisherArtist(header?.imageUrl, works).resolve() else null
    }
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    fun withItems(use: (List<FeedPageItem>) -> Unit) {
        if (reading) return
        reading = true
        scope.launch {
            try { playItems(works?.listed.orEmpty()).takeIf { it.isNotEmpty() }?.let(use) }
            finally { reading = false }
        }
    }
    val rowModel = LocalLibraryRows.current
    val listed = works?.listed.orEmpty()
    val downloads = if (page is Page.ArtistPublisher && header != null && !view.isWithheld) {
        artistPageDownloads(library, listed.map { it.feedGuid }, complete = works != null && view.state == ListState.Idle)
    } else null
    val actions = if (downloads != null) {
        pageActions(PageKind.ARTIST, view.group, listed.isNotEmpty(), !header?.fundingLinks.isNullOrEmpty(), header?.information != null,
            downloads.trackCount, view.completeTracks, downloads.states, library = null, privateFeed = false, language = stringResource(R.string.language_tag))
    } else header?.actions
    val menu = PageMenu.shown(actions?.menu.orEmpty())
    val title = header?.title ?: follow.name
    // A curator page has no sections (musicindex ADR 0169 R-SINGLES-5 item 7).
    val sections = works?.sections.orEmpty()
    val listState = rememberLazyListState()
    val loading = view.state == ListState.Loading
    val beforeSections = (if (loading || view.state is ListState.Failed) 2 else 1) + liveRows.sectionSize()
    val scrollSection = sectionScroll(listState, sections, beforeSections)
    rememberSinglesScroll((page as? Page.ArtistPublisher)?.singles == true, listState, sections,
        before = beforeSections,
        loading = loading || (works == null && view.state !is ListState.Failed))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sizes = libraryCoverSizes(LibraryLayout.Tiles, constraints.maxWidth)
        val listedKey: (PageWork) -> String = { publisherWorkKey("listed", it) }
        PageScaffold(title, cover, onBack, list = listState,
            information = header?.information.takeIf { page is Page.ArtistPublisher && actions?.information == true },
            earlyRows = remember(works, liveRows, sizes) {
                val listedEarly = if (sections.isEmpty()) listed.map { publisherEarlyRow("listed", it) }
                    else sections.sectionEarlyRows(listed, listedKey, sizes) { it.imageUrl?.let { url -> Cover(url, CoverSource.Index) } }
                artistLiveEarlyRows(liveRows) + listedEarly +
                    works?.claims.orEmpty().map { publisherEarlyRow("claim", it) }
            },
            menu = if (menu.isEmpty()) null else { close ->
                PageMenuItems(menu, close, { place -> withItems { onUpNext(it, place) } }, {}, header?.fundingLinks.orEmpty(),
                    onDownload = if (downloads != null && rowModel != null) {
                        {
                            withItems { items ->
                                rowModel.downloadTracks(items, null)
                            }
                        }
                    } else null,
                    report = if (page is Page.ArtistPublisher) ReportSubject(ReportKind.ARTIST, title, page.feedGuid, null) else null,
                    downloadWord = actions?.downloadWord, removeDownloadsWord = actions?.removeDownloadsWord,
                    onRemoveDownloads = downloads?.let {
                        { library.removePageDownloads(it.trackGuids, title, all = it.trackCount != 1u) }
                    })
            },
            header = { titlePlaced ->
                if (header != null) PageHeaderContent(titlePlaced,
                    artwork = if (view.isWithheld) null else { {
                        if (artistArtwork != null) PageHeaderArtwork(artistArtwork, color, circle = true)
                        else PageHeaderArtwork(cover, color, circle = true)
                    } },
                    title = header.title,
                    isExplicit = header.isExplicit,
                    metadata = header.metadataLine?.let { PageDates.metadataText(it, locale, stringResource(R.string.language_tag)) },
                    play = if (reading) PagePlay.NOT_AVAILABLE else header.actions.play,
                    onPlay = { action -> withItems { onPlay(PageQueue(it, 0, CoverSource.Index, header.title, action.pageQueueAction())) } },
                    onShuffle = { withItems { items ->
                        val shuffled = items.filter(FeedPageItem::isPlayable).inShuffleOrder(Random.nextLong())
                        onPlay(PageQueue(shuffled, 0, CoverSource.Index, header.title, PageQueueAction.PLAY))
                    } },
                    right = if (view.isWithheld) null else { { FollowCircleButton(follow, library) } },
                    description = header.description,
                    below = { if (reading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp).loadingLabel()) })
            }) {
            if (view.state == ListState.Loading) item { LinearProgressIndicator(Modifier.fillMaxWidth().loadingLabel()) }
            (view.state as? ListState.Failed)?.let { failed ->
                item { ListFailure(failed.text, model::retry) }
            }
            artistLiveSection(liveRows, onLivePlay, onPage)
            if (page is Page.Curator && listed.isNotEmpty()) item(key = "section:playlists") {
                ReleaseSectionHeading(stringResource(R.string.library_playlists))
            }
            if (sections.isEmpty()) items(listed, key = { publisherWorkKey("listed", it) }) { PublisherWorkRow(it, onPage, onSearch) }
            else releaseSections(sections, listed, listedKey, scrollSection, tile = { work ->
                LibraryTile(work.title, listOfNotNull(work.line), work.imageUrl?.let { Cover(it, CoverSource.Index) },
                    work.entity, { work.target.open(onPage, onSearch) }, linkState = work.state, isExplicit = work.isExplicit)
            }) { PublisherWorkRow(it, onPage, onSearch) }
            if (!works?.claims.isNullOrEmpty()) {
                item {
                    Text(stringResource(R.string.claims_heading), Modifier.padding(16.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                itemsIndexed(works.claims, key = { _, work -> publisherWorkKey("claim", work) }) { _, work ->
                    PublisherWorkRow(work, onPage, onSearch)
                }
                item(key = "claims-note") { FilterNoteRow(linkStateView(LinkState.CLAIM, language).helpText) }
            }
            view.explicitNote?.let { note -> item { FilterNoteRow(note) } }
        }
    }
}

private fun publisherWorkKey(section: String, work: PageWork) = "$section:${work.feedGuid}"

private fun publisherEarlyRow(section: String, work: PageWork) = earlyCoverRow(publisherWorkKey(section, work)) {
    work.imageUrl?.let { Cover(it, CoverSource.Index) }
}

private val PageWork.entity: RowDotColor
    get() = line?.dot?.color ?: if (target is SearchListRowTarget.Playlist) RowDotColor.PLAYLIST else RowDotColor.FEED

@Composable
internal fun PublisherWorkRow(work: PageWork, onPage: (Page) -> Unit, onSearch: (String) -> Unit) {
    // The crate gives the dot and the parts of the line (musicindex ADR 0180 R-ROWTEXT-4).
    EntityRow(work.title, listOfNotNull(work.line), work.imageUrl, entity = work.entity,
        linkState = work.state, isExplicit = work.isExplicit) {
        work.target.open(onPage, onSearch)
    }
}


@Composable
private fun NoEpisodes() {
    Text(stringResource(R.string.no_episodes), Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
