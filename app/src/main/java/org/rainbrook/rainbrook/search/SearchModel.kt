package org.rainbrook.rainbrook.search

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.library.defaultListSelections
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import uniffi.musicindex_ffi.*

class SearchModel(
    http: ListHttp,
    private val clock: () -> Long,
    private val events: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
    // The app supplies the process lifecycle. Tests supply a LifecycleRegistry.
    @SuppressLint("StaticFieldLeak") private val lifecycle: Lifecycle,
    private val onLibrarySearch: (String) -> Unit = {},
    private val savedFilter: StateFlow<String> = MutableStateFlow(""),
    private val base: String = defaultNode(),
    private val fieldNames: (LibraryNameField, String) -> Flow<List<LibraryNameRow>> = { _, _ -> flowOf(emptyList()) },
    private val language: StateFlow<String>,
    private val optionsModel: NodeOptionsModel,
    private val showExplicit: StateFlow<Boolean> = MutableStateFlow(false),
    private val selections: StateFlow<ListSelections> = defaultListSelections(),
) : ViewModel() {
    companion object {
        fun create(savedFilter: SavedFilterStore, nodeOptions: NodeOptionsModel, language: StateFlow<String>, onLibrarySearch: (String) -> Unit,
            fieldNames: (LibraryNameField, String) -> Flow<List<LibraryNameRow>>,
            selections: StateFlow<ListSelections>,
        ): SearchModel {
            val transport = HttpUrlConnectionTransport()
            return SearchModel(listHttp(transport),
                SystemClock::elapsedRealtime, Dispatchers.Default.limitedParallelism(1), Dispatchers.IO,
                ProcessLifecycleOwner.get().lifecycle, onLibrarySearch, savedFilter.text, nodeOptions.base, fieldNames, language, nodeOptions, savedFilter.showExplicit, selections)
        }
    }

    private val indexHttp = http
    private val defaults = nodeOptions(0u, ByteArray(0))
    val options = optionsModel.options
    val optionsView = optionsModel.views
    fun retryOptions() = optionsModel.open()
    private var runner: ListRunner<SearchListEvent, SearchListView>? = null
    private val pending = ArrayDeque<SearchListEvent>()
    private var rowNeed: RowNeed? = null
    // musicindex ADR 0169 R-SINGLES-4: the kind of the browse tab Releases. The crate gives the groups only with a kind.
    private var releaseFilter = ReleaseFilter.ALL
    private val recentList = RecentFeedsList(base)
    private val recentRunner = ListRunner(RecentFeedsBinding(recentList), indexHttp, clock,
        viewModelScope, events, io, language)
    private val tracksRunner = ListRunner(RecentTracksBinding(RecentTracksList(base)), indexHttp, clock,
        viewModelScope, events, io, language)
    val tracks = tracksRunner.views
    // musicindex ADR 0149 R-PODSEARCH-4: the browse tab Podcasts reads the recent shows in the group podcast.
    private val podcastsRunner = ListRunner(RecentFeedsBinding(RecentFeedsList(base)), indexHttp, clock,
        viewModelScope, events, io, language)
    val podcasts = podcastsRunner.views
    private var podcastsOpened = false
    private var podcastsFilter: ListFilter? = null
    private var tracksOpened = false
    private var tracksFilter: ListFilter? = null
    private val tabsState = MutableStateFlow<List<BrowseTab>>(org.rainbrook.rainbrook.search.browseTabs(null))
    val browseTabs: StateFlow<List<BrowseTab>> = tabsState.asStateFlow()
    private var namesRunner: ListRunner<ArtistNamesEvent, ArtistNamesView>? = null
    private val browseInitiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    private val artistBrowsers = mapOf(
        BrowseTab.ARTISTS to ArtistBrowseModel(base, indexHttp, clock, viewModelScope, events, io, language,
            browseInitiallyPaused, PhoneList.BROWSE_ARTISTS, selections),
        BrowseTab.BACKSTAGE to ArtistBrowseModel(base, indexHttp, clock, viewModelScope, events, io, language,
            browseInitiallyPaused, PhoneList.BROWSE_BACKSTAGE, selections),
    )
    fun artistBrowser(tab: BrowseTab): ArtistBrowseModel? = artistBrowsers[tab]

    private val browseState = MutableStateFlow(tabsState.value.first())
    val browseTab = browseState.asStateFlow()
    val browseFilter = savedFilter
    private var recentFilter: ListFilter? = null
    val recent = recentRunner.views
    private val namesState = MutableStateFlow<Pair<SearchNameRequest, ArtistNamesView>?>(null)
    val names = namesState.asStateFlow()
    private val libraryNamesState = MutableStateFlow<Pair<SearchNameRequest, List<LibraryNameRow>>?>(null)
    val libraryNames = libraryNamesState.asStateFlow()
    private val textState = MutableStateFlow("")
    val text = textState.asStateFlow()
    private var cursor = 0
    private val fieldsState = MutableStateFlow(fieldListRows("", 0u, SearchLibrary.ABSENT, defaults.list.plan, language.value))
    val fields = fieldsState.asStateFlow()
    private val delayState = MutableStateFlow(false)
    val typingDelay = delayState.asStateFlow()
    private val openedState = MutableStateFlow<String?>(null)
    val openedText = openedState.asStateFlow()
    private fun firstView() = SearchList(base, defaults.list).use { it.view(language.value) }
    private val viewState = MutableStateFlow(firstView())
    val views = viewState.asStateFlow()
    private var typing: Job? = null
    private var naming: Job? = null
    private var namesRequest: SearchNameRequest? = null
    private var libraryNaming: Job? = null
    private var libraryNamesRequest: SearchNameRequest? = null
    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> {
                runner?.pause()
                recentRunner.pause()
                tracksRunner.pause()
                podcastsRunner.pause()
                namesRunner?.pause()
                artistBrowsers.values.forEach(ArtistBrowseModel::pause)
            }
            Lifecycle.Event.ON_START -> {
                runner?.resume()
                recentRunner.resume()
                tracksRunner.resume()
                podcastsRunner.resume()
                namesRunner?.resume()
                artistBrowsers.values.forEach(ArtistBrowseModel::resume)
            }
            else -> Unit
        }
    }

    init {
        viewModelScope.launch {
            language.collect {
                updateFields()
                if (runner == null) viewState.value = firstView()
            }
        }
        if (browseInitiallyPaused) {
            recentRunner.pause()
            tracksRunner.pause()
            podcastsRunner.pause()
        }
        lifecycle.addObserver(observer)
        viewModelScope.launch {
            val loaded = options.filterNotNull().first()
            tabsState.value = org.rainbrook.rainbrook.search.browseTabs(loaded)
            browseState.value = shownBrowseTab(browseState.value, tabsState.value)
            updateFields()
            updateNames()
            val current = ListRunner(SearchListBinding(SearchList(base, loaded.list)), indexHttp, clock,
                viewModelScope, events, io, language)
            runner = current
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) current.pause()
            var lastSent = catalogFilter(savedFilter.value, loaded, showExplicit.value)
            sendFilter(lastSent)
            recentRunner.send({ listOf(RecentFeedsEvent.NodeOptions(loaded), RecentFeedsEvent.Lists(selections.value),
                RecentFeedsEvent.Open(releasesQuery())) })
            podcastsRunner.send({ listOf(RecentFeedsEvent.NodeOptions(loaded), RecentFeedsEvent.Lists(selections.value)) })
            if (tracksOpened) tracksRunner.send(RecentTracksEvent.Open)
            if (podcastsOpened) podcastsRunner.send(RecentFeedsEvent.Open(podcastQuery))
            artistBrowsers.values.forEach { it.configure(loaded) }
            pending.forEach(current::send)
            pending.clear()
            rowNeed?.let(current::need)
            launch {
                combine(savedFilter, showExplicit) { text, show -> catalogFilter(text, loaded, show) }
                    .distinctUntilChanged().collect { filter ->
                    if (filter != lastSent) {
                        sendFilter(filter)
                        lastSent = filter
                    }
                }
            }
            launch {
                selections.collect {
                    recentRunner.send(RecentFeedsEvent.Lists(it))
                    podcastsRunner.send(RecentFeedsEvent.Lists(it))
                }
            }
            launch {
                var configured = loaded
                options.filterNotNull().collect { updated ->
                    if (updated != configured) {
                        configured = updated
                        recentRunner.send(RecentFeedsEvent.NodeOptions(updated))
                        podcastsRunner.send(RecentFeedsEvent.NodeOptions(updated))
                        artistBrowsers.values.forEach { it.configure(updated) }
                    }
                }
            }
            current.views.collect { viewState.value = it }
        }
    }

    fun onText(value: String, cursor: Int = value.length) = change(value, cursor, false)
    fun submit(value: String) = change(value, value.length, true)

    private fun sendFilter(filter: ListFilter) {
        runner?.send(SearchListEvent.Filter(filter))
        // An unchanged filter must not open the first page of a list again.
        if (filter != recentFilter) {
            recentRunner.send(RecentFeedsEvent.Filter(filter))
            recentFilter = filter
        }
        if (filter != tracksFilter) {
            tracksRunner.send(RecentTracksEvent.Filter(filter))
            tracksFilter = filter
        }
        if (filter != podcastsFilter) {
            podcastsRunner.send(RecentFeedsEvent.Filter(filter))
            podcastsFilter = filter
        }
        namesRunner?.send(ArtistNamesEvent.Filter(if (namesRequest?.token == "host:") filter.copy(text = "") else filter))
        artistBrowsers.values.forEach { it.filter(filter) }
    }

    private fun updateFields() {
        fieldsState.value = fieldListRows(textState.value, cursor.toUInt(), SearchLibrary.ABSENT,
            (options.value ?: defaults).list.plan, language.value)
    }

    private fun updateNames(textChanged: Boolean = false) {
        val fields = fieldsState.value
        updateLibraryNames(fields.names?.takeIf { fields.error == null })
        val request = fields.names?.takeIf {
            fields.error == null && when (it.token) {
                "artist:", "release:" -> true
                "host:" -> options.value?.hostList == true
                else -> false
            }
        }
        val retryFailed = textChanged && namesState.value?.second?.state is ListState.Failed
        if (request == namesRequest && !retryFailed) return
        namesRequest = request
        naming?.cancel()
        namesRunner?.close()
        namesRunner = null
        namesState.value = null
        if (request != null) {
            naming = viewModelScope.launch {
                delay(500)
                val known = options.filterNotNull().first()
                val list = when (request.token) {
                    "release:" -> ArtistNamesList.releases(base)
                    "host:" -> ArtistNamesList.hosts(base)
                    else -> ArtistNamesList(base)
                }
                val current = ListRunner(ArtistNamesBinding(list), indexHttp, clock, viewModelScope, events, io, language)
                namesRunner = current
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) current.pause()
                current.send({
                    val filter = catalogFilter(savedFilter.value, known, showExplicit.value)
                    listOf(ArtistNamesEvent.Filter(if (request.token == "host:") filter.copy(text = "") else filter),
                        ArtistNamesEvent.Open(request.prefix))
                })
                current.views.collect { namesState.value = request to it }
            }
        }
    }

    private fun updateLibraryNames(request: SearchNameRequest?) {
        val field = when (request?.token) {
            "artist:" -> LibraryNameField.ARTIST
            "release:" -> LibraryNameField.RELEASE
            else -> null
        }
        val current = request.takeIf { field != null }
        if (current == libraryNamesRequest) return
        libraryNamesRequest = current
        libraryNaming?.cancel()
        libraryNamesState.value = null
        if (current != null && field != null) {
            libraryNaming = viewModelScope.launch {
                fieldNames(field, current.prefix).collect { rows ->
                    currentCoroutineContext().ensureActive()
                    libraryNamesState.value = current to rows
                }
            }
        }
    }

    fun applyRow(choice: SearchFieldChoice): SearchTextEdit? {
        val edit = applyFieldRow(textState.value, cursor.toUInt(), choice) ?: return null
        onText(edit.text, edit.cursor.toInt())
        return edit
    }

    private fun change(value: String, position: Int, submit: Boolean) {
        val textChanged = value != textState.value
        if (!submit && !textChanged && position == cursor) return
        textState.value = value
        cursor = position
        updateFields()
        updateNames(textChanged)
        onLibrarySearch(value)
        typing?.cancel()
        delayState.value = false
        val query = value.trim()
        if (query.isEmpty()) {
            if (openedState.value != null) {
                openedState.value = null
                send(SearchListEvent.Closed)
            }
        } else if (submit || query != openedState.value) {
            if (submit) open(query) else {
                delayState.value = true
                typing = viewModelScope.launch { delay(500); open(query) }
            }
        }
    }

    private fun send(event: SearchListEvent) {
        val current = runner
        if (current == null) pending.addLast(event) else current.send(event)
    }

    private fun open(query: String) {
        send(SearchListEvent.Open(query))
        openedState.value = query
        delayState.value = false
    }

    fun selectBrowse(tab: BrowseTab) {
        val shown = shownBrowseTab(tab, tabsState.value)
        browseState.value = shown
        artistBrowser(shown)?.open()
        if (shown == BrowseTab.TRACKS && !tracksOpened) {
            tracksOpened = true
            if (runner != null) tracksRunner.send(RecentTracksEvent.Open)
        }
        if (shown == BrowseTab.PODCASTS && !podcastsOpened) {
            podcastsOpened = true
            if (runner != null) podcastsRunner.send(RecentFeedsEvent.Open(podcastQuery))
        }
    }

    fun retryTracks() { if (runner != null && tracksOpened) tracksRunner.send(RecentTracksEvent.Open) }
    fun needTrackRows(lastRow: String?): RowNeed {
        val need = RowNeed(ListEdge(lastRow))
        tracksRunner.need(need)
        return need
    }
    fun releaseTrackRows(need: RowNeed) = tracksRunner.release(need)

    private val podcastQuery = RecentFeedsQuery(null, null, null, MediumGroup.PODCAST)
    fun retryPodcasts() { if (runner != null && podcastsOpened) podcastsRunner.send(RecentFeedsEvent.Open(podcastQuery)) }
    fun needPodcastRows(lastRow: String?): RowNeed {
        val need = RowNeed(ListEdge(lastRow))
        podcastsRunner.need(need)
        return need
    }
    fun releasePodcastRows(need: RowNeed) = podcastsRunner.release(need)

    private fun releasesQuery() = RecentFeedsQuery(null, null, null, releases = releaseFilter)

    fun selectReleases(filter: ReleaseFilter) {
        if (filter == releaseFilter) return
        releaseFilter = filter
        if (runner != null) retryRecent()
    }

    /** The page of a group of singles, or null when the list does not have the group (musicindex ADR 0169 R-SINGLES-6). */
    suspend fun singlesPage(groupId: String, language: String): SinglesPage? =
        recentRunner.read { recentList.singlesPage(groupId, null, language) }

    fun retryRecent() { if (runner != null) recentRunner.send(RecentFeedsEvent.Open(releasesQuery())) }
    fun needRecentRows(lastRow: String?): RowNeed {
        val need = RowNeed(ListEdge(lastRow))
        recentRunner.need(need)
        return need
    }
    fun releaseRecentRows(need: RowNeed) = recentRunner.release(need)

    fun retryFailed(scope: SearchListScope?) = retry(scope) { true }

    private fun retry(scope: SearchListScope?, matches: (ListState.Failed) -> Boolean) {
        if (openedState.value != textState.value.trim()) return
        runner?.send({ view ->
            view.scopes.filter { row -> row.isShownIn(scope) && (row.state as? ListState.Failed)?.let(matches) == true }
                .map { SearchListEvent.LoadMore(it.scope) }
        })
    }

    /**
     * The return of the network is a new event, so each return sends one read after a transport error. A search also
     * needs the node options. An HTTP answer gets no new read (musicindex ADR 0125 R-API-4 item 1).
     */
    suspend fun retryWhenNetworkReturns(availability: Flow<Boolean>, scope: () -> SearchListScope?) {
        var available = true
        availability.collect { connected ->
            if (connected && !available && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                if ((optionsView.value.state as? NodeOptionsState.Failed)?.failure == ReadFailure.TRANSPORT) retryOptions()
                retry(scope()) { it.failure == ReadFailure.TRANSPORT }
            }
            available = connected
        }
    }

    fun sort(value: SearchListSort) = send(SearchListEvent.Sort(value))

    /** Keeps the last row and row count that the screen saw for this scope. */
    fun needRows(scope: SearchListScope, lastRow: String?, rows: Int): RowNeed {
        val need = RowNeed(ListEdge(lastRow), scope = scope, rows = rows)
        rowNeed = need
        runner?.need(need)
        return need
    }

    fun releaseRows(need: RowNeed) {
        if (rowNeed === need) rowNeed = null
        runner?.release(need)
    }

    override fun onCleared() {
        lifecycle.removeObserver(observer)
        runner?.close()
        recentRunner.close()
        tracksRunner.close()
        podcastsRunner.close()
        namesRunner?.close()
        artistBrowsers.values.forEach(ArtistBrowseModel::close)
    }
}
