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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import uniffi.musicindex_ffi.FeedPageView
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.defaultListSelections
import uniffi.musicindex_ffi.ListSelections
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.NodeOptionsModel
import org.rainbrook.rainbrook.search.SavedFilterStore
import org.rainbrook.rainbrook.search.listHttp
import uniffi.musicindex_ffi.ArtistRelease
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.FeedPageEvent
import uniffi.musicindex_ffi.FeedPageKind
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.rowTargetPageOpen
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.RecentFeedRow
import uniffi.musicindex_ffi.SavedItems
import uniffi.musicindex_ffi.SinglesPage
import uniffi.musicindex_ffi.StationRowState
import uniffi.musicindex_ffi.artistPlayItems
import uniffi.musicindex_ffi.NodeOptions
import uniffi.musicindex_ffi.TrackInformationEvent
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
    private val language: StateFlow<String>,
    private val savedItems: () -> SavedItems = { SavedItems(emptyList(), emptyMap()) },
    private val showExplicit: StateFlow<Boolean> = MutableStateFlow(false),
    private val awaitLibrary: suspend () -> Unit = {},
    private val readSingles: suspend (String, String) -> SinglesPage? = { _, _ -> null },
    private val libraryChanges: Flow<*> = emptyFlow<Unit>(),
    private val nodeOptions: NodeOptionsModel? = null,
    private val selections: StateFlow<ListSelections> = defaultListSelections(),
) : ViewModel() {
    companion object {
        fun create(
            nodeOptions: NodeOptionsModel,
            savedFilter: SavedFilterStore,
            language: StateFlow<String>,
            library: LibraryContent,
            readSingles: suspend (String, String) -> SinglesPage?,
            selections: StateFlow<ListSelections>,
        ): PageModels {
            val transport = HttpUrlConnectionTransport()
            return PageModels(listHttp(transport), nodeOptions.options, savedFilter.text, NodeOptions::artistNewest,
                SystemClock::elapsedRealtime, Dispatchers.Default.limitedParallelism(1), Dispatchers.IO,
                ProcessLifecycleOwner.get().lifecycle, nodeOptions.base, language, library::savedItems, savedFilter.showExplicit, library::awaitLoaded, readSingles,
                library.views, nodeOptions, selections)
        }
    }

    private val reads = mutableSetOf<FeedPageModel>()
    private val models = mutableMapOf<Page, OpenPage>()
    private val information = MutableStateFlow<TrackInformationModel?>(null)
    internal val trackInformation: StateFlow<TrackInformationModel?> = information

    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> (models.values + reads + listOfNotNull(information.value)).forEach { it.pause() }
            Lifecycle.Event.ON_START -> (models.values + reads + listOfNotNull(information.value)).forEach { it.resume() }
            else -> Unit
        }
    }

    init { lifecycle.addObserver(observer) }

    fun openTrackInformation(feedGuid: String, trackGuid: String, group: MediumGroup) {
        information.value?.close()
        information.value = TrackInformationModel(TrackInformationEvent.Open(feedGuid, trackGuid, group),
            http, options, clock, viewModelScope, events, io,
            initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
            index = index, language = language)
    }

    fun closeTrackInformation() {
        information.value?.close()
        information.value = null
    }

    internal fun refreshForLiveNotification(page: Page) {
        val model = models[page] as? FeedPageModel ?: return
        if (model.views.value.liveRow?.state != StationRowState.LiveNow) model.retry(refresh = true)
    }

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
            initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED), index = index, language = language, savedItems = savedItems,
            showExplicit = showExplicit, awaitLibrary = awaitLibrary, libraryChanges = libraryChanges, selections = selections)
    } as FeedPageModel

    suspend fun readRelease(feedGuid: String, group: MediumGroup, showAll: Boolean = false, ready: (FeedPageView) -> Boolean): FeedPageView =
        read(FeedPageEvent.Open(FeedPageKind.RELEASE, feedGuid, null, group), showAll, ready)

    /** Reads the page of [open], for example an open of `libraryAddPageOpen`, until [ready]. */
    suspend fun read(open: FeedPageEvent.Open, showAll: Boolean = true, ready: (FeedPageView) -> Boolean): FeedPageView {
        val model = FeedPageModel(open, http, options, clock,
            viewModelScope, events, io, initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED), index = index, language = language, savedItems = savedItems,
            showExplicit = if (showAll) MutableStateFlow(true) else showExplicit, awaitLibrary = awaitLibrary, selections = selections)
        reads.add(model)
        return try {
            model.views.first(ready)
        } finally {
            reads.remove(model)
            model.close()
        }
    }

    /** The crate gives the tracks of each release, from the newest release (musicindex ADR 0166). */
    suspend fun artistItems(releases: List<RecentFeedRow>): List<FeedPageItem> =
        artistWorkItems(releases.map { it.feedGuid to it.releaseDate })

    suspend fun publisherItems(works: List<uniffi.musicindex_ffi.PageWork>): List<FeedPageItem> =
        artistWorkItems(works.map { it.feedGuid to it.newestItemAt })

    private suspend fun artistWorkItems(releases: List<Pair<String, Long?>>): List<FeedPageItem> =
        artistPlayItems(releaseQueues(releases.map { it.first }).zip(releases) { items, (_, date) -> ArtistRelease(date, items) })

    /** The tracks of the releases in the sequence of the page (musicindex ADR 0169 R-SINGLES-6 item 2). */
    suspend fun singlesItems(releases: List<RecentFeedRow>): List<FeedPageItem> =
        releaseQueues(releases.map { it.feedGuid }).flatten()

    private suspend fun releaseQueues(feedGuids: List<String>): List<List<FeedPageItem>> = coroutineScope {
        feedGuids.map { guid ->
            async { readRelease(guid, MediumGroup.MUSIC) {
                it.state is ListState.Failed || (it.state == ListState.Idle && it.header != null)
            }.queue() }
        }.awaitAll()
    }

    fun singles(page: Page.Singles): SinglesPageModel = models.getOrPut(page) {
        SinglesPageModel(page.groupId, readSingles, viewModelScope, language)
    } as SinglesPageModel

    fun artistName(page: Page.ArtistName): ArtistNamePageModel = models.getOrPut(page) {
        ArtistNamePageModel(page.key, http, options, savedFilter, artistNewest, clock, viewModelScope, events, io,
            initiallyPaused = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED), index = index, language = language, showExplicit = showExplicit,
            nodeOptions = nodeOptions, selections = selections)
    } as ArtistNamePageModel

    fun close(pages: List<Any>) {
        pages.forEach { models.remove(it)?.close() }
    }

    override fun onCleared() {
        lifecycle.removeObserver(observer)
        closeTrackInformation()
        models.values.forEach { it.close() }
        models.clear()
        reads.forEach { it.close() }
        reads.clear()
    }
}
