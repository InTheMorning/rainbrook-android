package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.cover.*
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.ClipEntry
import android.content.ClipData
import androidx.activity.compose.LocalActivity
import org.rainbrook.rainbrook.boost.infoMenuStation
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.session.MediaController
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.rainbrook.rainbrook.search.SearchModel
import org.rainbrook.rainbrook.search.SavedFilterEditor
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.PlayerVideoState
import org.rainbrook.rainbrook.player.queueItemTitle
import org.rainbrook.rainbrook.player.QueueSettingsStore
import org.rainbrook.rainbrook.station.StationsModel
import org.rainbrook.rainbrook.search.open
import uniffi.musicindex_ffi.*
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.TransportSource
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.push.LocalPushNotReady
import org.rainbrook.rainbrook.push.LocalPushPermission
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.library.LibraryViewStore
import org.rainbrook.rainbrook.library.noticeDurationMillis
import org.rainbrook.rainbrook.RainbrookApplication
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import org.rainbrook.rainbrook.library.LibraryRowModel
import org.rainbrook.rainbrook.navigation.Destination
import org.rainbrook.rainbrook.navigation.NavEffect
import org.rainbrook.rainbrook.navigation.NavState
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.navigation.contextPage
import org.rainbrook.rainbrook.navigation.openPlayerPage
import org.rainbrook.rainbrook.navigation.page
import org.rainbrook.rainbrook.node.NodeSettingsModel
import org.rainbrook.rainbrook.page.PageModels
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.page.PageQueueAction
import org.rainbrook.rainbrook.page.isPlayable
import org.rainbrook.rainbrook.page.releaseState
import org.rainbrook.rainbrook.page.screenState
import org.rainbrook.rainbrook.relay.ShownTrack

private enum class Layer { Frame, Player }

internal sealed interface PushNotice {
    val durationMillis: Long?

    class Notifications(override val durationMillis: Long?) : PushNotice
    data class Blocked(val reason: PlayBlock) : PushNotice {
        override val durationMillis = 3_000L
    }

    /** The text of the state icon of a public release page (musicindex ADR 0126 R-LIBRARY-7). */
    data class ReleaseState(val text: ReleaseStateText) : PushNotice {
        override val durationMillis = 3_000L
    }
}

private class IndexModels : ViewModel() {
    private var index: String? = null
    private var owner = newOwner()

    private fun newOwner(): ViewModelStoreOwner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    fun forIndex(base: String): ViewModelStoreOwner {
        if (index != base) {
            owner.viewModelStore.clear()
            owner = newOwner()
            index = base
        }
        return owner
    }

    override fun onCleared() = owner.viewModelStore.clear()
}

private val librarySaver = Saver<LibraryState, List<String>>(save = { it.encode() }, restore = { LibraryState.decode(it) })

private val navSaver = Saver<NavState, List<String>>(save = { it.encode() }, restore = { NavState.decode(it) })

internal val Destination.title: Int get() = when (this) {
    Destination.Live -> R.string.destination_live
    Destination.Library -> R.string.destination_library
    Destination.Settings -> R.string.settings
    Destination.Search -> R.string.destination_search
}

private fun Destination.icon(selected: Boolean): Int = when (this) {
    Destination.Live -> if (selected) R.drawable.sensors_fill1 else R.drawable.sensors_default
    Destination.Library -> if (selected) R.drawable.library_music_fill1 else R.drawable.library_music_default
    Destination.Settings -> if (selected) R.drawable.settings_fill1 else R.drawable.settings_default
    Destination.Search -> if (selected) R.drawable.search_fill1 else R.drawable.search_default
}

/** The station of the info menu. After an error or a stop there is none, as on the iPhone (Rainbrook ADR 0058 item 49). */
internal fun playingStationId(mediaId: String?, stationSource: Boolean, sourcePlays: Boolean): String? =
    mediaId?.takeIf { sourcePlays && stationSource && !it.startsWith("live:") }

@Composable
internal fun rememberPushNotice(notificationsText: String): MutableState<PushNotice?> {
    val state = remember { mutableStateOf<PushNotice?>(null) }
    val notice = state.value
    val view = LocalView.current
    LaunchedEffect(notice) {
        @Suppress("DEPRECATION")
        if (notice is PushNotice.Notifications) view.announceForAccessibility(notificationsText)
        notice?.durationMillis?.let {
            delay(it)
            state.value = null
        }
    }
    return state
}

@Composable
internal fun FrameNoticePill(
    notice: PushNotice?,
    notificationsText: String,
    pill: Pill?,
    artwork: Pair<ULong, EntityCoverArt>?,
    modifier: Modifier,
    onUndo: (ULong) -> Unit,
    onNotifications: () -> Unit,
) {
    if (notice == null && pill == null) return
    Box(modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).widthIn(max = 480.dp)) {
        when (notice) {
            is PushNotice.Blocked ->
                MessagePill(playBlockText(notice.reason, stringResource(R.string.language_tag)), action = null) {}
            is PushNotice.ReleaseState -> MessagePill(notice.text.text, action = null, spoken = notice.text.spoken) {}
            is PushNotice.Notifications -> MessagePill(notificationsText, stringResource(R.string.settings),
                onAction = onNotifications)
            null -> pill?.let { UndoPill(it, artwork?.takeIf { it.first == pill.undo }?.second, onUndo) }
        }
    }
}

@Composable
fun AppFrame(
    station: String,
    state: PlayerScreenView,
    statusIsError: Boolean,
    /** The player connects, plays or has a pause (`playbackCanStop` of the binding). */
    sourcePlays: Boolean,
    playbackIsPlaying: Boolean,
    source: TransportSource,
    duration: Double?,
    mediaId: String?,
    onSeek: (SeekRequest) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    track: ShownTrack?,
    sourceLoaded: Boolean,
    stationSource: Boolean,
    playerRequest: Boolean,
    onPlayerRequestHandled: () -> Unit,
    onStation: (StationPlay) -> Unit,
    onLiveRow: (LiveTabRow) -> Unit,
    onMainAction: () -> Unit,
    onPlayQueue: (PageQueue) -> QueueResult,
    playbackState: PlaybackState,
    onPlayQueueItem: (QueueItem) -> Unit,
    liveItem: LiveTabRow? = null,
    atLiveOffset: Boolean = false,
    video: PlayerVideoState? = null,
    videoController: MediaController? = null,
    liveRequest: Boolean = false,
    onLiveRequestHandled: () -> Unit = {},
    livePushPage: Page? = null,
    onLivePushPageHandled: () -> Unit = {},
    playingCandidates: List<MediaCandidate> = emptyList(),
    singleAudioFile: Boolean = false,
) {
    val viewContext = LocalContext.current.applicationContext
    val libraryViews = remember(viewContext) { LibraryViewStore(viewContext) }
    var library by rememberSaveable(stateSaver = librarySaver) {
        mutableStateOf(LibraryState(layouts = libraryViews.read()))
    }
    var nav by rememberSaveable(stateSaver = navSaver) { mutableStateOf(NavState()) }
    LaunchedEffect(playerRequest) {
        if (playerRequest) {
            nav = nav.openPlayer()
            onPlayerRequestHandled()
        }
    }
    val lists = Destination.entries.associateWith { rememberLazyListState() }
    val browseLists = browseTabs().associateWith { rememberLazyListState() }
    val context = LocalContext.current.applicationContext
    val queueSettings = remember(context) { QueueSettingsStore(context) }
    val settingsRootVisible = nav.selected == Destination.Settings &&
        nav.stacks.getValue(Destination.Settings).last() == Page.Root(Destination.Settings)
    val downloadWhatYouAdd = remember(queueSettings, settingsRootVisible) { queueSettings.downloadWhatYouAdd() }
    val wallet = walletModel { org.rainbrook.rainbrook.wallet.WalletModel.create(context) }
    val walletState by wallet.state.collectAsState()
    val openLink by wallet.link.collectAsState()
    val boosts = boostSettingsModel {
        org.rainbrook.rainbrook.boost.BoostSettingsModel(
            org.rainbrook.rainbrook.boost.BoostSettingsStore(context),
            org.rainbrook.rainbrook.boost.SpendingLimitStore(context),
            org.rainbrook.rainbrook.boost.BoostOverrideStore(context),
        )
    }
    val boostState by boosts.state.collectAsState()
    val autoBoost = PlaybackCenter.autoBoost
    val canOpenManual by autoBoost.canOpenManual.collectAsState()
    val manualSheet: ManualBoostSheetModel = viewModel()
    val openBoost: () -> Unit = {
        nav = nav.afterBoostTap(walletState.summary != null) {
            val mediaId = videoController?.currentMediaItem?.mediaId
            val position = videoController?.currentPosition?.div(1000.0)
            val episode = autoBoost.openEpisodeBoost(mediaId, position)
            val target = autoBoost.manualTarget.value
            if (episode != null || target != null) boosts.openBoosts()
            val amount = boosts.state.value.amountSats.text
            val name = boosts.state.value.senderName.text
            if (episode != null) manualSheet.open(episode, amount, name)
            else if (target != null) manualSheet.open(target, amount, name, autoBoost.manualOverrideTargets(target),
                autoBoost.pinnedManualTarget(target), autoBoost.onDemandRecord(target, mediaId, position))
        }
    }
    val app = context as RainbrookApplication
    val activity = LocalActivity.current
    val pushPermission = LocalPushPermission.current
    val pushState by app.push.state.collectAsState()
    val walletLink by app.walletLink.collectAsState()
    LaunchedEffect(walletLink) {
        walletLink?.let {
            app.walletLink.value = null
            wallet.openLink(it)
        }
    }
    val savedFilter = app.savedFilter
    val showExplicit by savedFilter.showExplicit.collectAsState()
    val savedFilterText by savedFilter.text.collectAsState()
    val nodeFields by app.node.fields.collectAsState()
    val services by app.node.services.collectAsState()
    val index = services.index
    val libraryContent = app.libraryContent
    val indexModels: IndexModels = viewModel(factory = viewModelFactory { initializer { IndexModels() } })
    val indexOwner = indexModels.forIndex(index)
    val searchModel: SearchModel = viewModel(viewModelStoreOwner = indexOwner, factory = viewModelFactory { initializer {
        SearchModel.create(savedFilter, index, app.labelLanguage.tag, libraryContent::search, libraryContent::fieldNames)
    } })
    LaunchedEffect(app, index, searchModel) {
        searchModel.options.collect { options ->
            if (app.node.index == index) app.libraryOptions.value = options?.let { index to it }
        }
    }
    val liveModel = org.rainbrook.rainbrook.live.LiveModel.shared
    val artistLive = org.rainbrook.rainbrook.live.LiveModel.artistPages
    DisposableEffect(liveModel, libraryContent, searchModel, savedFilter) {
        val observations = listOf(liveModel, artistLive).map {
            it.observe(libraryContent.views, StationsModel.shared.views, searchModel.options, savedFilter.text, savedFilter.showExplicit, index)
        }
        onDispose { observations.forEach { it.cancel() } }
    }
    val libraryView by libraryContent.views.collectAsState()
    LaunchedEffect(nav.selected) {
        if (nav.selected == Destination.Library) libraryContent.readFollowedFeeds()
    }
    val pill by libraryContent.pill.collectAsState()
    val pillArtwork by libraryContent.pillArtwork.collectAsState()
    val view = LocalView.current
    val pushNoticeText = stringResource(R.string.notifications_not_ready)
    var pushNotice by rememberPushNotice(pushNoticeText)
    val showPushNotice: () -> Unit = {
        if (pushNotice == null) pushNotice = PushNotice.Notifications(noticeDurationMillis(context))
    }
    val showPlayBlock: (PlayBlock) -> Unit = { reason -> pushNotice = PushNotice.Blocked(reason) }
    LaunchedEffect(Unit) { PlaybackCenter.playBlocks.collect(showPlayBlock) }
    fun dismissNoticeOnAction() {
        val notice = pushNotice
        if (notice is PushNotice.Notifications && notice.durationMillis == null) pushNotice = null
    }
    LaunchedEffect(nav) { dismissNoticeOnAction() }
    LaunchedEffect(pushState.needsSetup) {
        if (!pushState.needsSetup && pushNotice is PushNotice.Notifications) pushNotice = null
    }
    LaunchedEffect(pill?.number) {
        if (pill != null && pushNotice is PushNotice.Notifications) pushNotice = null
        @Suppress("DEPRECATION")
        pill?.takeIf { libraryContent.firstShow(it.number) }?.let {
            view.announceForAccessibility(it.text.ifEmpty { it.undoWord.orEmpty() })
        }
    }
    val queue by PlaybackCenter.queue.collectAsState()
    val currentBlock = queue.currentBlock.takeIf { mediaId != null && mediaId == queue.current?.let { "queue:" + it.id } }
    val mainAction: () -> Unit = {
        if (currentBlock == null) {
            dismissNoticeOnAction()
            libraryContent.action()
        }
        onMainAction()
    }
    val playLive: (LiveTabRow) -> Unit = { dismissNoticeOnAction(); libraryContent.action(); onLiveRow(it) }
    val playingStation = playingStationId(mediaId, stationSource, playbackIsPlaying)?.let { id ->
        StationsModel.shared.views.collectAsState().value.rows.find { it.id == id }
    }
    fun liveRowPlays(feedGuid: String?, row: FeedLiveRow?): Boolean =
        feedGuid != null && row != null &&
            playsLiveItem(feedGuid, row, playbackIsPlaying, mediaId, liveItem?.feedGuid, playingStation, playingCandidates)
    val selectStation: (StationRow) -> Unit = {
        dismissNoticeOnAction()
        libraryContent.action()
        StationsModel.shared.play(it.id, onStation, select = true)
    }
    val currentPlaybackState by rememberUpdatedState(playbackState)
    val playQueue: (PageQueue) -> Unit = { pageQueue ->
        dismissNoticeOnAction()
        when (pageQueue.action) {
            PageQueueAction.TRACK, PageQueueAction.PLAY -> {
                val result = onPlayQueue(pageQueue)
                if (result !is QueueResult.NotPlayable) libraryContent.action()
                if (result is QueueResult.Removed) libraryContent.removedFromUpNext(result.items)
            }
            PageQueueAction.PLAY_NEXT, PageQueueAction.ADD_TO_QUEUE -> {
                val place = if (pageQueue.action == PageQueueAction.PLAY_NEXT) UpNextPlace.NEXT else UpNextPlace.END
                val (result, ids) = PlaybackCenter.addToUpNext(pageQueue.items, place, currentPlaybackState)
                if (result !is QueueResult.NotPlayable) libraryContent.action()
                if (result is QueueResult.Play) onPlayQueueItem(result.item)
                else libraryContent.addedToUpNext(place, ids)
            }
        }
    }
    val pageModels: PageModels = viewModel(viewModelStoreOwner = indexOwner, factory = viewModelFactory { initializer {
        PageModels.create(searchModel.options, savedFilter, index, app.labelLanguage.tag, libraryContent, searchModel::singlesPage)
    } })
    val upNext: (List<FeedPageItem>, UpNextPlace) -> Unit = { tracks, place ->
        libraryContent.addedToUpNext(place, PlaybackCenter.addToUpNext(tracks, place))
    }
    val artistUpNext: (List<FeedPageItem>, UpNextPlace) -> Unit = { items, place ->
        upNext(items.filter(FeedPageItem::isPlayable), place)
    }
    var upNextOpen by remember { mutableStateOf(false) }
    val rowModel: LibraryRowModel = viewModel(viewModelStoreOwner = indexOwner, factory = viewModelFactory { initializer {
        LibraryRowModel(libraryContent, pageModels, upNext)
    } })
    LaunchedEffect(liveRequest) {
        if (liveRequest) {
            val result = nav.openLive()
            pageModels.close(result.closedPages)
            nav = result.state
            onLiveRequestHandled()
        }
    }
    LaunchedEffect(livePushPage) {
        livePushPage?.let {
            val result = nav.openLiveShow(it)
            pageModels.close(result.closedPages)
            val page = result.state.stacks.getValue(Destination.Live).last()
            if (page in nav.stacks.getValue(Destination.Live)) pageModels.refreshForLiveNotification(page)
            nav = result.state
            onLivePushPageHandled()
        }
    }
    val scope = rememberCoroutineScope()
    val onBack: () -> Unit = {
        val result = nav.back()
        pageModels.close(result.closedPages)
        nav = result.state
    }
    val search: (String) -> Unit = { query ->
        pageModels.close(nav.stacks.getValue(Destination.Search).drop(1))
        nav = nav.copy(selected = Destination.Search,
            stacks = nav.stacks + (Destination.Search to listOf(Page.Root(Destination.Search))))
        searchModel.submit(query)
    }
    val openInformationTarget: (SearchListRowTarget) -> Unit = { target ->
        pageModels.closeTrackInformation()
        upNextOpen = false
        nav = nav.closePlayer()
        target.open({ nav = nav.push(it) }, search)
    }
    fun openPlayerTarget(target: SearchListRowTarget, context: Boolean = false) {
        target.open({ nav = nav.openPlayerPage(it, context) }, { query ->
            nav = nav.closePlayer()
            search(query)
        })
    }
    // Create new entries so each screen receives the current playback state.
    val decorated = Destination.entries.associateWith { destination ->
        rememberDecoratedNavEntries(
            entries = nav.stacks.getValue(destination).map { page ->
                NavEntry(page, contentKey = "${destination.name}:$page") {
                    val onPlay: (PageQueue) -> Unit = { queue ->
                        val context = queue.page ?: queue.title?.let(page::contextPage)
                        playQueue(queue.copy(page = context))
                    }
                    val playArtistQueue: (PageQueue) -> Unit = { queue ->
                        val items = queue.items.filter(FeedPageItem::isPlayable)
                        if (items.isNotEmpty()) onPlay(queue.copy(items = items))
                    }
                    when (page) {
                        is Page.Root -> when (page.destination) {
                            Destination.Live -> LiveRoot(StationsModel.shared, lists.getValue(Destination.Live), selectStation,
                                { nav = nav.push(Page.StationEditor(it)) }, libraryContent::removedStation,
                                liveModel, libraryContent, playLive, { nav = nav.push(it) },
                                playingStationId(mediaId, stationSource, playbackIsPlaying), app.push, { nav = nav.openNotifications() })
                            Destination.Search -> SearchRoot(searchModel, libraryContent, lists.getValue(Destination.Search), browseLists, { nav = nav.push(it) }, search,
                                library.layout(LibrarySegment.Releases)) {
                                library = library.withLayout(LibrarySegment.Releases, it)
                                libraryViews.set(library.layouts)
                            }
                            Destination.Settings -> SettingsRoot(
                                lists.getValue(Destination.Settings), savedFilterText, walletState, boostState.isEnabled,
                                downloadWhatYouAdd = downloadWhatYouAdd,
                                onLibrary = { nav = nav.push(Page.LibrarySettings) },
                                onBoosts = { boosts.openBoosts(); nav = nav.push(Page.Boosts) },
                                onPlayback = { nav = nav.push(Page.Playback) },
                                onWallet = { nav = nav.push(Page.Wallet) },
                                onNotifications = { nav = nav.openNotifications() },
                                onSavedFilter = { nav = nav.push(Page.SavedFilter) },
                                nodeAddress = nodeFields.address,
                                onNode = { nav = nav.push(Page.Node) },
                                onAbout = { nav = nav.push(Page.About) },
                                showExplicit = showExplicit, onShowExplicit = savedFilter::setShowExplicit,
                                onDiagnostics = { nav = nav.push(Page.Diagnostics) },
                            )
                            Destination.Library -> LibraryRoot(library, libraryContent, lists.getValue(Destination.Library), {
                                if (it.layouts != library.layouts) libraryViews.set(it.layouts)
                                library = it
                            }, { nav = nav.push(it) })
                        }
                        is Page.Release, is Page.Playlist -> {
                            val model = pageModels.model(page)
                            val view by model.views.collectAsState()
                            val feedGuid = when (page) {
                                is Page.Release -> page.feedGuid
                                is Page.Playlist -> page.feedGuid
                            }
                            val saved by libraryContent.views.collectAsState()
                            val stored = saved.releases.find { page is Page.Release && page.trackGuid == null && it.feedGuid == feedGuid }
                            FeedPageScreen(view.releaseState(stored, showExplicit, stringResource(R.string.language_tag)), onBack, model::retry,
                                { nav = nav.push(it) }, onPlay, libraryContent, feedGuid, upNext, rowModel::playlist,
                                (page as? Page.Playlist)?.let { Follow(FollowKind.PLAYLIST, it.feedGuid, it.title) }, search, boosts,
                                push = app.push, onNotifications = { nav = nav.openNotifications() },
                                playingControl = if (liveRowPlays(feedGuid, view.liveRow)) state.control else null,
                                onLivePlay = playLive, onLiveMainAction = mainAction)
                        }
                        // musicindex ADR 0149 R-PODSEARCH-1 item 5. The page has Download and the Auto-boost override as a release page.
                        // The header of a show page adds the show to the Library (open point 4). Each item reads in the group podcast.
                        is Page.Podcast -> {
                            val model = pageModels.model(page)
                            val view by model.views.collectAsState()
                            FeedPageScreen(view.screenState(CoverSource.Index), onBack, model::retry,
                                { nav = nav.push(it) }, onPlay, libraryContent, page.feedGuid, upNext, rowModel::playlist,
                                null, search, boosts, podcast = true, episode = page.trackGuid != null,
                                episodeGuid = page.trackGuid, episodeTitle = page.title, push = app.push,
                                onNotifications = { nav = nav.openNotifications() },
                                playingControl = if (liveRowPlays(page.feedGuid, view.liveRow)) state.control else null,
                                onLivePlay = playLive, onLiveMainAction = mainAction)
                        }
                        is Page.ArtistPublisher, is Page.Curator -> PublisherPageScreen(page, pageModels.model(page),
                            onBack, { nav = nav.push(it) }, search, libraryContent, playArtistQueue, artistUpNext,
                            pageModels::publisherItems, artistLive.viewsWhileShown, playLive)
                        is Page.LibraryShow -> LibraryShowScreen(page, libraryContent, boosts, onBack, onPlay, upNext)
                        is Page.PrivateRelease -> PrivateReleaseScreen(page, libraryContent, onBack, onPlay, upNext)
                        is Page.PersonalPlaylist -> PersonalPlaylistScreen(page, libraryContent, onBack, onPlay, upNext)
                        is Page.StationEditor -> StationEditorScreen(page.id, StationsModel.shared, libraryContent::removedStation, onBack)
                        is Page.ArtistName -> ArtistNameScreen(page, pageModels.artistName(page), onBack,
                            { nav = nav.push(it) }, libraryContent, playArtistQueue, artistUpNext, pageModels::artistItems,
                            artistLive.viewsWhileShown, playLive)
                        is Page.Singles -> SinglesScreen(page, pageModels.singles(page), onBack, { nav = nav.push(it) }, search,
                            playArtistQueue, pageModels::singlesItems)
                        Page.SavedFilter -> SavedFilterScreen(remember { SavedFilterEditor(savedFilter) }, onBack)
                        Page.Node -> {
                            val model: NodeSettingsModel = viewModel(factory = viewModelFactory { initializer {
                                NodeSettingsModel(app.node)
                            } })
                            NodeSettingsScreen(model, onBack)
                        }
                        Page.About -> AboutScreen(onBack) { nav = nav.push(Page.Licenses) }
                        Page.Licenses -> LicensesScreen(onBack) { nav = nav.push(Page.LicenseDetail(it)) }
                        is Page.LicenseDetail -> LicenseDetailScreen(page.index, onBack)
                        Page.Diagnostics -> DiagnosticsScreen(onBack) { nav = nav.push(Page.PlaybackLog) }
                        Page.Boosts -> BoostsScreen(boosts, walletState.summary != null, onBack,
                            { nav = nav.push(Page.Wallet) }, { boosts.openAutoBoost(); nav = nav.push(Page.AutoBoost) },
                            { nav = nav.push(Page.BoostHistory) }, PlaybackCenter.autoBoost.status.collectAsState().value
                                ?.text(stringResource(R.string.language_tag)))
                        Page.BoostHistory -> BoostHistoryScreen(PlaybackCenter.autoBoost, onBack)
                        Page.AutoBoost -> AutoBoostScreen(boosts, walletState.summary != null, onBack)
                        Page.Notifications -> NotificationsScreen(app.push, pushPermission, onBack) {
                            activity?.let {
                                app.pushServices.pick(it) { picked -> if (picked) app.push.servicePicked() }
                            }
                        }
                        Page.Wallet -> WalletScreen(wallet, onBack)
                        Page.LibrarySettings -> LibrarySettingsScreen(onBack)
                        Page.Playback -> PlaybackSettingsScreen(onBack)
                        Page.PlaybackLog -> PlaybackLogScreen(onBack)
                        else -> PageScreen(page, onBack, libraryContent)
                    }
                }
            },
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator<Page>()),
        )
    }
    val entries = (decorated.getValue(Destination.start) +
        if (nav.selected == Destination.start) emptyList() else decorated.getValue(nav.selected))
    val layers = buildList<Layer> {
        add(Layer.Frame)
        if (nav.playerOpen) add(Layer.Player)
    }
    val noticePill: @Composable (Modifier) -> Unit = { modifier ->
        FrameNoticePill(pushNotice, pushNoticeText, pill, pillArtwork, modifier, libraryContent::undo) {
            pushNotice = null
            nav = nav.openNotifications()
        }
    }
    val outerEntries = rememberDecoratedNavEntries(
        entries = layers.map { layer ->
            val metadata = if (layer == Layer.Player) {
                NavDisplay.transitionSpec { slideInVertically { it } togetherWith ExitTransition.None } +
                    NavDisplay.popTransitionSpec { EnterTransition.None togetherWith slideOutVertically { it } } +
                    NavDisplay.predictivePopTransitionSpec { EnterTransition.None togetherWith slideOutVertically { it } }
            } else emptyMap()
            NavEntry(layer, metadata = metadata) {
                when (layer) {
                    Layer.Frame -> NavigationSuiteScaffold(navigationSuiteItems = {
                        Destination.entries.forEach { destination ->
                            val newItems = libraryView.lists.new.takeIf { destination == Destination.Library }
                            item(
                                modifier = Modifier.libraryBadgeDescription(newItems),
                                selected = nav.selected == destination,
                                onClick = {
                                    val result = nav.select(destination)
                                    pageModels.close(result.closedPages)
                                    nav = result.state
                                    result.effects.forEach { effect ->
                                        when (effect) {
                                            is NavEffect.ScrollToTop -> scope.launch {
                                                if (effect.destination == Destination.Search && searchModel.text.value.trim().isEmpty()) {
                                                    val tab = searchModel.browseTab.value
                                                    val browser = searchModel.artistBrowser(tab)
                                                    if (browser?.views?.value?.hasEarlier == true) {
                                                        browser.jump("#")
                                                    } else browseLists.getValue(tab).animateScrollToItem(0)
                                                } else lists.getValue(effect.destination).animateScrollToItem(0)
                                            }
                                        }
                                    }
                                },
                                icon = { Icon(painterResource(destination.icon(nav.selected == destination)), null) },
                                badge = newItems?.takeIf { it.count > 0u }?.let { { LibraryTabBadge(it) } },
                                label = { TabLabel(stringResource(destination.title)) },
                                alwaysShowLabel = true,
                            )
                        }
                    }) {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f)) {
                                NavDisplay(entries = entries, onBack = onBack, modifier = Modifier.fillMaxSize())
                                if (!nav.playerOpen) noticePill(Modifier.align(Alignment.BottomCenter))
                            }
                            if (sourceLoaded) MiniPlayer(station, state, track, { nav = nav.openPlayer() }, mainAction, stationSource, walletState.summary != null, canOpenManual, openBoost)
                        }
                    }
                    Layer.Player -> Box(Modifier.fillMaxSize()) {
                        val playInfo by PlaybackCenter.autoBoost.playInfo.collectAsState()
                        val stationView by StationsModel.shared.views.collectAsState()
                        val liveView by liveModel.views.collectAsState()
                        val sourceStation = playingStationId(mediaId, stationSource, true)
                            ?.let { id -> stationView.rows.find { it.id == id } }
                        val playingStation = sourceStation.takeIf { sourcePlays }
                        val songs by PlaybackCenter.episodeSongs.collectAsState()
                        val language = stringResource(R.string.language_tag)
                        // The metadata can show a song of the episode, and the menu keeps the episode.
                        val itemTitle = queueItemTitle(mediaId, queue.current)
                        val menuTitle = itemTitle ?: track?.title ?: station
                        val infoMenu = remember(playInfo, playingStation, menuTitle, language) {
                            playInfo.menu(menuTitle, playingStation?.let(::infoMenuStation), language)
                        }
                        val showingEpisodeSong = itemTitle != null && songs.showingSong
                        val lines = remember(playInfo, menuTitle, track?.artist, showingEpisodeSong) {
                            playInfo.lines(menuTitle, track?.artist, showingEpisodeSong)
                        }
                        val uriHandler = LocalUriHandler.current
                        val clipboard = LocalClipboard.current
                        val scope = rememberCoroutineScope()
                        val onInfoAction: (InfoMenuAction) -> Unit = { action ->
                            when (action) {
                                is InfoMenuAction.OpenUrl -> runCatching { uriHandler.openUri(action.url) }
                                is InfoMenuAction.CopyText -> scope.launch {
                                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(action.text, action.text)))
                                }
                                is InfoMenuAction.OpenRelease ->
                                    nav = nav.closePlayer().push(libraryReleasePage(action.feedGuid, action.title, action.group))
                                InfoMenuAction.EditStation ->
                                    playingStation?.let { nav = nav.closePlayer().push(Page.StationEditor(it.id)) }
                            }
                        }
                        val playingSource by PlaybackCenter.playingSources.collectAsState()
                        val playlists by libraryContent.playlists.collectAsState()
                        val libraryView by libraryContent.views.collectAsState()
                        fun appContextPage(value: QueuePage.App, title: String): Page? = when (val page = value.page(title)) {
                            is Page.PersonalPlaylist -> page.takeIf { playlists.playlists.any { it.id == page.id } }
                            is Page.PrivateRelease -> page.takeIf { libraryView.releases.any { it.feedGuid == page.feedGuid } }
                            is Page.LibraryShow -> page.takeIf { libraryView.lists.podcasts.shows.any { it.feedGuid == page.feedGuid } }
                            is Page.ArtistPublisher, is Page.ArtistName -> page
                            else -> null
                        }
                        val moodbar by app.moodbars.colors.collectAsState()
                        val seekBarStyle by PlaybackCenter.seekBarStyle.collectAsState()
                        PlayerScreen(station, state, track, { nav = nav.closePlayer() }, mainAction, stationSource, source, duration, mediaId, onSeek, onPrevious, onNext, queue.current != null, { upNextOpen = true }, openBoost, infoMenu, onInfoAction, playInfo.libraryItem,
                            statusIsError = statusIsError, contextTitle = queue.contextTitle, contextPage = queue.contextPage,
                            stationKind = sourceStation?.kind, liveItem = liveItem,
                            showLiveDot = playerShowsLiveDot(liveItem?.id, liveView.music.liveNow + liveView.podcasts.liveNow, atLiveOffset),
                            video = video, videoController = videoController, itemTitle = itemTitle, playingSource = playingSource,
                            onSelectSource = PlaybackCenter::selectSource, onSelectQuality = PlaybackCenter::selectQuality,
                            songs = songs, lines = lines, singleAudioFile = singleAudioFile, album = playInfo.albumText(track?.album),
                            moodbar = moodbar,
                            seekBarStyle = seekBarStyle, playBlock = currentBlock,
                            onLineTarget = { openPlayerTarget(it) },
                            canOpenAppPage = { page, title -> appContextPage(page, title) != null },
                            onSourcePage = { page, title ->
                                when (page) {
                                    is QueuePage.Target -> openPlayerTarget(page.target, context = true)
                                    is QueuePage.App -> appContextPage(page, title)?.let { nav = nav.openPlayerPage(it, context = true) }
                                }
                            },
                            onRelease = { route ->
                                nav = nav.openPlayerPage(libraryReleasePage(route.feedGuid, route.title, route.group))
                            })
                        if (!upNextOpen) noticePill(Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
                    }
                }
            }
        },
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator<Layer>()),
    )
    ReportContent {
        CompositionLocalProvider(LocalLibraryRows provides rowModel, LocalPlaylistContent provides libraryContent,
            LocalPushNotReady provides showPushNotice,
            LocalPlayBlockNotice provides showPlayBlock,
            LocalReleaseStateNotice provides { pushNotice = PushNotice.ReleaseState(it) },
            LocalPlayingTrack provides queue.current?.let { it.feedGuid to it.trackGuid },
            LocalTrackInformation provides pageModels::openTrackInformation,
            LocalInformationTarget provides openInformationTarget) {
            NavDisplay(entries = outerEntries, onBack = onBack)
            if (manualSheet.settingsOpen) {
                AutoBoostSettingsSheet(boosts, walletState.summary != null, manualSheet::closeSettings)
            } else manualSheet.state?.let { sheet ->
                BoostSheet(sheet, PlaybackCenter.autoBoost, boosts, { manualSheet.close() }, {
                    boosts.openAutoBoost()
                    manualSheet.openSettings()
                }, { manualSheet.send(PlaybackCenter.autoBoost) })
            }
            BoostOverrideSheet(boosts)
            PlaylistPicker(libraryContent) { nav = nav.push(it) }
            if (nav.playerOpen && upNextOpen) {
                val queueFeedGuids = remember(queue) { PlaybackCenter.feedGuids() }
                val libraryLoaded by produceState(false, libraryContent) {
                    libraryContent.awaitLoaded()
                    value = true
                }
                val libraryNotRead = QueueToolReason.LIBRARY_NOT_READ
                val showExplicit by savedFilter.showExplicit.collectAsState()
                val randomAlbum by produceState<RandomAlbum>(RandomAlbum.NotAvailable(libraryNotRead),
                    libraryLoaded, libraryView.releases, queueFeedGuids, showExplicit) {
                    value = libraryContent.randomAlbum(queueFeedGuids)
                }
                val playInfo by PlaybackCenter.autoBoost.playInfo.collectAsState()
                val current = queue.current
                val albumTitle = playInfo.albumText(track?.album).takeIf {
                    current != null && queueItemTitle(mediaId, current) != null && !playInfo.isLiveStream &&
                        playInfo.feedGuid == current.feedGuid && playInfo.trackGuid == current.trackGuid
                }
                val currentAlbum by rememberUpdatedState(current?.id to albumTitle)
                val more by produceState<QueueMore>(QueueMore.NotAvailable(libraryNotRead),
                    libraryLoaded, queue, libraryView.releases, albumTitle, showExplicit) {
                    value = PlaybackCenter.queueMore(libraryContent, albumTitle)
                }
                val readingAlbum by rowModel.queueAlbumLoading.collectAsState()
                UpNextSheet(
                    queue = queue,
                    rows = remember(queue, showExplicit) { PlaybackCenter.queueRows() },
                    select = PlaybackCenter::queueSelection,
                    onClose = { upNextOpen = false },
                    onEvent = { event ->
                        when (val result = PlaybackCenter.queue(event)) {
                            is QueueResult.Play -> {
                                libraryContent.action()
                                onPlayQueueItem(result.item)
                            }
                            is QueueResult.Removed -> libraryContent.removedFromUpNext(result.items)
                            is QueueResult.Copied -> libraryContent.addedToUpNext(result.place, result.ids, result.tracks.toInt())
                            is QueueResult.RunBatch -> rowModel.runBatch(result.action, result.items)
                            else -> Unit
                        }
                    },
                    pill = noticePill,
                    blockNoticeVisible = pushNotice is PushNotice.Blocked || pushNotice is PushNotice.ReleaseState,
                    canShuffleUpNext = remember(queue) { PlaybackCenter.canShuffleUpNext() },
                    randomAlbum = randomAlbum,
                    history = remember(queue, showExplicit) { PlaybackCenter.queueHistory() },
                    onAddRandomAlbum = {
                        libraryContent.addRandomAlbum(PlaybackCenter::feedGuids, PlaybackCenter::addToUpNext)
                    },
                    more = more,
                    readingAlbum = readingAlbum,
                    onMoreFrom = { album, onFailure ->
                        rowModel.addMoreFrom(album, PlaybackCenter.queue, { item ->
                            PlaybackCenter.queueMore(libraryContent,
                                currentAlbum.second.takeIf { item?.id == currentAlbum.first })
                        }, PlaybackCenter::queueMoreTracks, PlaybackCenter::addToUpNext, onFailure)
                    },
                )
            }
            val information by pageModels.trackInformation.collectAsState()
            information?.let { model ->
                val view by model.views.collectAsState()
                TrackInformationSheet(view, model::retry, pageModels::closeTrackInformation, openInformationTarget)
            }
        }
    }
    // The question is above each sheet that is open when the link arrives (Rainbrook ADR 0007 §Connection link).
    openLink?.let { WalletLinkDialog(it, { question -> wallet.acceptLink(question) }, { wallet.closeLink() }) }
}

internal fun playerShowsLiveDot(itemId: String?, liveRows: List<LiveTabRow>, atLiveOffset: Boolean): Boolean =
    itemId != null && atLiveOffset && liveRows.any { it.id == itemId && it.showsLiveDot }

// The navigation item hides the icon semantics when it shows a label.
internal fun Modifier.libraryBadgeDescription(view: NewView?): Modifier {
    val label = view?.badgeLabel ?: return this
    return semantics { stateDescription = label }
}

@Composable
internal fun LibraryTabBadge(view: NewView) {
    Badge(Modifier.clearAndSetSemantics { view.badgeLabel?.let { contentDescription = it } }) {
        Text(view.count.toString())
    }
}

/** The largest measured font scale at which "Bibliothèque" fits on one line at a width of 360 dp. */
internal const val TAB_LABEL_MAX_FONT_SCALE = 1.15f

/** A tab label on one line with a font scale limit (docs/tasks/tab-label-task-001.md). */
@Composable
internal fun TabLabel(text: String) {
    LimitedFontScale(TAB_LABEL_MAX_FONT_SCALE) { Text(text, maxLines = 1) }
}

@Composable
internal fun LimitedFontScale(maxScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val limited = Density(density.density, density.fontScale.coerceAtMost(maxScale))
    CompositionLocalProvider(LocalDensity provides limited, content = content)
}
