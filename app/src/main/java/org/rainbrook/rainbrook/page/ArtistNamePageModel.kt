package org.rainbrook.rainbrook.page

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.rainbrook.rainbrook.library.defaultListSelections
import org.rainbrook.rainbrook.search.*
import uniffi.musicindex_ffi.*

class ArtistNamePageModel(
    key: String,
    http: ListHttp,
    options: StateFlow<NodeOptions?>,
    savedFilter: StateFlow<String>,
    artistNewest: (NodeOptions) -> Boolean,
    clock: () -> Long,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    initiallyPaused: Boolean = false,
    index: String = defaultNode(),
    language: StateFlow<String>,
    showExplicit: StateFlow<Boolean> = MutableStateFlow(false),
    private val nodeOptions: NodeOptionsModel? = null,
    selections: StateFlow<ListSelections> = defaultListSelections(),
) : OpenPage {
    private val open = RecentFeedsEvent.Open(RecentFeedsQuery(key, "music", null))
    private val runner = ListRunner(RecentFeedsBinding(RecentFeedsList(index)),
        http, clock, scope, events, io, language)
    val views = runner.views
    val optionsView = nodeOptions?.views
    private val supportedState = MutableStateFlow<Boolean?>(null)
    val supported = supportedState.asStateFlow()
    private val optionsWait: Job

    init {
        if (initiallyPaused) runner.pause()
        optionsWait = scope.launch(events) {
            val loaded = options.filterNotNull().first()
            if (!artistNewest(loaded)) {
                supportedState.value = false
                return@launch
            }
            var lastSent = catalogFilter(savedFilter.value, loaded, showExplicit.value)
            runner.send({ listOf(RecentFeedsEvent.NodeOptions(loaded), RecentFeedsEvent.Lists(selections.value),
                RecentFeedsEvent.Filter(lastSent), open) })
            launch { selections.collect { runner.send(RecentFeedsEvent.Lists(it)) } }
            launch {
                var configured = loaded
                options.filterNotNull().collect { updated ->
                    if (updated != configured) {
                        configured = updated
                        runner.send(RecentFeedsEvent.NodeOptions(updated))
                    }
                }
            }
            // The serial dispatcher opens the list before the screen can show its empty state.
            launch(events) { supportedState.value = true }
            combine(savedFilter, showExplicit) { text, show -> catalogFilter(text, loaded, show) }.collect { filter ->
                if (filter != lastSent) {
                    runner.send(RecentFeedsEvent.Filter(filter))
                    lastSent = filter
                }
            }
        }
    }

    fun retry() {
        if (optionsView?.value?.state is NodeOptionsState.Failed) nodeOptions?.open()
        else if (supported.value == true) runner.send(open)
    }

    fun needRows(lastRow: String?): RowNeed {
        val need = RowNeed(ListEdge(lastRow))
        runner.need(need)
        return need
    }

    fun releaseRows(need: RowNeed) = runner.release(need)

    /**
     * Loads each page of the list and gives all its rows, for Play and Shuffle (musicindex ADR 0166 Open Point 2).
     * It stops when the list has no more pages, cannot send a request, fails or pauses. Then it gives the rows that
     * it has. The list of the page also shows the new rows.
     */
    suspend fun allRows(pageLimitMs: Long = PAGE_LIMIT_MS): List<RecentFeedRow> {
        var need: RowNeed? = null
        try {
            var view = views.first { it.state !is ListState.Loading }
            while (view.state == ListState.Idle && view.hasMore && view.canLoadMore) {
                need?.let(runner::release)
                need = needRows(view.rows.lastOrNull()?.id)
                // The flow can skip the Loading view, and a page with no row can give a view equal to the last one.
                // So a changed view or a Loading view tells that a request started. The time limit stops the wait.
                val last = view
                var started = false
                view = withTimeoutOrNull(pageLimitMs) {
                    views.first { next ->
                        if (next.state != ListState.Idle || next != last) started = true
                        started && next.state !is ListState.Loading
                    }
                } ?: break
            }
            return view.rows
        } finally {
            need?.let(runner::release)
        }
    }

    override fun pause() = runner.pause()
    override fun resume() = runner.resume()
    override fun close() {
        optionsWait.cancel()
        runner.send(RecentFeedsEvent.Closed)
        scope.launch(events + NonCancellable) { runner.close() }
    }

    private companion object {
        const val PAGE_LIMIT_MS = 30_000L
    }
}
