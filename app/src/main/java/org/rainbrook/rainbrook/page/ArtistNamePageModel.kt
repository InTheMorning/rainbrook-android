package org.rainbrook.rainbrook.page

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.search.*
import uniffi.musicindex_ffi.*

internal fun nextRecentPage(view: RecentFeedsView, shown: Int): RecentFeedsEvent? =
    if (view.canLoadMore && view.state == ListState.Idle && view.rows.size <= shown)
        RecentFeedsEvent.LoadMore else null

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
) : OpenPage {
    private val open = RecentFeedsEvent.Open(RecentFeedsQuery(key, "music", null))
    private val runner = ListRunner(RecentFeedsBinding(RecentFeedsList("https://api.musicindex.org")),
        http, clock, scope, events, io)
    val views = runner.views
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
            var lastSent = savedFilter.value
            runner.send(RecentFeedsEvent.Filter(catalogFilter(lastSent, loaded)))
            runner.send(open)
            // The serial dispatcher opens the list before the screen can show its empty state.
            launch(events) { supportedState.value = true }
            savedFilter.collect { text ->
                if (text != lastSent) {
                    runner.send(RecentFeedsEvent.Filter(catalogFilter(text, loaded)))
                    lastSent = text
                }
            }
        }
    }

    fun retry() { if (supported.value == true) runner.send(open) }

    fun needRows(shown: Int): RowNeed<RecentFeedsEvent, RecentFeedsView> {
        val need = RowNeed<RecentFeedsEvent, RecentFeedsView> { nextRecentPage(it, shown) }
        runner.need(need)
        return need
    }

    fun releaseRows(need: RowNeed<RecentFeedsEvent, RecentFeedsView>) = runner.release(need)
    override fun pause() = runner.pause()
    override fun resume() = runner.resume()
    override fun close() {
        optionsWait.cancel()
        runner.send(RecentFeedsEvent.Closed)
        scope.launch(events + NonCancellable) { runner.close() }
    }
}
