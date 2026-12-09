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
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.relay.Abort
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import uniffi.musicindex_ffi.FeedPageKind

class PageModels(
    private val get: (String, Abort) -> HttpResult,
    private val clock: () -> Long,
    private val events: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
    @SuppressLint("StaticFieldLeak") private val lifecycle: Lifecycle,
) : ViewModel() {
    companion object {
        fun create(): PageModels {
            val transport = HttpUrlConnectionTransport()
            return PageModels({ url, abort -> transport.get(url, "application/json", 15.0, abort) },
                SystemClock::elapsedRealtime, Dispatchers.Default.limitedParallelism(1), Dispatchers.IO,
                ProcessLifecycleOwner.get().lifecycle)
        }
    }

    private val models = mutableMapOf<Page, FeedPageModel>()
    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> models.values.forEach { it.pause() }
            Lifecycle.Event.ON_START -> models.values.forEach { it.resume() }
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
        FeedPageModel(kind, guid, get, clock, viewModelScope, events, io,
            initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    fun close(pages: List<Any>) {
        pages.forEach { models.remove(it)?.close() }
    }

    override fun onCleared() {
        lifecycle.removeObserver(observer)
        models.values.forEach { it.close() }
        models.clear()
    }
}
