package org.rainbrook.rainbrook.page

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.relay.Abort
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.FeedPageBinding
import org.rainbrook.rainbrook.search.ListRunner
import uniffi.musicindex_ffi.*

class FeedPageModel(
    kind: FeedPageKind,
    feedGuid: String,
    get: (String, Abort) -> HttpResult,
    clock: () -> Long,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    initiallyPaused: Boolean = false,
) {
    private val open = FeedPageEvent.Open(kind, feedGuid, null)
    private val runner = ListRunner(FeedPageBinding(FeedPage("https://api.musicindex.org")),
        get, clock, scope, events, io)
    val views = runner.views

    init {
        if (initiallyPaused) runner.pause()
        runner.send(open)
    }

    fun retry() = runner.send(open)
    fun pause() = runner.pause()
    fun resume() = runner.resume()
    fun close() {
        runner.send(FeedPageEvent.Closed)
        // The serial dispatcher processes Closed before it closes the binding.
        scope.launch(events + NonCancellable) { runner.close() }
    }
}
