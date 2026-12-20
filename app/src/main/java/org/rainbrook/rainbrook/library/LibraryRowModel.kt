package org.rainbrook.rainbrook.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.page.PageModels
import org.rainbrook.rainbrook.page.queue
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.UpNextPlace
import uniffi.musicindex_ffi.FeedPageView
import uniffi.musicindex_ffi.LibraryAddTarget
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.LibraryAddException
import uniffi.musicindex_ffi.libraryAddTracks
import uniffi.musicindex_ffi.libraryAddItems

data class RowFailure(val item: LibraryItem, val text: String?)

class LibraryRowModel(private val library: LibraryContent, private val pages: PageModels,
    private val enqueue: (List<FeedPageItem>, UpNextPlace) -> Unit,
) : ViewModel() {
    val saved = library.saved
    val downloadRevision = library.downloads?.revision
    fun state(item: LibraryItem) = library.itemState(item)
    fun stopDownload(item: LibraryItem) = library.stopDownload(item)
    fun removeDownload(item: LibraryItem) = library.removeDownload(item)
    fun hasDownload(item: LibraryItem) = library.tracks(item).any { library.downloads?.hasDownload(it.trackGuid) == true }
    /** An item that is not in the Library can always download, because the download adds it first. */
    fun canDownload(item: LibraryItem) = library.tracks(item).let { tracks ->
        tracks.isEmpty() || tracks.any { library.downloads?.canDownload(it.trackGuid) == true }
    }
    fun download(item: LibraryItem) {
        if (library.tracks(item).isNotEmpty()) library.downloadStored(item) else add(item, download = true)
    }
    val views = library.views
    private val mutableFailure = MutableStateFlow<RowFailure?>(null)
    val failure = mutableFailure.asStateFlow()
    private val adding = mutableMapOf<LibraryItem, Job>()

    val playlistFailure = MutableStateFlow(false)
    val playlistLoading = MutableStateFlow(false)
    fun playlist(items: List<FeedPageItem>, source: FeedPageView?) {
        if (playlistLoading.value || items.isEmpty()) return
        playlistFailure.value = false
        playlistLoading.value = true
        viewModelScope.launch {
            try {
                // Each release is read in the group of its first item.
                val releases = items.distinctBy { it.feedGuid }.map { first ->
                    val guid = first.feedGuid
                    source?.takeIf { it.release?.feedGuid == guid } ?: pages.readRelease(guid, first.group) {
                        it.state is ListState.Failed || (it.state == ListState.Idle && it.header != null)
                    }
                }
                library.playlistSelection.value = libraryAddTracks(items, releases)
            } catch (_: LibraryAddException) {
                playlistFailure.value = true
            } finally {
                playlistLoading.value = false
            }
        }
    }

    /** Gets page tracks before one Library update, also for a public playlist. */
    fun addTracks(targets: List<LibraryAddTarget>, source: FeedPageView?, download: Boolean) {
        viewModelScope.launch {
            playlistFailure.value = false
            playlistLoading.value = true
            try {
                val releases = mutableMapOf<String, FeedPageView>()
                val resolved = targets.map { target ->
                    if (target is LibraryAddTarget.Track) {
                        val stored = library.views.value.allTracks.find { it.trackGuid == target.trackGuid }
                        if (stored != null) return@map uniffi.musicindex_ffi.LibraryAddItems.Tracks(listOf(stored))
                        val page = releases[target.feedGuid] ?: source?.takeIf { it.release?.feedGuid == target.feedGuid }
                            // A track target has no group. The page that holds the selection gives it.
                            ?: pages.readRelease(target.feedGuid, source?.group) {
                                it.state is ListState.Failed || (it.state == ListState.Idle && it.header != null)
                            }
                        releases[target.feedGuid] = page
                        libraryAddItems(target, page)
                    } else libraryAddItems(target, null)
                }
                library.add(resolved.map { item -> when (item) {
                    is uniffi.musicindex_ffi.LibraryAddItems.Tracks -> LibraryAddTarget.Tracks(item.tracks)
                    is uniffi.musicindex_ffi.LibraryAddItems.Release -> LibraryAddTarget.Release(item.release)
                } }, download = download)
            } catch (_: LibraryAddException) { playlistFailure.value = true }
            finally { playlistLoading.value = false }
        }
    }

    fun clearFailure() { mutableFailure.value = null }

    fun add(item: LibraryItem, download: Boolean = false) {
        clearFailure()
        if (item in adding) return
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val page = pages.readRelease(item.feedGuid, item.group) {
                    it.canAdd(item) || it.state is ListState.Failed || (it.state == ListState.Idle && it.header != null)
                }
                val target = when (item) {
                    is LibraryItem.Release -> LibraryAddTarget.ReleaseFeed(item.feedGuid)
                    is LibraryItem.Track -> LibraryAddTarget.Track(item.feedGuid, item.trackGuid)
                }
                if (!page.canAdd(item) || !library.add(target, page, download)) {
                    mutableFailure.value = RowFailure(item, (page.state as? ListState.Failed)?.text)
                }
            } finally {
                if (adding[item] == coroutineContext[Job]) adding.remove(item)
            }
        }
        adding[item] = job
        job.start()
    }

    fun upNext(item: LibraryItem, place: UpNextPlace) {
        clearFailure()
        viewModelScope.launch {
            val stored = when (item) {
                is LibraryItem.Release -> library.views.value.releases.find { it.feedGuid == item.feedGuid }
                    ?.takeIf { uniffi.musicindex_ffi.privateReleaseRow(it).isPrivate }?.tracks
                is LibraryItem.Track -> library.views.value.allTracks.filter {
                    it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid && uniffi.musicindex_ffi.privateTrackRow(it).isPrivate
                }.takeIf { it.isNotEmpty() }
            }
            if (stored != null) {
                enqueue(stored.map { FeedPageItem(it.group, it.feedGuid, it.trackGuid, it.title, it.artist, it.artworkUrl, it.audioUrl, it.candidates, it.durationSeconds) }, place)
                return@launch
            }
            val page = pages.readRelease(item.feedGuid, item.group) {
                it.state is ListState.Failed || (it.state == ListState.Idle && it.header != null)
            }
            val tracks = when (item) {
                is LibraryItem.Release -> page.queue()
                is LibraryItem.Track -> page.queue().filter {
                    it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid
                }
            }
            if (page.state is ListState.Failed || tracks.isEmpty()) {
                mutableFailure.value = RowFailure(item, (page.state as? ListState.Failed)?.text)
            } else enqueue(tracks, place)
        }
    }

    fun remove(item: LibraryItem) {
        clearFailure()
        // An addition of the same feed that still reads its page must not put the item back.
        adding.filterKeys { it.feedGuid == item.feedGuid }.values.forEach { it.cancel() }
        when (item) {
            is LibraryItem.Release -> library.removeRelease(item.feedGuid)
            is LibraryItem.Track -> library.removeTrack(item.trackGuid)
        }
    }
}

private fun FeedPageView.canAdd(item: LibraryItem): Boolean = state !is ListState.Failed && when (item) {
    is LibraryItem.Release -> canAddRelease
    is LibraryItem.Track -> rows.any { it.item?.let { track -> track.trackGuid == item.trackGuid && track.feedGuid == item.feedGuid } == true }
}
