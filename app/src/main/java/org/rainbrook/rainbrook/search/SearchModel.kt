package org.rainbrook.rainbrook.search

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.rainbrook.rainbrook.relay.Abort
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import uniffi.musicindex_ffi.*

/**
 * Gives the event for the next page of `scope` when the scope has no more than `shown` rows.
 * The crate gives `canLoadMore` also after a failure, so only an idle scope continues.
 */
internal fun nextSearchPage(view: SearchListView, scope: SearchListScope, shown: Int): SearchListEvent? {
    val part = view.scopes.firstOrNull { it.scope == scope } ?: return null
    return if (part.canLoadMore && part.state == ListState.Idle && part.rows.size <= shown)
        SearchListEvent.LoadMore(scope) else null
}

internal fun nextTracksPage(view: RecentTracksView, shown: Int): RecentTracksEvent? =
    if (view.canLoadMore && view.state == ListState.Idle && view.rows.size <= shown)
        RecentTracksEvent.LoadMore else null

class SearchModel(
    http: ListHttp,
    private val clock: () -> Long,
    events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    // The app supplies the process lifecycle. Tests supply a LifecycleRegistry.
    @SuppressLint("StaticFieldLeak") private val lifecycle: Lifecycle,
    private val onLibrarySearch: (String) -> Unit = {},
    private val savedFilter: StateFlow<String> = MutableStateFlow(""),
) : ViewModel() {
    companion object {
        fun create(savedFilter: StateFlow<String>, onLibrarySearch: (String) -> Unit): SearchModel {
            val transport = HttpUrlConnectionTransport()
            return SearchModel(listHttp(transport),
                SystemClock::elapsedRealtime, Dispatchers.Default.limitedParallelism(1), Dispatchers.IO,
                ProcessLifecycleOwner.get().lifecycle, onLibrarySearch, savedFilter)
        }
    }

    private val base = "https://api.musicindex.org"
    private val defaults = nodeOptions(0u, ByteArray(0))
    private val optionsState = MutableStateFlow<NodeOptions?>(null)
    val options = optionsState.asStateFlow()
    private var runner: ListRunner<SearchListEvent, SearchListView>? = null
    private val pending = ArrayDeque<SearchListEvent>()
    private var rowNeed: RowNeed<SearchListEvent, SearchListView>? = null
    private val recentRunner = ListRunner(RecentFeedsBinding(RecentFeedsList(base)), http, clock,
        viewModelScope, events, io)
    private val tracksRunner = ListRunner(RecentTracksBinding(RecentTracksList(base)), http, clock,
        viewModelScope, events, io)
    val tracks = tracksRunner.views
    private var tracksOpened = false
    private var tracksFilter: ListFilter? = null
    private val tabsState = MutableStateFlow<List<BrowseTab>>(org.rainbrook.rainbrook.search.browseTabs(null))
    val browseTabs: StateFlow<List<BrowseTab>> = tabsState.asStateFlow()
    private val namesRunner = ListRunner(ArtistNamesBinding(ArtistNamesList(base)), http, clock,
        viewModelScope, events, io)
    val artists = ArtistBrowseModel(base, http, clock, viewModelScope, events, io,
        !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    private val browseState = MutableStateFlow(BrowseTab.Releases)
    val browseTab = browseState.asStateFlow()
    val browseFilter = savedFilter
    private var recentFilter: ListFilter? = null
    val recent = recentRunner.views
    val names = namesRunner.views
    private val namesPrefixState = MutableStateFlow<String?>(null)
    val namesPrefix = namesPrefixState.asStateFlow()
    private val textState = MutableStateFlow("")
    val text = textState.asStateFlow()
    private var cursor = 0
    private val fieldsState = MutableStateFlow(fieldListRows("", 0u, SearchLibrary.ABSENT, defaults.list.plan))
    val fields = fieldsState.asStateFlow()
    private val delayState = MutableStateFlow(false)
    val typingDelay = delayState.asStateFlow()
    private val openedState = MutableStateFlow<String?>(null)
    val openedText = openedState.asStateFlow()
    private val viewState = MutableStateFlow(SearchList(base, defaults.list).use { it.view() })
    val views = viewState.asStateFlow()
    private var typing: Job? = null
    private var naming: Job? = null
    private var namesRequest: SearchNameRequest? = null
    private val optionsAbort = Abort()
    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> {
                runner?.pause()
                recentRunner.pause()
                tracksRunner.pause()
                namesRunner.pause()
                artists.pause()
            }
            Lifecycle.Event.ON_START -> {
                runner?.resume()
                recentRunner.resume()
                tracksRunner.resume()
                namesRunner.resume()
                artists.resume()
            }
            else -> Unit
        }
    }

    init {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            recentRunner.pause()
            tracksRunner.pause()
            namesRunner.pause()
        }
        lifecycle.addObserver(observer)
        val optionsStarted = CompletableDeferred<Unit>()
        val waitForFilter = savedFilter.value.trim().isNotEmpty()
        if (!waitForFilter) recentRunner.send(RecentFeedsEvent.Filter(null))
        viewModelScope.launch {
            val loaded = withContext(io) {
                optionsStarted.complete(Unit)
                try {
                    val result = runInterruptible { http(nodeOptionsUrl(base), null, optionsAbort) }
                    nodeOptions(result.status.toUShort(), result.body)
                } catch (_: IOException) {
                    nodeOptions(0u, ByteArray(0))
                } finally {
                    optionsAbort.abort()
                }
            }
            optionsState.value = loaded
            tabsState.value = org.rainbrook.rainbrook.search.browseTabs(loaded)
            browseState.value = shownBrowseTab(browseState.value, tabsState.value)
            updateFields()
            val current = ListRunner(SearchListBinding(SearchList(base, loaded.list)), http, clock,
                viewModelScope, events, io)
            runner = current
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) current.pause()
            var lastSent = savedFilter.value
            sendFilter(lastSent, loaded)
            artists.configure(loaded)
            if (waitForFilter) recentRunner.send(RecentFeedsEvent.Open(RecentFeedsQuery(null, null, null)))
            pending.forEach(current::send)
            pending.clear()
            rowNeed?.let(current::need)
            launch {
                savedFilter.collect { text ->
                    if (text != lastSent) {
                        sendFilter(text, loaded)
                        lastSent = text
                    }
                }
            }
            current.views.collect { viewState.value = it }
        }
        viewModelScope.launch {
            optionsStarted.await()
            if (!waitForFilter) {
                recentRunner.send(RecentFeedsEvent.Open(RecentFeedsQuery(null, null, null)))
            }
        }
    }

    fun onText(value: String, cursor: Int = value.length) = change(value, cursor, false)
    fun submit(value: String) = change(value, value.length, true)

    private fun sendFilter(text: String, options: NodeOptions) {
        val filter = catalogFilter(text, options)
        runner?.send(SearchListEvent.Filter(filter))
        // The recent list can open before options load. An unchanged filter must not open its first page again.
        if (filter != recentFilter) {
            recentRunner.send(RecentFeedsEvent.Filter(filter))
            recentFilter = filter
        }
        if (filter != tracksFilter) {
            tracksRunner.send(RecentTracksEvent.Filter(filter))
            tracksFilter = filter
        }
        namesRunner.send(ArtistNamesEvent.Filter(filter))
        artists.filter(filter)
    }

    private fun updateFields() {
        fieldsState.value = fieldListRows(textState.value, cursor.toUInt(), SearchLibrary.ABSENT,
            (optionsState.value ?: defaults).list.plan)
    }

    private fun updateNames() {
        val request = fieldsState.value.names?.takeIf { it.token == "artist:" }
        // A selection or composition change keeps the same request, so the list stays open.
        if (request == namesRequest) return
        namesRequest = request
        naming?.cancel()
        // Close the current list before the rows for a new prefix can show.
        if (namesPrefixState.value != null) namesRunner.send(ArtistNamesEvent.Closed)
        namesPrefixState.value = null
        if (request != null) {
            naming = viewModelScope.launch {
                delay(500)
                namesPrefixState.value = request.prefix
                namesRunner.send(ArtistNamesEvent.Open(request.prefix))
            }
        }
    }

    fun applyRow(choice: SearchFieldChoice): SearchTextEdit? {
        val edit = applyFieldRow(textState.value, cursor.toUInt(), choice) ?: return null
        onText(edit.text, edit.cursor.toInt())
        return edit
    }

    private fun change(value: String, position: Int, submit: Boolean) {
        if (!submit && value == textState.value && position == cursor) return
        textState.value = value
        cursor = position
        updateFields()
        updateNames()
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
        if (shown == BrowseTab.Artists) artists.open()
        if (shown == BrowseTab.Tracks && !tracksOpened) {
            tracksOpened = true
            tracksRunner.send(RecentTracksEvent.Open)
        }
    }

    fun retryTracks() { if (tracksOpened) tracksRunner.send(RecentTracksEvent.Open) }
    fun needTrackRows(shown: Int): RowNeed<RecentTracksEvent, RecentTracksView> {
        val need = RowNeed<RecentTracksEvent, RecentTracksView> { nextTracksPage(it, shown) }
        tracksRunner.need(need)
        return need
    }
    fun releaseTrackRows(need: RowNeed<RecentTracksEvent, RecentTracksView>) = tracksRunner.release(need)

    fun retryRecent() = recentRunner.send(RecentFeedsEvent.Open(RecentFeedsQuery(null, null, null)))
    fun needRecentRows(shown: Int): RowNeed<RecentFeedsEvent, RecentFeedsView> {
        val need = RowNeed<RecentFeedsEvent, RecentFeedsView> {
            org.rainbrook.rainbrook.page.nextRecentPage(it, shown)
        }
        recentRunner.need(need)
        return need
    }
    fun releaseRecentRows(need: RowNeed<RecentFeedsEvent, RecentFeedsView>) = recentRunner.release(need)

    fun sort(value: SearchListSort) = send(SearchListEvent.Sort(value))

    /** The end of `scope` shows below `shown` rows. The list loads pages until the scope has more rows than that. */
    fun needRows(scope: SearchListScope, shown: Int): RowNeed<SearchListEvent, SearchListView> {
        val need = RowNeed<SearchListEvent, SearchListView> { nextSearchPage(it, scope, shown) }
        rowNeed = need
        runner?.need(need)
        return need
    }

    fun releaseRows(need: RowNeed<SearchListEvent, SearchListView>) {
        if (rowNeed === need) rowNeed = null
        runner?.release(need)
    }

    override fun onCleared() {
        lifecycle.removeObserver(observer)
        optionsAbort.abort()
        runner?.close()
        recentRunner.close()
        tracksRunner.close()
        namesRunner.close()
        artists.close()
    }
}
