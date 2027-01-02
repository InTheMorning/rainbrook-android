package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.cover.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.BoostSettingsModel
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.page.PageMenu
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.page.PageScreenState
import org.rainbrook.rainbrook.page.pageQueueAction
import org.rainbrook.rainbrook.page.rowOrder
import org.rainbrook.rainbrook.push.PushCenter
import org.rainbrook.rainbrook.search.open
import uniffi.musicindex_ffi.*

@Composable
internal fun FeedPageScreen(state: PageScreenState, onBack: () -> Unit, onRetry: () -> Unit,
    onOpen: (Page) -> Unit, onPlay: (PageQueue) -> Unit, library: LibraryContent, feedGuid: String?,
    onUpNext: (List<FeedPageItem>, UpNextPlace) -> Unit,
    onPlaylist: (List<FeedPageItem>, FeedPageView?) -> Unit, follow: Follow? = null, onSearch: (String) -> Unit,
    boosts: BoostSettingsModel, podcast: Boolean = false, episode: Boolean = false, episodeGuid: String? = null,
    episodeTitle: String? = null, push: PushCenter? = null, onNotifications: () -> Unit = {},
    playingControl: MainControl? = null, onLivePlay: (LiveTabRow) -> Unit = {}, onLiveMainAction: () -> Unit = {}) {
    // [podcast] marks a show page or an episode page. Its items read the page in the group podcast. The header of a
    // show page adds the show as a release (musicindex ADR 0149 open point 4). The header of an episode page has no
    // Library button.
    val locale = labelLocale()
    val reportKind = when {
        episode -> ReportKind.EPISODE
        podcast -> ReportKind.PODCAST
        state.header?.kind == PageKind.PUBLIC_PLAYLIST -> ReportKind.PLAYLIST
        else -> ReportKind.RELEASE
    }
    val withheld = state.source?.isWithheld == true
    val rowGroup = if (podcast) MediumGroup.PODCAST else null
    val libraryGuid = feedGuid.takeUnless { episode }
    val containsFeed by remember(library, libraryGuid) { library.containsFeed(libraryGuid.orEmpty()) }.collectAsState(false)
    val rowModel = LocalLibraryRows.current
    val playlistFailed = rowModel?.playlistFailure?.collectAsState()?.value == true
    val playlistLoading = rowModel?.playlistLoading?.collectAsState()?.value == true
    val dark = isSystemInDarkTheme()
    val muted = SuiteColors.value("text-muted", dark)
    val entity = EntityColors.color(if (state.header?.kind == PageKind.PUBLIC_PLAYLIST)
        RowDotColor.PLAYLIST else RowDotColor.FEED, dark)
    val header = state.header
    val cover = header?.imageUrl?.let { Cover(it, state.coverSource) }
    val boostState by boosts.state.collectAsState()
    val target = feedGuid?.let { BoostOverrideTarget.Release(it) }
    val choice = boostState.overrides.firstOrNull { it.target == target }?.choice
    val tracks = state.rows.map { it.item }
    val reportTitle = if (episode) tracks.firstOrNull { it?.trackGuid == episodeGuid }?.title ?: episodeTitle else null
    val libraryView by library.views.collectAsState()
    val newTracks = libraryView.lists.new.trackGuids()
    library.downloads?.revision?.collectAsState()?.value
    val trackCount = state.rows.size.toUInt()
    val trackGuids = tracks.mapNotNull { it?.trackGuid }
    val complete = state.isStored || (state.source?.completeTracks ?: true)
    val download: (() -> Unit)? = if (rowModel == null) null else {
        {
            val release = if (feedGuid != null && !episode && header?.kind == PageKind.RELEASE) {
                LibraryItem.Release(feedGuid, rowGroup)
            } else null
            rowModel.downloadPage(release, state.source, tracks.filterNotNull(), selected = tracks.size)
        }
    }
    val releaseItem = libraryGuid?.takeIf { header?.kind == PageKind.RELEASE && !withheld }?.let { LibraryItem.Release(it, state.group) }
    val adding = releaseItem != null && rowModel?.addingItems?.collectAsState()?.value?.contains(releaseItem) == true
    val libraryFacts = releaseItem?.let { PageLibrary(containsFeed, state.canAddRelease && rowModel != null && !adding) }
    val releaseTrackGuids = releaseItem?.let { item ->
        val savedTracks = libraryView.allTracks.filter { it.feedGuid == item.feedGuid }
        (trackGuids + savedTracks.map { it.trackGuid }).distinct()
    } ?: trackGuids
    val onAdd: (() -> Unit)? = releaseItem?.let { item -> { rowModel?.add(item) } }
    val onRemove = releaseItem?.let { item -> { library.removeRelease(item.feedGuid) } }
    val onRemoveDownloads = {
        library.removePageDownloads(releaseTrackGuids, header?.title.orEmpty(), all = trackCount != 1u)
    }
    val actions = header?.let {
        val downloads = library.pageDownloads(state.rows.map { row ->
            row.item?.let { LibraryItem.Track(it.feedGuid, it.trackGuid, it.group) } to row.playBlock
        }, complete)
        state.actions(downloads, stringResource(R.string.language_tag), libraryFacts)
    }
    val menu = PageMenu.shown(actions?.menu.orEmpty())
    val releaseFollow = if (!podcast && feedGuid != null && header?.kind == PageKind.RELEASE)
        Follow(FollowKind.RELEASE, feedGuid, header.title) else null
    val selection = rememberPageSelection(feedGuid ?: header?.title.orEmpty())
    var reversed by rememberSaveable(feedGuid ?: header?.title.orEmpty()) { mutableStateOf(false) }
    val kind = header?.kind ?: PageKind.RELEASE
    val selectable = state.rows.filter { it.item != null && it.playBlock == null }.map { it.id.toString() }.toSet()
    KeepSelection(selection, if (state.rows.isEmpty()) null else
        selectable + state.rows.filter { it.pending }.map { it.id.toString() })
    val selected = state.rows.filter { it.id.toString() in selection.value.selected }.mapNotNull { it.item }
    val manyReleases = header?.kind == PageKind.PUBLIC_PLAYLIST
    val episodeRows = podcast && !episode && !manyReleases
    val episodes = state.source?.episodes
    val list = rememberLazyListState()
    val order = remember(episodes, kind, state.rows.size, reversed) {
        episodes?.order?.map(UInt::toInt) ?: rowOrder(kind, state.rows.size, reversed)
    }
    val rowCoverSize = when {
        episodeRows -> EPISODE_COVER_SIZE
        manyReleases -> 48.dp
        else -> RELEASE_TRACK_COVER_SIZE
    }
    val early = remember(order, state.rows, state.coverSource, rowCoverSize) {
        order.map { index ->
            val row = state.rows[index]
            earlyCoverRow(row.id.toString(), rowCoverSize) {
                row.imageUrl?.let { Cover(it, state.coverSource) }
            }
        }
    }
    val bell: (@Composable () -> Unit)? =
        if ((podcast || header?.kind == PageKind.RELEASE) && !episode && push != null && feedGuid != null &&
            header != null && state.source?.hasLiveItem == true) {
            {
                LiveFeedBell(push, feedGuid, if (podcast) MediumGroup.PODCAST else MediumGroup.MUSIC,
                    header.title, onNotifications,
                    offColor = MaterialTheme.colorScheme.primary)
            }
        } else null
    PageScaffold(header?.title, cover, pageSelectionBack(selection, onBack), list = list,
        earlyRows = early,
        information = header?.information.takeIf { actions?.information == true },
        beforeInformation = bell,
        listMenu = episodes?.menu?.let { menu -> {
            PhoneListMenu(PhoneList.EPISODES, menu) { list.requestScrollToItem(0) }
        } },
        selectionAction = if (selection.value.isActive) { { PageSelectAll(selection, selectable) } } else null,
        bottomBar = if (selection.value.isActive) { { PageSelectionBar(selection, library,
            selected.map { LibraryAddTarget.Track(it.feedGuid, it.trackGuid, it.group) }, state.canAddTrack, state.source,
            items = selected) } } else null,
        menu = if (menu.isEmpty()) null else { close ->
            PageMenuItems(menu, close, { place -> state.queueFromStart()?.let { onUpNext(it.items, place) } },
                { onPlaylist(state.queue(), state.source) }, header?.fundingLinks.orEmpty(),
                onDownload = download,
                downloadWord = actions?.downloadWord, removeDownloadsWord = actions?.removeDownloadsWord,
                onRemoveDownloads = onRemoveDownloads,
                stopDownloadsWord = actions?.stopDownloadsWord,
                onStopDownloads = { library.stopDownloads(trackGuids) },
                onAddToLibrary = onAdd, onRemoveFromLibrary = onRemove,
                onAutoBoost = if (target != null && header?.kind == PageKind.RELEASE) {
                    { boosts.openOverride(target, header.title) }
                } else null,
                autoBoostLabel = boostOverrideMenuLabel(androidx.compose.ui.platform.LocalResources.current, choice, stringResource(R.string.language_tag)),
                onSelect = { selection.value = selection.value.start() },
                follow = releaseFollow, library = library,
                report = header?.let { ReportSubject(reportKind, reportTitle ?: it.title, feedGuid,
                    if (episode) episodeGuid else null) },
                reverse = pageReverseItem(kind, state.rows.size.toUInt(), reversed, stringResource(R.string.language_tag)), onReverse = { reversed = !reversed })
        },
        header = { titlePlaced ->
            if (header != null) PageHeaderContent(titlePlaced,
                artwork = if (withheld) null else { { PageHeaderArtwork(cover, entity) } },
                isExplicit = header.isExplicit,
                title = header.title,
                credit = header.subtitle?.text,
                creditState = header.subtitle?.state,
                onCredit = header.subtitle?.link?.let { link -> { link.open(onOpen, onSearch) } },
                metadata = header.metadataLine?.let { PageDates.metadataText(it, locale, stringResource(R.string.language_tag)) },
                play = actions?.play ?: PagePlay.NOT_AVAILABLE,
                onPlay = { action -> state.queueFromStart()?.copy(action = action.pageQueueAction())?.let(onPlay) },
                onShuffle = { state.shuffledQueue(Random.nextLong())?.let(onPlay) },
                right = when (header.actions.right) {
                    PageRightIcon.LIBRARY -> if (releaseItem != null && libraryFacts != null && onAdd != null && onRemove != null) { {
                        val itemState = library.pageReleaseState(releaseItem, libraryFacts.inLibrary, releaseTrackGuids)
                        ReleaseStateControl(PageButtonState.Release(itemState, libraryFacts, state.source?.addReleaseReason, trackCount),
                            onAdd, onRemove, onRemoveDownloads, adding,
                            library.downloads?.releaseWaitReason(releaseTrackGuids, stringResource(R.string.language_tag)))
                    } } else null
                    PageRightIcon.FOLLOW -> follow?.let { { FollowCircleButton(it, library) } }
                    null -> null
                },
                description = header.description,
                below = {
                    val row = state.source?.liveRow
                    if (row != null && feedGuid != null) {
                        FeedLiveRowView(row, playingControl, onLivePlay, onLiveMainAction)
                    }
                })
        }) {
        if (libraryGuid != null && header?.actions?.right == PageRightIcon.LIBRARY) {
            item { RowFailureText(LibraryItem.Release(libraryGuid, state.group), 16.dp) }
        }
        if (playlistFailed) item { Text(stringResource(R.string.index_not_available), Modifier.padding(16.dp).politeLiveRegion(), color = MaterialTheme.colorScheme.error) }
        if (playlistLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth().loadingLabel()) }
        if (state.state == ListState.Loading && state.rows.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.loadingLabel())
            } }
        }
        (state.state as? ListState.Failed)?.let { failed ->
            item { Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(failed.text, Modifier.politeLiveRegion(), color = muted, textAlign = TextAlign.Center)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
            } }
        }
        val columnText = numberColumnText(1..state.rows.size) ?: "00"
        // musicindex ADR 0054 R-LIST-14: a row keeps its number and its place in the play sequence in each order.
        items(order, key = { state.rows[it].id.toString() }) { index ->
            val row = state.rows[index]
            val unavailable = row.item == null && !row.pending
            val secondary = if (unavailable) muted.copy(alpha = .6f) else muted
            val titleColor = if (unavailable || row.titleIsFallback) secondary else SuiteColors.value("text", dark)
            val track = row.item
            val item = track?.let { LibraryItem.Track(it.feedGuid, it.trackGuid, it.group) }
            val isNew = track?.trackGuid in newTracks
            val playing = playsNow(track?.feedGuid, track?.trackGuid)
            val play = { state.queueFrom(row)?.let(onPlay); Unit }
            val selectionLabel = listOfNotNull(row.title.withExplicitLabel(row.isExplicit).withNewTrackLabel(isNew),
                row.lines.spoken()).joinToString(", ")
            PageSelectionRow(selection, selectable, row.id.toString(), selectionLabel) {
                val controls = if (track != null && item != null) trackRowControls(item, playable = true, title = row.title,
                    playBlock = row.playBlock,
                    upNext = { onUpNext(listOf(track), it) },
                    playlist = { onPlaylist(listOf(track), state.source) },
                    add = {
                        val added = state.source?.let { library.add(item.addTarget, it) } == true
                        if (!added) rowModel?.add(item)
                    }) else null
                val menuControls = controls ?: if (row.feedGuid?.isNotBlank() == true && row.trackGuid?.isNotBlank() == true) {
                    trackRowControls(LibraryItem.Track(requireNotNull(row.feedGuid), requireNotNull(row.trackGuid), state.group),
                        playable = false, title = row.title, playBlock = row.playBlock)
                } else null
                val more: @Composable () -> Unit = {
                    if (menuControls != null) LibraryTrackMenu(row.title, menuControls.actions,
                        menuControls.privateItem, menuControls.run, tint = titleColor)
                }
                TrackRowSlide(controls?.actions, controls?.privateItem == true, { controls?.run?.invoke(it) }) { modifier ->
                    if (episodeRows) {
                        EpisodeRow(row.title, row.isExplicit, row.lines, row.listening,
                            row.imageUrl?.let { Cover(it, state.coverSource) }, entity, item, modifier,
                            playing = playing, titleColor = titleColor, loading = state.showsLoading(row), isNew = isNew,
                            playBlock = row.playBlock, more = more, onClick = play.takeIf { track != null })
                    } else if (manyReleases) PlaylistTrackRow(row.title, row.isExplicit, row.lines,
                        row.imageUrl, state.coverSource, entity, playing, item, secondaryColor = secondary, titleColor = titleColor,
                        enabled = track != null, isNew = isNew, playBlock = row.playBlock, more = more, modifier = modifier, onClick = play)
                    else ReleaseTrackRow(row.title, row.isExplicit, row.lines, index + 1, columnText, playing,
                        { edge -> PageArtwork(row.imageUrl?.let { Cover(it, state.coverSource) }, edge.value.toInt(), entity) },
                        item, titleColor, secondary, loading = state.showsLoading(row), enabled = track != null, isNew = isNew, playBlock = row.playBlock, more = more,
                        modifier = modifier, onClick = play)
                }
            }
        }
        // musicindex ADR 0166 R-PAGEHEADER-4: the date and the total time under the last row.
        state.source?.explicitNote?.let { note -> item { FilterNoteRow(note) } }
        pageFooter(state.footer?.date?.let { PageDates.date(it, locale) }, state.footer?.total)
    }
}

@Composable
private fun PageArtwork(cover: Cover?, edge: Int, entity: Color) {
    TrackArtwork(cover, CoverUse.Page, size = edge.dp) {
        MarkPlaceholder(entity)
    }
}

@Composable
internal fun LibraryTrackMenu(
    title: String,
    actions: TrackRowActions,
    privateItem: Boolean,
    onAction: (TrackRowAction) -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    extraItems: @Composable (close: () -> Unit) -> Unit = {},
) {
    if (actions.menu.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    Box {
        AccentIconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert_default), stringResource(R.string.more_named, title), tint = tint)
        }
        TrackActionMenu(expanded, { expanded = false }, actions, privateItem, onAction, extraItems)
    }
}

/**
 * The menu of a track. Its end edge is at the end edge of its button. The usual menu starts at the start edge and moves
 * only when it does not fit, so its position changes with the length of the words. The opposite layout direction gives
 * the menu the end edge, and the entries keep the direction of the screen.
 */
@Composable
internal fun TrackActionMenu(
    expanded: Boolean,
    close: () -> Unit,
    actions: TrackRowActions,
    privateItem: Boolean,
    onAction: (TrackRowAction) -> Unit,
    extraItems: @Composable (close: () -> Unit) -> Unit = {},
) {
    val direction = LocalLayoutDirection.current
    val opposite = if (direction == LayoutDirection.Ltr) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides opposite) {
        DropdownMenu(expanded, onDismissRequest = close) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                val (last, menu) = actions.menu.partition {
                    it.action == TrackRowAction.INFORMATION || it.action == TrackRowAction.REPORT
                }
                val draw: @Composable (TrackRowItem) -> Unit = { item ->
                    ActionMenuItem(item.label, item.action.glyph(privateItem).drawable) {
                        close()
                        onAction(item.action)
                    }
                }
                menu.forEach { draw(it) }
                extraItems(close)
                last.forEach { draw(it) }
            }
        }
    }
}

@Composable
internal fun ActionMenuItem(label: String, drawable: Int?, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MenuDefaults.itemColors()
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = if (drawable != null) {
            { Icon(painterResource(drawable), null, Modifier.testTag("action-menu-icon"),
                tint = if (enabled) colors.textColor else colors.disabledTextColor) }
        } else null,
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
internal fun UpNextMenuItems(enabled: Boolean, onUpNext: (UpNextPlace) -> Unit) {
    ActionMenuItem(stringResource(R.string.play_next), TrackRowAction.PLAY_NEXT.glyph().drawable, enabled) {
        onUpNext(UpNextPlace.NEXT)
    }
    ActionMenuItem(stringResource(R.string.add_to_queue), TrackRowAction.ADD_TO_QUEUE.glyph().drawable, enabled) {
        onUpNext(UpNextPlace.END)
    }
}
