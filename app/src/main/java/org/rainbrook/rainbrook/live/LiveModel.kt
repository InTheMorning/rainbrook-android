package org.rainbrook.rainbrook.live

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.*
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.*

class LiveModel(
    binding: ListBinding<LiveTabEvent, LiveTabView>,
    private val store: LiveSegmentStore,
    http: ListHttp,
    private val clock: () -> Long,
    private val unixSeconds: () -> Long,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    private val lifecycle: Lifecycle,
) {
    private val runner = ListRunner(binding, http, clock, scope, events, io)
    val views = runner.views
    private var opened = false
    private var feeds: List<String> = emptyList()
    private var follows: List<Follow> = emptyList()
    private var observation: Job? = null
    private var filter: ListFilter? = null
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
    }

    fun open(feeds: List<String>, follows: List<Follow>) {
        if (opened) return
        opened = true
        this.feeds = feeds
        this.follows = follows
        runner.send({
            buildList {
                store.read()?.let { add(LiveTabEvent.Segment(it, clock().toULong(), unixSeconds())) }
                add(LiveTabEvent.Open(feeds, artistKeys(follows), clock().toULong(), unixSeconds()))
            }
        })
    }

    fun hide() {
        if (!opened) return
        opened = false
        runner.send(LiveTabEvent.Closed)
    }

    fun select(segment: LiveSegment) {
        runner.send({
            store.set(segment)
            listOf(LiveTabEvent.Segment(segment, clock().toULong(), unixSeconds()))
        })
    }

    fun observe(library: StateFlow<LibraryView>, stations: StateFlow<StationListView>,
        options: StateFlow<NodeOptions?>, savedFilter: StateFlow<String>): Job {
        observation?.cancel()
        val job = scope.launch(events) {
            launch {
                library.map { it.followedFeeds to it.follows }.distinctUntilChanged().collect { (feeds, follows) ->
                    this@LiveModel.feeds = feeds
                    this@LiveModel.follows = follows
                    runner.send(LiveTabEvent.Follows(feeds, artistKeys(follows), clock().toULong(), unixSeconds()))
                }
            }
            launch {
                stations.map { it.feedGuids }.distinctUntilChanged().collect {
                    runner.send(LiveTabEvent.Stations(it))
                }
            }
            launch {
                combine(options, savedFilter) { node, text -> node?.let { catalogFilter(text, it) } }
                    .distinctUntilChanged().collect { value ->
                        if (value != filter) {
                            filter = value
                            runner.send(LiveTabEvent.Filter(value))
                        }
                    }
            }
        }
        observation = job
        return job
    }

    fun add(row: LiveTabRow, stations: StationsModel, onError: (String) -> Unit = {}, after: () -> Unit = {}) {
        stations.send(StationEvent.AddFeed(UUID.randomUUID().toString(), row.feedGuid, row.group,
            row.id, row.title, row.imageUrl), onError) { after() }
    }

    fun retry() = runner.send({
        listOf(LiveTabEvent.Open(feeds, artistKeys(follows), clock().toULong(), unixSeconds()))
    })

    fun close() {
        observation?.cancel()
        lifecycle.removeObserver(observer)
        runner.close()
    }

    private fun artistKeys(follows: List<Follow>) = follows.filter { it.kind == FollowKind.ARTIST_NAME }.map { it.key }

    companion object {
        lateinit var shared: LiveModel
            private set
        fun initialize(context: Context) {
            if (::shared.isInitialized) return
            val unixSeconds = { System.currentTimeMillis() / 1000 }
            shared = LiveModel(LiveTabBinding(LiveTabList(NODE_BASE_URL), unixSeconds),
                LiveSegmentStore.create(context), listHttp(HttpUrlConnectionTransport()), SystemClock::elapsedRealtime,
                unixSeconds, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
                Dispatchers.Main.immediate, Dispatchers.IO, ProcessLifecycleOwner.get().lifecycle)
        }
    }
}
