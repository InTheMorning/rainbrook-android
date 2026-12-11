package org.rainbrook.rainbrook.page

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import uniffi.musicindex_ffi.FeedPageView
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.listHttp
import uniffi.musicindex_ffi.FeedPageKind
import uniffi.musicindex_ffi.NodeOptions

interface OpenPage {
    fun pause()
    fun resume()
    fun close()
}

class PageModels(
    private val http: ListHttp,
    private val options: StateFlow<NodeOptions?>,
    private val savedFilter: StateFlow<String>,
    private val artistNewest: (NodeOptions) -> Boolean,
    private val clock: () -> Long,
    private val events: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
    @SuppressLint("StaticFieldLeak") private val lifecycle: Lifecycle,
) : ViewModel() {
    companion object {
        fun create(options: StateFlow<NodeOptions?>, savedFilter: StateFlow<String>): PageModels {
            val transport = HttpUrlConnectionTransport()
            return PageModels(listHttp(transport), options, savedFilter, NodeOptions::artistNewest,
                SystemClock::elapsedRealtime, Dispatchers.Default.limitedParallelism(1), Dispatchers.IO,
                ProcessLifecycleOwner.get().lifecycle)
        }
    }

    private val reads = mutableSetOf<FeedPageModel>()
    private val models = mutableMapOf<Page, OpenPage>()
    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> (models.values + reads).forEach { it.pause() }
            Lifecycle.Event.ON_START -> (models.values + reads).forEach { it.resume() }
            else -> Unit
        }
    }

    init { lifecycle.addObserver(observer) }

    fun model(page: Page): FeedPageModel = models.getOrPut(page) {
        val (kind, guid) = when (page) {
            is Page.Release -> FeedPageKind.RELEASE to page.feedGuid
            is Page.Playlist -> FeedPageKind.PUBLIC_PLAYLIST to page.feedGuid
            else -> error("This page has no feed model")
        }
        FeedPageModel(kind, guid, http, options, clock, viewModelScope, events, io,
            initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    } as FeedPageModel

    suspend fun readRelease(feedGuid: String, ready: (FeedPageView) -> Boolean): FeedPageView {
        val model = FeedPageModel(FeedPageKind.RELEASE, feedGuid, http, options, clock, viewModelScope, events, io,
            initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        reads.add(model)
        return try {
            model.views.first(ready)
        } finally {
            reads.remove(model)
            model.close()
        }
    }

    fun artistName(page: Page.ArtistName): ArtistNamePageModel = models.getOrPut(page) {
        ArtistNamePageModel(page.key, http, options, savedFilter, artistNewest, clock, viewModelScope, events, io,
            initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    } as ArtistNamePageModel

    fun close(pages: List<Any>) {
        pages.forEach { models.remove(it)?.close() }
    }

    override fun onCleared() {
        lifecycle.removeObserver(observer)
        models.values.forEach { it.close() }
        models.clear()
        reads.forEach { it.close() }
        reads.clear()
    }
}
