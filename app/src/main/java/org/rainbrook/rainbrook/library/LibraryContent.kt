package org.rainbrook.rainbrook.library

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.LibraryBinding
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.ListRunner
import org.rainbrook.rainbrook.search.catalogFilter
import org.rainbrook.rainbrook.search.listHttp
import uniffi.musicindex_ffi.*

class LibraryContent(
    private val files: LibraryFiles,
    http: ListHttp,
    private val clock: () -> Long,
    private val unixSeconds: () -> Long,
    private val events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    // The app supplies the process lifecycle. Tests supply a LifecycleRegistry.
    @SuppressLint("StaticFieldLeak") private val lifecycle: Lifecycle,
    savedFilter: StateFlow<String>,
    options: StateFlow<NodeOptions?>,
) : ViewModel() {
    companion object {
        fun create(context: Context, savedFilter: StateFlow<String>, options: StateFlow<NodeOptions?>): LibraryContent {
            val transport = HttpUrlConnectionTransport()
            return LibraryContent(LibraryFiles(context.filesDir),
                listHttp(transport),
                SystemClock::elapsedRealtime, { System.currentTimeMillis() / 1000 },
                Dispatchers.Default.limitedParallelism(1), Dispatchers.IO,
                ProcessLifecycleOwner.get().lifecycle, savedFilter, options)
        }
    }

    private val model = LibraryModel.withBaseUrl("https://api.musicindex.org")
    private val runner = ListRunner(LibraryBinding(model,
        files, unixSeconds), http, clock, viewModelScope, events, io)
    val views = runner.views
    val saved: StateFlow<SavedItems> = views.map { view ->
        SavedItems(view.releases.map { it.feedGuid }.toSet(), view.allTracks.map { it.trackGuid }.toSet())
    }.flowOn(events).stateIn(viewModelScope, SharingStarted.Eagerly, SavedItems())
    private val loaded = CompletableDeferred<Unit>()
    private val configured = CompletableDeferred<Unit>()
    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> send(LibraryEvent.AppPaused)
            Lifecycle.Event.ON_START -> send(LibraryEvent.AppResumed)
            else -> Unit
        }
    }

    init {
        viewModelScope.launch {
            val bytes = withContext(io) { files.readLibrary() to files.readFollows() }
            runner.send(LibraryEvent.Load(bytes.first, bytes.second))
            loaded.complete(Unit)
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) runner.pause()
            combine(savedFilter, options) { text, node -> text to node }.collect { (text, node) ->
                runner.send(LibraryEvent.SavedFilter(text))
                if (node != null) {
                    runner.send(LibraryEvent.NodeOptions(node))
                    runner.send(LibraryEvent.Filter(catalogFilter(text, node)))
                    configured.complete(Unit)
                }
            }
        }
        lifecycle.addObserver(observer)
    }

    private fun send(event: LibraryEvent) {
        viewModelScope.launch { loaded.await(); runner.send(event) }
    }

    fun search(text: String) = send(LibraryEvent.Search(text))
    fun sort(list: LibraryList, sort: ListSort) = send(LibraryEvent.Sort(list, sort))
    fun removeRelease(feedGuid: String) = send(LibraryEvent.RemoveRelease(feedGuid))
    fun removeTrack(trackGuid: String) = send(LibraryEvent.RemoveTrack(trackGuid))
    fun follow(follow: Follow) = send(LibraryEvent.Follow(follow))
    fun unfollow(follow: Follow) = send(LibraryEvent.Unfollow(follow.kind, follow.key))
    fun add(target: LibraryAddTarget, page: FeedPageView): Boolean {
        return try {
            send(LibraryEvent.Add(libraryAddItems(target, page)))
            true
        } catch (_: LibraryAddException) {
            false
        }
    }
    fun shown(segment: LibrarySegment) {
        viewModelScope.launch {
            loaded.await()
            configured.await()
            when (segment) {
                LibrarySegment.Artists -> runner.send(LibraryEvent.ReadArtistFacts(clock().toULong(), unixSeconds(), false))
                LibrarySegment.Playlists -> runner.send(LibraryEvent.ReadPublicData(clock().toULong(), unixSeconds()))
                else -> Unit
            }
        }
    }
    fun containsFeed(feedGuid: String) = views.map { withContext(events) { model.containsFeed(feedGuid) } }
    fun containsTrack(trackGuid: String) = views.map { withContext(events) { model.containsTrack(trackGuid) } }
    fun isFollowed(follow: Follow) = views.map { withContext(events) { model.isFollowed(follow.kind, follow.key) } }

    override fun onCleared() {
        lifecycle.removeObserver(observer)
        runner.close()
    }
}
