package org.rainbrook.rainbrook.live

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.rainbrook.rainbrook.RainbrookApplication
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.knownLiveRows
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.*
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.*

class LiveModel(
    binding: ListBinding<LiveTabEvent, LiveTabView>,
    private val store: LiveSegmentStore,
    private val http: ListHttp,
    private val clock: () -> Long,
    private val unixSeconds: () -> Long,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    private val lifecycle: Lifecycle,
    language: StateFlow<String>,
    private var index: String? = null,
) {
    private val runner = ListRunner(binding, http, clock, scope, events, io, language)
    val views = runner.views
    private val optionsState = MutableStateFlow<NodeOptionsState>(NodeOptionsState.Known)
    val options = optionsState.asStateFlow()
    private var nodeOptions: NodeOptionsModel? = null
    private var opened = false
    private var filterReady = index == null
    private var reload = false
    private var feeds: List<String> = emptyList()
    private var stationFeeds: List<String> = emptyList()
    private var observation: Job? = null
    private var refresh: Job? = null
    private var filter = noSavedFilter
    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> runner.pause()
            Lifecycle.Event.ON_START -> runner.resume()
            else -> Unit
        }
    }

    init {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) runner.pause()
        lifecycle.addObserver(observer)
        if (filterReady) runner.send(LiveTabEvent.Filter(filter))
    }

    fun open(feeds: List<String>) {
        if (opened) return
        opened = true
        this.feeds = feeds
        if (filterReady) sendOpen()
    }

    private fun sendOpen() {
        refresh?.cancel()
        runner.send({
            buildList {
                store.read()?.let { add(LiveTabEvent.Segment(it, clock().toULong(), unixSeconds())) }
                add(LiveTabEvent.Open(feeds, clock().toULong(), unixSeconds()))
            }
        })
    }

    fun hide() {
        if (!opened) return
        opened = false
        runner.send(LiveTabEvent.Closed)
    }

    /** The views, with the tab open while the flow has a collector. */
    val viewsWhileShown: Flow<LiveTabView> by lazy {
        flow {
            open(feeds)
            try { emitAll(views) } finally { hide() }
        }.shareIn(scope, SharingStarted.WhileSubscribed(), replay = 1)
    }

    fun select(segment: LiveSegment) {
        runner.send({
            store.set(segment)
            listOf(LiveTabEvent.Segment(segment, clock().toULong(), unixSeconds()))
        })
    }

    fun observe(library: StateFlow<LibraryView>, stations: StateFlow<StationListView>,
        options: StateFlow<NodeOptions?>, savedFilter: StateFlow<String>,
        showExplicit: StateFlow<Boolean> = MutableStateFlow(false), base: String? = null,
        nodeOptions: NodeOptionsModel? = null): Job {
        observation?.cancel()
        this.nodeOptions = nodeOptions
        optionsState.value = nodeOptions?.views?.value?.state ?: NodeOptionsState.Known
        if (base != null && base != index) filterReady = false
        val job = scope.launch(events) {
            if (base != null && base != index) {
                changeIndex(base)
                index = base
                reload = true
            }
            if (nodeOptions != null) launch {
                nodeOptions.views.collect { optionsState.value = it.state }
            }
            launch {
                library.map { it.followedFeeds }.distinctUntilChanged().collect { feeds ->
                    this@LiveModel.feeds = feeds
                    runner.send(LiveTabEvent.Follows(feeds, clock().toULong(), unixSeconds()))
                }
            }
            launch {
                stations.map { it.feedGuids }.distinctUntilChanged().collect {
                    stationFeeds = it
                    runner.send(LiveTabEvent.Stations(it))
                }
            }
            launch {
                combine(options, savedFilter, showExplicit) { node, text, show ->
                    if (node == null && base != null) null else catalogFilter(text, node, show)
                }.filterNotNull().distinctUntilChanged().collect { value ->
                    val changed = value != filter
                    filter = value
                    val ready = filterReady
                    filterReady = true
                    if (changed || !ready) runner.send(LiveTabEvent.Filter(value))
                    if (!ready && (opened || reload)) {
                        reload = false
                        sendOpen()
                        if (!opened) closeAfterRead()
                    }
                }
            }
        }
        observation = job
        return job
    }

    fun add(row: LiveTabRow, stations: StationsModel, onError: (StationError) -> Unit = {}, after: () -> Unit = {}) {
        stations.send(StationEvent.AddFeed(UUID.randomUUID().toString(), row.feedGuid, row.group,
            row.id, row.showTitle, row.imageUrl), onError) { after() }
    }

    fun retry() {
        if (options.value is NodeOptionsState.Failed) nodeOptions?.open()
        else if (filterReady) runner.send(LiveTabEvent.Open(feeds, clock().toULong(), unixSeconds()))
    }

    fun close() {
        observation?.cancel()
        refresh?.cancel()
        lifecycle.removeObserver(observer)
        runner.close()
    }

    private suspend fun changeIndex(index: String) {
        refresh?.cancel()
        runner.replace(http) {
            val binding = LiveTabBinding(LiveTabList(index), unixSeconds)
            binding to buildList {
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) add(binding.paused())
                add(LiveTabEvent.Stations(stationFeeds))
                add(LiveTabEvent.Segment(store.read() ?: views.value.segment, clock().toULong(), unixSeconds()))
            }
        }
    }

    private fun closeAfterRead() {
        refresh = scope.launch(events) {
            views.first { view ->
                val podcastsRead = view.podcasts.readAtMs != null || view.podcasts.note != null
                podcastsRead && when (view.segment) {
                    LiveSegment.MY_STATIONS -> view.readAtMs != null
                    LiveSegment.MUSIC -> view.music.readAtMs != null
                    LiveSegment.PODCASTS -> true
                }
            }
            if (!opened) runner.send(LiveTabEvent.Closed)
        }
    }

    companion object {
        lateinit var shared: LiveModel
            private set

        /**
         * The model of the **Live** section of an artist page (Rainbrook ADR 0058 item 34). It is not [shared], because
         * a read of the followed items there would change the segment that the Live tab shows.
         */
        lateinit var artistPages: LiveModel
            private set

        internal fun knownLiveRows(): List<LiveTabRow>? =
            if (::shared.isInitialized) knownLiveRows(shared.views.value, PlaybackCenter.lastSource) else null

        fun initialize(context: Context) {
            if (::shared.isInitialized) return
            val unixSeconds = { System.currentTimeMillis() / 1000 }
            val app = context.applicationContext as RainbrookApplication
            val node = app.node
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            val index = node.index
            fun model(store: LiveSegmentStore) = LiveModel(LiveTabBinding(LiveTabList(index), unixSeconds),
                store, listHttp(HttpUrlConnectionTransport()), SystemClock::elapsedRealtime, unixSeconds, scope,
                Dispatchers.Main.immediate, Dispatchers.IO, ProcessLifecycleOwner.get().lifecycle, app.labelLanguage.tag, index)
            artistPages = model(MyStationsSegment)
            shared = model(LiveSegmentStore.create(context))
            scope.launch {
                app.nodeOptions.model.collect { options ->
                    listOf(shared, artistPages).forEach {
                        it.observe(app.libraryContent.views, StationsModel.shared.views, options.options, app.savedFilter.text,
                            app.savedFilter.showExplicit, options.base, options)
                    }
                }
            }
        }
    }
}

internal val LiveTabRow.showTitle: String
    get() = feedTitle ?: title
