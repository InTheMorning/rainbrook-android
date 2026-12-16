package org.rainbrook.rainbrook.station

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.*
import uniffi.musicindex_ffi.*

/** The runner serializes station commands and the results of HTTP requests. */
class StationsModel(
    private val list: StationList,
    store: StationStore,
    http: ListHttp,
    private val clock: () -> Long,
    scope: CoroutineScope,
    events: CoroutineDispatcher,
    io: CoroutineDispatcher,
) {
    private var completion: ((StationResult) -> Unit)? = null
    private var pendingPlay: Pair<String, (StationPlay) -> Unit>? = null
    private var shown = false
    private val runner = ListRunner(StationListBinding(list, store, clock) { event, result ->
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
            val row = list.view().rows.find { it.id == pending.first }
            if (row == null || row.state == StationState.OffAir || row.state is StationState.Failed) {
                pendingPlay = null
                closeWhenHidden()
            }
        }
        completion?.invoke(result)
    }, http, clock, scope, events, io)
    val views = runner.views
    val selected: StationRow? get() = views.value.rows.find { it.id == views.value.selected }

    fun send(event: StationEvent, onError: (String) -> Unit = {}, after: (StationResult) -> Unit = {}) {
        runner.send({
            completion = { result ->
                result.error?.let { onError(stationErrorText(it, "Rainbrook")) }
                after(result)
            }
            listOf(event)
        }) { _, _ -> completion = null }
    }

    /** The station list shows. Open starts the feed reads again after a Close. */
    fun open(): Unit = runner.send({ shown = true; listOf(StationEvent.Open(clock().toULong())) })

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
                add(StationEvent.Play(id, clock().toULong()))
            }
        })
    }

    fun close() = runner.close { pendingPlay = null; completion = null }

    companion object {
        lateinit var shared: StationsModel
            private set
        fun initialize(context: Context) {
            if (::shared.isInitialized) return
            val store = StationStore.create(context)
            shared = StationsModel(store.load(NODE_BASE_URL), store,
                listHttp(HttpUrlConnectionTransport()), SystemClock::elapsedRealtime,
                CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
                Dispatchers.Main.immediate, Dispatchers.IO)
        }
    }
}
