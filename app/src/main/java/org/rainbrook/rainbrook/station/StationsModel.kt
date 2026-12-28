package org.rainbrook.rainbrook.station

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.saveable.listSaver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.RainbrookApplication
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.*
import uniffi.musicindex_ffi.*

/** The runner serializes station commands and the results of HTTP requests. */
class StationsModel(
    private var list: StationList,
    private val store: StationStore,
    private val http: ListHttp,
    private val clock: () -> Long,
    scope: CoroutineScope,
    events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    private val language: StateFlow<String>,
    private val unixSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    private var completion: ((StationResult) -> Unit)? = null
    private var pendingPlay: Pair<String, (StationPlay) -> Unit>? = null
    private var shown = false
    private fun binding() = StationListBinding(list, store, clock, unixSeconds, language) { event, result ->
        result.play?.let { play ->
            pendingPlay?.takeIf { it.first == play.id }?.let { pending ->
                pendingPlay = null
                pending.second(play)
                closeWhenHidden()
            }
        }
        val pending = pendingPlay
        if (pending != null && (event is StationEvent.Response || event is StationEvent.NetworkFailed ||
                event is StationEvent.Delete)) {
            val row = list.view(language.value).rows.find { it.id == pending.first }
            if (row == null || row.state == StationState.OffAir || row.state is StationState.Failed) {
                pendingPlay = null
                closeWhenHidden()
            }
        }
        completion?.invoke(result)
    }
    private val runner = ListRunner(binding(), http, clock, scope, events, io, language)
    val views = runner.views
    val selected: StationRow? get() = views.value.rows.find { it.id == views.value.selected }

    fun send(event: StationEvent, onError: (StationError) -> Unit = {}, after: (StationResult) -> Unit = {}) {
        runner.send({
            completion = { result ->
                result.error?.let(onError)
                after(result)
            }
            listOf(event)
        }) { _, _ -> completion = null }
    }

    /** The station list shows. Open starts the feed reads again after a Close. */
    fun open(): Unit = runner.send({ shown = true; listOf(StationEvent.Open(clock().toULong(), unixSeconds())) })

    /** The station list leaves the screen. A play that waits keeps its read until it ends. */
    fun leave(): Unit = runner.send({ shown = false; closeEvents() })

    // Close ends each pending read and retry wait of the list (musicindex-lib api task 042).
    private fun closeEvents(): List<StationEvent> =
        if (!shown && pendingPlay == null) listOf(StationEvent.Close) else emptyList()

    private fun closeWhenHidden(): Unit = runner.send({ closeEvents() })

    fun play(id: String, onPlay: (StationPlay) -> Unit, select: Boolean = false) {
        runner.send({
            pendingPlay = id to onPlay
            buildList {
                if (select) add(StationEvent.Select(id))
                add(StationEvent.Play(id, clock().toULong(), unixSeconds()))
            }
        })
    }

    /** A Play that waits for its feed does not start after this (Rainbrook ADR 0029 Decision 3). */
    fun cancelPlay(): Unit = runner.send({ pendingPlay = null; closeEvents() })

    fun close() = runner.close { pendingPlay = null; completion = null }

    private suspend fun changeIndex(index: String) = runner.replace(http) {
        store.save(list, language.value)
        list = store.load(index, language.value)
        binding() to buildList {
            if (shown) add(StationEvent.Open(clock().toULong(), unixSeconds()))
            pendingPlay?.let { add(StationEvent.Play(it.first, clock().toULong(), unixSeconds())) }
        }
    }

    companion object {
        lateinit var shared: StationsModel
            private set
        fun initialize(context: Context) {
            if (::shared.isInitialized) return
            val store = StationStore.create(context)
            val app = context.applicationContext as RainbrookApplication
            val node = app.node
            val language = app.labelLanguage.tag
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            var index = node.index
            shared = StationsModel(store.load(index, language.value), store,
                listHttp(HttpUrlConnectionTransport()), SystemClock::elapsedRealtime,
                scope, Dispatchers.Main.immediate, Dispatchers.IO, language)
            scope.launch {
                node.services.map { it.index }.distinctUntilChanged().collect {
                    if (index != it) {
                        shared.changeIndex(it)
                        index = it
                    }
                }
            }
        }
    }
}


internal val StationErrorSaver = listSaver<StationError?, String>(
    save = { error ->
        when (error) {
            is StationError.Stream -> listOf("stream", error.error.name)
            is StationError.AlternateStream -> listOf("alternate", error.error.name)
            StationError.SameStreams -> listOf("same")
            StationError.TrackInfo -> listOf("track_info")
            StationError.ListFull -> listOf("full")
            null -> emptyList()
        }
    },
    restore = { saved ->
        when (saved.firstOrNull()) {
            "stream" -> StationError.Stream(AddressError.valueOf(saved[1]))
            "alternate" -> StationError.AlternateStream(AddressError.valueOf(saved[1]))
            "same" -> StationError.SameStreams
            "track_info" -> StationError.TrackInfo
            "full" -> StationError.ListFull
            else -> null
        }
    },
)
