package org.rainbrook.rainbrook.page

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import uniffi.musicindex_ffi.FeedPageView
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.listHttp
import uniffi.musicindex_ffi.ArtistRelease
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.FeedPageEvent
import uniffi.musicindex_ffi.FeedPageKind
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.rowTargetPageOpen
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.RecentFeedRow
import uniffi.musicindex_ffi.artistPlayItems
import uniffi.musicindex_ffi.NodeOptions
import uniffi.musicindex_ffi.defaultNode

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
    private val index: String = defaultNode(),
) : ViewModel() {
    companion object {
        fun create(options: StateFlow<NodeOptions?>, savedFilter: StateFlow<String>, index: String): PageModels {
            val transport = HttpUrlConnectionTransport()
            return PageModels(listHttp(transport), options, savedFilter, NodeOptions::artistNewest,
                SystemClock::elapsedRealtime, Dispatchers.Default.limitedParallelism(1), Dispatchers.IO,
                ProcessLifecycleOwner.get().lifecycle, index)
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
        val open = when (page) {
            is Page.Release -> FeedPageEvent.Open(FeedPageKind.RELEASE, page.feedGuid, page.trackGuid, MediumGroup.MUSIC)
            // musicindex ADR 0149 R-PODSEARCH-1 item 5: the crate gives the kind, the track and the group podcast.
            is Page.Podcast -> rowTargetPageOpen(page.target) as? FeedPageEvent.Open
            is Page.ArtistPublisher -> FeedPageEvent.Open(FeedPageKind.ARTIST_PUBLISHER, page.feedGuid, null, MediumGroup.MUSIC)
            is Page.Curator -> FeedPageEvent.Open(FeedPageKind.CURATOR, page.feedGuid, null, MediumGroup.MUSIC)
            is Page.Playlist -> FeedPageEvent.Open(FeedPageKind.PUBLIC_PLAYLIST, page.feedGuid, null, MediumGroup.MUSIC)
            else -> null
        } ?: error("This page has no feed model")
        FeedPageModel(open, http, options, clock, viewModelScope, events, io,
            initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED), index = index)
    } as FeedPageModel

    suspend fun readRelease(feedGuid: String, group: MediumGroup, ready: (FeedPageView) -> Boolean): FeedPageView =
        read(FeedPageEvent.Open(FeedPageKind.RELEASE, feedGuid, null, group), ready)

    /** Reads the page of [open], for example an open of `libraryAddPageOpen`, until [ready]. */
    suspend fun read(open: FeedPageEvent.Open, ready: (FeedPageView) -> Boolean): FeedPageView {
        val model = FeedPageModel(open, http, options, clock,
            viewModelScope, events, io, initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED), index = index)
        reads.add(model)
        return try {
            model.views.first(ready)
        } finally {
            reads.remove(model)
            model.close()
        }
    }

    /**
     * The play list of an artist page (musicindex ADR 0142 "Open Points" item 2): the tracks of each release, newest
     * release first. The page reads each release, and the crate gives the sequence.
     */
    suspend fun artistPlayItems(releases: List<RecentFeedRow>): List<FeedPageItem> = coroutineScope {
        artistWorkPlayItems(releases.map { it.feedGuid to it.releaseDate })
    }

    suspend fun publisherPlayItems(works: List<uniffi.musicindex_ffi.PageWork>): List<FeedPageItem> =
        artistWorkPlayItems(works.map { it.feedGuid to it.newestItemAt })

    private suspend fun artistWorkPlayItems(releases: List<Pair<String, Long?>>): List<FeedPageItem> = coroutineScope {
        val pages = releases.map { (guid, date) ->
            async { ArtistRelease(date, readRelease(guid, MediumGroup.MUSIC) {
                it.state is ListState.Failed || (it.state == ListState.Idle && it.header != null)
            }.queue()) }
        }
        artistPlayItems(pages.awaitAll())
    }

    fun artistName(page: Page.ArtistName): ArtistNamePageModel = models.getOrPut(page) {
        ArtistNamePageModel(page.key, http, options, savedFilter, artistNewest, clock, viewModelScope, events, io,
            initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED), index = index)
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
