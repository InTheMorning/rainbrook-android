package org.rainbrook.rainbrook.page

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.rainbrook.rainbrook.search.FeedPageBinding
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.ListRunner
import uniffi.musicindex_ffi.*

class FeedPageModel(
    private val open: FeedPageEvent.Open,
    http: ListHttp,
    options: StateFlow<NodeOptions?>,
    clock: () -> Long,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    initiallyPaused: Boolean = false,
    index: String = defaultNode(),
    language: StateFlow<String>,
    private val savedItems: () -> SavedItems = { SavedItems(emptyList(), emptyMap()) },
    private val showExplicit: StateFlow<Boolean> = MutableStateFlow(false),
    awaitLibrary: suspend () -> Unit = {},
) : OpenPage {
    constructor(kind: FeedPageKind, feedGuid: String, http: ListHttp, options: StateFlow<NodeOptions?>, clock: () -> Long,
        scope: CoroutineScope, events: CoroutineDispatcher, io: CoroutineDispatcher, language: StateFlow<String>, initiallyPaused: Boolean = false) :
        this(FeedPageEvent.Open(kind, feedGuid, null, MediumGroup.MUSIC), http, options, clock, scope, events, io, initiallyPaused, language = language)

    private val runner = ListRunner(FeedPageBinding(FeedPage(index)),
        http, clock, scope, events, io, language)
    val views = runner.views
    private val optionsWait: Job?

    init {
        if (initiallyPaused) runner.pause()
        val known = options.value
        if (known != null) runner.send(FeedPageEvent.NodeOptions(known))
        optionsWait = if (known == null) scope.launch(events) {
            runner.send(FeedPageEvent.NodeOptions(options.filterNotNull().first()))
        } else null
    }

    private val explicitUpdates = scope.launch(events) {
        awaitLibrary()
        var shown = showExplicit.value
        runner.dispatch { listOf(explicitItems(shown), open) }
        showExplicit.collect { show ->
            if (show != shown) {
                runner.dispatch { listOf(explicitItems(show)) }
                shown = show
            }
        }
    }

    private fun explicitItems(show: Boolean) = FeedPageEvent.ExplicitItems(show, savedItems())
    fun retry() = runner.send({ listOf(explicitItems(showExplicit.value), open) })
    override fun pause() = runner.pause()
    override fun resume() = runner.resume()
    override fun close() {
        explicitUpdates.cancel()
        optionsWait?.cancel()
        runner.send(FeedPageEvent.Closed)
        // The serial dispatcher processes Closed before it closes the binding.
        scope.launch(events + NonCancellable) { runner.close() }
    }
}

/**
 * Reads the feed title of a release from the first feed answer of its page, then closes the page. Gives null when the
 * read fails or takes more than [timeoutMs] (musicindex ADR 0146 R-BOOSTSONG-3 item 2).
 */
suspend fun readFeedTitle(
    feedGuid: String,
    group: MediumGroup,
    http: ListHttp,
    clock: () -> Long,
    scope: CoroutineScope,
    events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    index: String,
    language: StateFlow<String>,
    timeoutMs: Long = 30_000,
): String? {
    val model = FeedPageModel(FeedPageEvent.Open(FeedPageKind.RELEASE, feedGuid, null, group), http, MutableStateFlow(null), clock, scope,
        events, io, index = index, language = language, showExplicit = MutableStateFlow(true))
    return try {
        withTimeoutOrNull(timeoutMs) {
            model.views.first { it.state is ListState.Failed || it.header != null }.header?.title
        }
    } finally {
        model.close()
    }
}
