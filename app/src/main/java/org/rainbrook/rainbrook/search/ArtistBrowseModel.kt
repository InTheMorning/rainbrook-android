package org.rainbrook.rainbrook.search

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.library.defaultListSelections
import uniffi.musicindex_ffi.*

class ArtistBrowseModel(
    private val base: String,
    private val http: ListHttp,
    private val clock: () -> Long,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
    private val language: StateFlow<String>,
    initiallyPaused: Boolean = false,
    private val list: PhoneList,
    private val selections: StateFlow<ListSelections> = defaultListSelections(),
) {
    private var runner: ListRunner<ArtistBrowseEvent, ArtistBrowseView>? = null
    private val state = MutableStateFlow<ArtistBrowseView?>(null)
    val views = state.asStateFlow()
    private var opened = false
    private var paused = initiallyPaused
    private var filter: ListFilter? = null
    private var jumpNumber: ULong? = null
    var requestedLetter: String? = null
        private set
    private var collector: Job? = null
    private var configured: NodeOptions? = null
    private val selectionUpdates = scope.launch {
        selections.collect { runner?.send(ArtistBrowseEvent.Lists(it)) }
    }

    fun configure(options: NodeOptions) {
        if (configured == options) return
        configured = options
        collector?.cancel()
        runner?.close()
        jumpNumber = null
        requestedLetter = null
        val browser = when (list) {
            PhoneList.BROWSE_ARTISTS -> ArtistBrowseList(base, options)
            PhoneList.BROWSE_BACKSTAGE -> ArtistBrowseList.backstage(base, options)
            else -> error("Invalid artist browse list.")
        }
        val current = ListRunner(ArtistBrowseBinding(browser),
            http, clock, scope, events, io, language)
        runner = current
        if (paused) current.pause()
        current.send({ listOf(ArtistBrowseEvent.Lists(selections.value), ArtistBrowseEvent.Filter(filter)) })
        if (opened) current.send(ArtistBrowseEvent.Open)
        collector = scope.launch { current.views.collect { state.value = it } }
    }

    fun filter(value: ListFilter?) {
        if (value == filter) return
        filter = value
        runner?.send(ArtistBrowseEvent.Filter(value))
    }

    fun open() {
        if (opened) return
        opened = true
        runner?.send(ArtistBrowseEvent.Open)
    }

    fun retry() { runner?.send(ArtistBrowseEvent.Open) }
    fun jump(letter: String) { requestedLetter = letter; runner?.send(ArtistBrowseEvent.Jump(letter)) }
    fun takeJump(jump: ArtistBrowseJump): Boolean {
        if (jumpNumber?.let { jump.number <= it } == true) return false
        jumpNumber = jump.number
        return true
    }

    fun needRows(start: ListEdge?, end: ListEdge?): RowNeed {
        val need = RowNeed(end, start)
        runner?.need(need)
        return need
    }
    fun releaseRows(need: RowNeed) { runner?.release(need) }
    fun pause() { paused = true; runner?.pause() }
    fun resume() { paused = false; runner?.resume() }
    fun close() { selectionUpdates.cancel(); collector?.cancel(); runner?.close() }
}
