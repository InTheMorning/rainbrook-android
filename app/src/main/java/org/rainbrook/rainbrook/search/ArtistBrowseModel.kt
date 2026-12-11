package org.rainbrook.rainbrook.search

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import uniffi.musicindex_ffi.*

internal fun nextBrowsePage(
    view: ArtistBrowseView, nearStart: Boolean, nearEnd: Boolean, shown: Int,
): ArtistBrowseEvent? = when {
    view.rows.size > shown -> null
    nearEnd && view.canLoadMore && view.state == ListState.Idle -> ArtistBrowseEvent.LoadMore
    nearStart && view.canLoadEarlier && view.earlierState == ListState.Idle -> ArtistBrowseEvent.LoadEarlier
    else -> null
}

class ArtistBrowseModel(
    private val base: String,
    private val http: ListHttp,
    private val clock: () -> Long,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
    initiallyPaused: Boolean = false,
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

    fun configure(options: NodeOptions) {
        if (runner != null) return
        val current = ListRunner(ArtistBrowseBinding(ArtistBrowseList(base, options.artistNewest)),
            http, clock, scope, events, io)
        runner = current
        if (paused) current.pause()
        current.send(ArtistBrowseEvent.Filter(filter))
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
    fun sort(value: ArtistBrowseSort) { runner?.send(ArtistBrowseEvent.Sort(value)) }
    fun jump(letter: String) { requestedLetter = letter; runner?.send(ArtistBrowseEvent.Jump(letter)) }
    fun takeJump(jump: ArtistBrowseJump): Boolean {
        if (jumpNumber?.let { jump.number <= it } == true) return false
        jumpNumber = jump.number
        return true
    }

    fun needRows(nearStart: Boolean, nearEnd: Boolean, shown: Int): RowNeed<ArtistBrowseEvent, ArtistBrowseView> {
        val need = RowNeed<ArtistBrowseEvent, ArtistBrowseView> { nextBrowsePage(it, nearStart, nearEnd, shown) }
        runner?.need(need)
        return need
    }
    fun releaseRows(need: RowNeed<ArtistBrowseEvent, ArtistBrowseView>) { runner?.release(need) }
    fun pause() { paused = true; runner?.pause() }
    fun resume() { paused = false; runner?.resume() }
    fun close() { collector?.cancel(); runner?.close() }
}
