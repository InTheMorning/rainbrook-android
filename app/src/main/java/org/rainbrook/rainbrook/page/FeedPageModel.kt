package org.rainbrook.rainbrook.page

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.search.FeedPageBinding
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.ListRunner
import uniffi.musicindex_ffi.*

class FeedPageModel(
    kind: FeedPageKind,
    feedGuid: String,
    http: ListHttp,
    options: StateFlow<NodeOptions?>,
    clock: () -> Long,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    initiallyPaused: Boolean = false,
) : OpenPage {
    private val open = FeedPageEvent.Open(kind, feedGuid, null)
    private val runner = ListRunner(FeedPageBinding(FeedPage("https://api.musicindex.org")),
        http, clock, scope, events, io)
    val views = runner.views
    private val optionsWait: Job?

    init {
        if (initiallyPaused) runner.pause()
        val known = options.value
        if (known != null) runner.send(FeedPageEvent.NodeOptions(known))
        runner.send(open)
        optionsWait = if (known == null) scope.launch(events) {
            runner.send(FeedPageEvent.NodeOptions(options.filterNotNull().first()))
        } else null
    }

    fun retry() = runner.send(open)
    override fun pause() = runner.pause()
    override fun resume() = runner.resume()
    override fun close() {
        optionsWait?.cancel()
        runner.send(FeedPageEvent.Closed)
        // The serial dispatcher processes Closed before it closes the binding.
        scope.launch(events + NonCancellable) { runner.close() }
    }
}
