package org.rainbrook.rainbrook.search

import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import org.rainbrook.rainbrook.relay.Abort
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.relay.RelayTransport
import uniffi.musicindex_ffi.*

typealias ListHttp = (url: String, body: String?, abort: Abort) -> HttpResult

/** The time limit of a full index request (musicindex ADR 0125 R-API-4 item 3). */
const val INDEX_TIMEOUT_MS = 15_000L

private val requests = Executors.newCachedThreadPool { task -> Thread(task, "index-request").apply { isDaemon = true } }

/**
 * The connect and read timeouts of a connection start again for each address and each read. So a separate thread does
 * the request, and the caller stops the wait at the time limit.
 */
fun listHttp(transport: RelayTransport, timeoutMs: Long = INDEX_TIMEOUT_MS): ListHttp = { url, body, abort ->
    val seconds = timeoutMs / 1000.0
    val request = requests.submit(Callable {
        if (body == null) transport.get(url, "application/json", seconds, abort)
        else transport.post(url, body.toByteArray(Charsets.UTF_8), seconds, abort, "application/json")
    })
    try {
        request.get(timeoutMs, TimeUnit.MILLISECONDS)
    } catch (_: TimeoutException) {
        // A disconnect can block, so the caller does not wait for it.
        requests.execute(abort::abort)
        throw SocketTimeoutException("The index request had no full answer in $timeoutMs ms")
    } catch (error: ExecutionException) {
        throw error.cause ?: error
    }
}

/** The row at a list edge when the screen showed the edge. With no row, `row` is null. */
class ListEdge(val row: String?)

class RowNeed(val end: ListEdge?, val start: ListEdge? = null, val scope: SearchListScope? = null, val rows: Int = 0)

class ListRunner<E, V>(
    private var list: ListBinding<E, V>,
    private var http: ListHttp,
    private val clock: () -> Long,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
    private val language: StateFlow<String>,
) {
    private var viewLanguage = language.value
    private var viewRevision = list.viewRevision()
    private val state = MutableStateFlow(list.view(viewLanguage))
    val views: StateFlow<V> = state.asStateFlow()
    private val closed = AtomicBoolean(false)
    private val jobs = mutableMapOf<Job, Abort?>()
    // Only the events dispatcher uses this value.
    private var need: RowNeed? = null

    private val languageUpdates = scope.launch(events) {
        language.collect {
            if (!closed.get()) currentView()
        }
    }

    fun send(event: E) = sendFrom(null, event)

    private fun sendFrom(source: ListBinding<E, V>?, event: E) {
        scope.launch(events) {
            if (closed.get() || (source != null && source !== list)) return@launch
            sendNow(event)
        }
    }

    /** Call from the events dispatcher. The binding applies the input before this call returns. */
    internal fun sendNow(event: E) {
        if (closed.get()) return
        val effects = list.update(event)
        if (list.isClosed(event)) cancelJobs()
        effects.forEach(::perform)
        loadNeeded()
    }

    fun send(build: (V) -> List<E>, after: (V, V) -> Unit = { _, _ -> }) {
        scope.launch(events) {
            if (closed.get()) return@launch
            val before = currentView()
            val batch = build(before)
            val effects = list.update(batch)
            if (batch.any(list::isClosed)) cancelJobs()
            effects.forEach(::perform)
            after(before, loadNeeded())
        }
    }

    suspend fun dispatch(build: (V) -> List<E>): Unit = withContext(events) {
        if (closed.get()) return@withContext
        list.update(build(currentView())).forEach(::perform)
        loadNeeded()
    }

    /** Reads the binding object on the events dispatcher. A closed list gives null. */
    suspend fun <T> read(get: () -> T?): T? = withContext(events) { if (closed.get()) null else get() }

    suspend fun replace(http: ListHttp, build: () -> Pair<ListBinding<E, V>, List<E>>): Unit = withContext(events) {
        if (closed.get()) return@withContext
        val (replacement, initial) = build()
        cancelJobs()
        need = null
        list.close()
        list = replacement
        this@ListRunner.http = http
        list.update(initial).forEach(::perform)
        loadNeeded(forceView = true)
    }

    /** Loads pages until the need ends. A subsequent need replaces this one. */
    fun need(value: RowNeed) {
        scope.launch(events) {
            if (closed.get()) return@launch
            need = value
            loadNeeded()
        }
    }

    /** Removes the need, unless a subsequent need replaced it. */
    fun release(value: RowNeed) {
        scope.launch(events) { if (need === value) need = null }
    }

    // The views flow can skip a view, so the runner examines the need after each event and not in a collector.
    private fun loadNeeded(forceView: Boolean = false): V {
        need?.let(list::next)?.let { list.update(it).forEach(::perform) }
        val tag = language.value
        val revision = list.viewRevision()
        if (!forceView && revision != null && revision == viewRevision && tag == viewLanguage) return state.value
        return publishView(tag, revision)
    }

    private fun currentView(): V {
        val tag = language.value
        return if (viewLanguage == tag) state.value else publishView(tag, list.viewRevision())
    }

    private fun publishView(tag: String, revision: ULong?): V {
        val view = list.view(tag)
        viewLanguage = tag
        viewRevision = revision
        state.value = view
        return view
    }

    fun pause() = send({ listOf(list.paused()) })
    fun resume() = send({ listOf(list.resumed(clock().toULong())) })

    private fun perform(effect: ListEffect) {
        val source = list
        val request = http
        val abort = if (effect is ListEffect.Send) Abort() else null
        val job = scope.launch(events, start = CoroutineStart.LAZY) {
            when (effect) {
                is ListEffect.Send -> {
                    try {
                        val result = suspendCancellableCoroutine<HttpResult> { continuation ->
                            val worker = scope.launch(io) {
                                try {
                                    continuation.resume(runInterruptible { request(effect.url, effect.body, abort!!) })
                                } catch (error: Exception) {
                                    continuation.resumeWithException(error)
                                }
                            }
                            continuation.invokeOnCancellation { abort!!.abort(); worker.cancel() }
                        }
                        ensureActive()
                        sendFrom(source, source.response(effect.request, result.status.toUShort(), result.retryAfter,
                            result.body, clock().toULong()))
                    } catch (_: IOException) {
                        ensureActive()
                        sendFrom(source, source.networkFailed(effect.request))
                    } finally {
                        abort!!.abort()
                    }
                }
                is ListEffect.WakeAt -> {
                    val now = clock().toULong()
                    val wait = if (effect.atMs > now) effect.atMs - now else 0uL
                    delay(wait.coerceAtMost(Long.MAX_VALUE.toULong()).toLong())
                    sendFrom(source, source.clock(clock().toULong()))
                }
            }
        }
        jobs[job] = abort
        job.invokeOnCompletion { scope.launch(events) { jobs.remove(job) } }
        job.start()
    }

    private fun cancelJobs() {
        val pending = jobs.toList()
        jobs.clear()
        pending.forEach { (job, abort) -> job.cancel(); abort?.abort() }
    }

    fun close(after: () -> Unit = {}) {
        if (!closed.compareAndSet(false, true)) return
        languageUpdates.cancel()
        // This scope must also close when the owner scope has been canceled.
        scope.launch(events + NonCancellable) {
            cancelJobs()
            list.close()
            after()
        }
    }
}

interface ListBinding<E, V> {
    fun next(need: RowNeed): E? = null
    fun update(batch: List<E>): List<ListEffect> = batch.flatMap(::update)
    fun update(event: E): List<ListEffect>
    fun viewRevision(): ULong? = null
    fun view(language: String): V
    fun close()
    fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong): E
    fun networkFailed(request: ULong): E
    fun clock(nowMs: ULong): E
    fun paused(): E
    fun resumed(nowMs: ULong): E
    fun isClosed(event: E): Boolean
}

class SearchListBinding(private val list: SearchList) : ListBinding<SearchListEvent, SearchListView> {
    override fun next(need: RowNeed): SearchListEvent? {
        val scope = need.scope ?: return null
        return need.end?.let { if (list.needsMore(scope, it.row, need.rows.toUInt())) SearchListEvent.LoadMore(scope) else null }
    }
    override fun update(event: SearchListEvent) = list.update(event)
    override fun view(language: String) = list.view(language)
    override fun close() = list.close()
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        SearchListEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = SearchListEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = SearchListEvent.Clock(nowMs)
    override fun paused() = SearchListEvent.AppPaused
    override fun resumed(nowMs: ULong) = SearchListEvent.AppResumed(nowMs)
    override fun isClosed(event: SearchListEvent) = event == SearchListEvent.Closed
}

class RecentFeedsBinding(private val list: RecentFeedsList) : ListBinding<RecentFeedsEvent, RecentFeedsView> {
    override fun next(need: RowNeed): RecentFeedsEvent? {
        if (need.end?.let { list.needsMore(it.row) } == true) return RecentFeedsEvent.LoadMore
        return null
    }
    override fun update(event: RecentFeedsEvent) = list.update(event)
    override fun view(language: String) = list.view(language)
    override fun close() = list.close()
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        RecentFeedsEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = RecentFeedsEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = RecentFeedsEvent.Clock(nowMs)
    override fun paused() = RecentFeedsEvent.AppPaused
    override fun resumed(nowMs: ULong) = RecentFeedsEvent.AppResumed(nowMs)
    override fun isClosed(event: RecentFeedsEvent) = event == RecentFeedsEvent.Closed
}

class ArtistNamesBinding(private val list: ArtistNamesList) : ListBinding<ArtistNamesEvent, ArtistNamesView> {
    override fun update(event: ArtistNamesEvent) = list.update(event)
    override fun view(language: String) = list.view(language)
    override fun close() = list.close()
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        ArtistNamesEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = ArtistNamesEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = ArtistNamesEvent.Clock(nowMs)
    override fun paused() = ArtistNamesEvent.AppPaused
    override fun resumed(nowMs: ULong) = ArtistNamesEvent.AppResumed(nowMs)
    override fun isClosed(event: ArtistNamesEvent) = event == ArtistNamesEvent.Closed
}

class FeedPageBinding(
    private val page: FeedPage,
    private val unixSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) : ListBinding<FeedPageEvent, FeedPageView> {
    override fun update(event: FeedPageEvent) = page.update(event)
    override fun view(language: String) = page.view(language)
    override fun close() = page.close()
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        FeedPageEvent.Response(request, status, retryAfter, body, nowMs, unixSeconds())
    override fun networkFailed(request: ULong) = FeedPageEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = FeedPageEvent.Clock(nowMs, unixSeconds())
    override fun paused() = FeedPageEvent.AppPaused
    override fun resumed(nowMs: ULong) = FeedPageEvent.AppResumed(nowMs, unixSeconds())
    override fun isClosed(event: FeedPageEvent) = event == FeedPageEvent.Closed
}

class TrackInformationBinding(private val information: TrackInformation) :
    ListBinding<TrackInformationEvent, TrackInformationView> {
    override fun update(event: TrackInformationEvent) = information.update(event)
    override fun view(language: String) = information.view(language)
    override fun close() {
        information.update(TrackInformationEvent.Closed)
        information.close()
    }
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        TrackInformationEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = TrackInformationEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = TrackInformationEvent.Clock(nowMs)
    override fun paused() = TrackInformationEvent.AppPaused
    override fun resumed(nowMs: ULong) = TrackInformationEvent.AppResumed(nowMs)
    override fun isClosed(event: TrackInformationEvent) = event == TrackInformationEvent.Closed
}

class LibraryBinding(
    private val model: LibraryModel,
    private val files: org.rainbrook.rainbrook.library.LibraryFiles,
    private val unixSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
    private val timeZone: () -> ZoneId = ZoneId::systemDefault,
    private val download: (List<LibraryTrack>) -> Unit = {},
) : ListBinding<LibraryEvent, LibraryView> {
    override fun update(event: LibraryEvent) = update(listOf(event))
    override fun update(batch: List<LibraryEvent>): List<ListEffect> = buildList {
        var library: ByteArray? = null
        var follows: ByteArray? = null
        val downloads = mutableListOf<List<LibraryTrack>>()
        batch.forEach { event ->
            model.update(event).forEach { effect ->
                when (effect) {
                    is LibraryEffect.Download -> downloads.add(effect.tracks)
                    is LibraryEffect.SaveLibrary -> library = effect.json
                    is LibraryEffect.SaveFollows -> follows = effect.json
                    is LibraryEffect.Send -> add(ListEffect.Send(effect.request, effect.url, null))
                    is LibraryEffect.WakeAt -> add(ListEffect.WakeAt(effect.atMs))
                }
            }
        }
        library?.let(files::saveLibrary)
        follows?.let(files::saveFollows)
        downloads.forEach(download)
    }
    override fun viewRevision() = model.viewRevision()
    override fun view(language: String) = model.view(language)
    override fun close() = model.close()
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        LibraryEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = LibraryEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong): LibraryEvent.Clock {
        val now = unixSeconds()
        val zone = timeZone()
        val dayStart = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toEpochSecond()
        return LibraryEvent.Clock(nowMs, now, dayStart)
    }
    override fun paused() = LibraryEvent.AppPaused
    override fun resumed(nowMs: ULong) = LibraryEvent.AppResumed
    override fun isClosed(event: LibraryEvent) = event == LibraryEvent.Closed
}

class ArtistBrowseBinding(private val list: ArtistBrowseList) : ListBinding<ArtistBrowseEvent, ArtistBrowseView> {
    override fun next(need: RowNeed): ArtistBrowseEvent? {
        if (need.end?.let { list.needsMore(it.row) } == true) return ArtistBrowseEvent.LoadMore
        if (need.start?.let { list.needsEarlier(it.row) } == true) return ArtistBrowseEvent.LoadEarlier
        return null
    }
    override fun update(event: ArtistBrowseEvent) = list.update(event)
    override fun view(language: String) = list.view(language)
    override fun close() = list.close()
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        ArtistBrowseEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = ArtistBrowseEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = ArtistBrowseEvent.Clock(nowMs)
    override fun paused() = ArtistBrowseEvent.AppPaused
    override fun resumed(nowMs: ULong) = ArtistBrowseEvent.AppResumed(nowMs)
    override fun isClosed(event: ArtistBrowseEvent) = event == ArtistBrowseEvent.Closed
}

class RecentTracksBinding(private val list: RecentTracksList) : ListBinding<RecentTracksEvent, RecentTracksView> {
    override fun next(need: RowNeed): RecentTracksEvent? {
        if (need.end?.let { list.needsMore(it.row) } == true) return RecentTracksEvent.LoadMore
        return null
    }
    override fun update(event: RecentTracksEvent) = list.update(event)
    override fun view(language: String) = list.view(language)
    override fun close() = list.close()
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        RecentTracksEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = RecentTracksEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = RecentTracksEvent.Clock(nowMs)
    override fun paused() = RecentTracksEvent.AppPaused
    override fun resumed(nowMs: ULong) = RecentTracksEvent.AppResumed(nowMs)
    override fun isClosed(event: RecentTracksEvent) = event == RecentTracksEvent.Closed
}

class StationListBinding(
    private val list: StationList,
    private val store: org.rainbrook.rainbrook.station.StationStore,
    private val now: () -> Long,
    private val unixSeconds: () -> Long,
    private val language: StateFlow<String>,
    private val result: (StationEvent, StationResult) -> Unit,
) : ListBinding<StationEvent, StationListView> {
    override fun update(event: StationEvent): List<ListEffect> {
        val timed = when (event) {
            is StationEvent.Open -> StationEvent.Open(now().toULong(), unixSeconds())
            is StationEvent.Play -> StationEvent.Play(event.id, now().toULong(), unixSeconds())
            is StationEvent.Clock -> StationEvent.Clock(now().toULong(), unixSeconds())
            else -> event
        }
        val value = list.update(timed)
        if (value.changed) store.save(list, language.value)
        result(timed, value)
        return value.effects
    }
    override fun view(language: String) = list.view(language)
    override fun close() = list.close()
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        StationEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = StationEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = StationEvent.Clock(nowMs, unixSeconds())
    override fun paused() = StationEvent.Close
    override fun resumed(nowMs: ULong) = StationEvent.Open(nowMs, unixSeconds())
    override fun isClosed(event: StationEvent) = event == StationEvent.Close
}

class LiveTabBinding(
    private val list: LiveTabList,
    private val unixSeconds: () -> Long,
) : ListBinding<LiveTabEvent, LiveTabView> {
    override fun update(event: LiveTabEvent) = list.update(event)
    override fun view(language: String) = list.view(language)
    override fun close() { list.update(LiveTabEvent.Closed); list.close() }
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        LiveTabEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = LiveTabEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = LiveTabEvent.Clock(nowMs, unixSeconds())
    override fun paused() = LiveTabEvent.AppPaused
    override fun resumed(nowMs: ULong) = LiveTabEvent.AppResumed(nowMs, unixSeconds())
    override fun isClosed(event: LiveTabEvent) = event == LiveTabEvent.Closed
}

class EpisodeSongsBinding(private val songs: EpisodeSongs) : ListBinding<EpisodeSongsEvent, Long> {
    private var revision = 0L

    override fun update(event: EpisodeSongsEvent): List<ListEffect> {
        val effects = songs.update(event)
        if (event !is EpisodeSongsEvent.Position) revision++
        return effects
    }

    override fun view(language: String) = revision
    override fun close() = songs.close()
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        EpisodeSongsEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = EpisodeSongsEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = EpisodeSongsEvent.Clock(nowMs)
    override fun paused() = EpisodeSongsEvent.AppPaused
    override fun resumed(nowMs: ULong) = EpisodeSongsEvent.AppResumed(nowMs)
    override fun isClosed(event: EpisodeSongsEvent) = false
}

class NodeOptionsBinding(private val read: NodeOptionsRead) : ListBinding<NodeOptionsEvent, NodeOptionsView> {
    override fun update(event: NodeOptionsEvent) = read.update(event)
    override fun view(language: String) = read.view(language)
    override fun close() = read.close()
    override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
        NodeOptionsEvent.Response(request, status, retryAfter, body, nowMs)
    override fun networkFailed(request: ULong) = NodeOptionsEvent.NetworkFailed(request)
    override fun clock(nowMs: ULong) = NodeOptionsEvent.Clock(nowMs)
    override fun paused() = NodeOptionsEvent.AppPaused
    override fun resumed(nowMs: ULong) = NodeOptionsEvent.AppResumed(nowMs)
    override fun isClosed(event: NodeOptionsEvent) = event == NodeOptionsEvent.Closed
}
