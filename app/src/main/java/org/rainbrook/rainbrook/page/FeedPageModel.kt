package org.rainbrook.rainbrook.page

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.library.defaultListSelections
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
    libraryChanges: Flow<*> = emptyFlow<Unit>(),
    private val selections: StateFlow<ListSelections> = defaultListSelections(),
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
        runner.dispatch { listOf(FeedPageEvent.Lists(selections.value), explicitItems(showExplicit.value), open) }
        // The binding ignores an equal setting with equal items (musicindex ADR 0164 R-EXPLICIT-3 item 5).
        launch { selections.collect { chosen -> runner.dispatch { listOf(FeedPageEvent.Lists(chosen)) } } }
        merge(showExplicit, libraryChanges).collect { runner.dispatch { listOf(explicitItems(showExplicit.value)) } }
    }

    private fun explicitItems(show: Boolean) = FeedPageEvent.ExplicitItems(show, savedItems())
    fun retry(refresh: Boolean = false) = runner.send({
        buildList {
            // The binding only retries a read after an error. Close the page to start a new read.
            if (refresh) add(FeedPageEvent.Closed)
            add(FeedPageEvent.Lists(selections.value))
            add(explicitItems(showExplicit.value))
            add(open)
        }
    })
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
