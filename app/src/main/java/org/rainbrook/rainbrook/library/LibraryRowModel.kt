package org.rainbrook.rainbrook.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.page.playItem
import org.rainbrook.rainbrook.page.PageModels
import org.rainbrook.rainbrook.page.isPlayable
import org.rainbrook.rainbrook.page.playbackQueue
import org.rainbrook.rainbrook.page.queue
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.UpNextPlace
import uniffi.musicindex_ffi.FeedPageView
import uniffi.musicindex_ffi.LibraryAddItems
import uniffi.musicindex_ffi.LibraryAddTarget
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.LibraryAddException
import uniffi.musicindex_ffi.libraryAddTracks
import uniffi.musicindex_ffi.libraryAddItems
import uniffi.musicindex_ffi.libraryAddPageOpen
import uniffi.musicindex_ffi.libraryAddTrackPageOpens
import uniffi.musicindex_ffi.FeedPageEvent
import uniffi.musicindex_ffi.LibraryBindingException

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

    /**
     * Downloads a release page with hidden tracks. The shown page gives the tracks, because a second read of the page
     * gives the hidden tracks also (musicindex ADR 0164).
     */
    fun downloadShown(item: LibraryItem.Release, source: FeedPageView?, shown: List<FeedPageItem>) {
        clearFailure()
        if (library.tracks(item).isNotEmpty()) library.downloadStored(item)
        else if (source == null || !library.add(item.addTarget, source, download = true)) {
            addTracks(shown, source, download = true)
        }
    }
    val views = library.views
    private val mutableFailure = MutableStateFlow<RowFailure?>(null)
    val failure = mutableFailure.asStateFlow()
    private val adding = mutableMapOf<LibraryItem, Job>()

    val playlistFailure = MutableStateFlow(false)
    val playlistLoading = MutableStateFlow(false)
    fun playlist(items: List<FeedPageItem>, source: FeedPageView?) {
        if (items.isNotEmpty()) openPlaylist { libraryAddTracks(items, releasePages(items, source)) }
    }

    fun playlist(item: LibraryItem.Track) {
        clearFailure()
        openPlaylist(onFailure = { mutableFailure.value = RowFailure(item, null) }) {
            val stored = library.tracks(item).filter { it.feedGuid == item.feedGuid }
            if (stored.isNotEmpty()) stored
            else {
                val open = libraryAddPageOpen(item.addTarget) as? FeedPageEvent.Open
                    ?: throw LibraryAddException.UnresolvedTrack()
                val page = pages.read(open) { it.canAdd(item) || loaded(it) }
                when (val added = libraryAddItems(item.addTarget, page)) {
                    is LibraryAddItems.Tracks -> added.tracks
                    is LibraryAddItems.Release -> throw LibraryAddException.UnresolvedTrack()
                }
            }
        }
    }

    private fun openPlaylist(onFailure: () -> Unit = {}, read: suspend () -> List<LibraryTrack>) {
        if (playlistLoading.value) return
        playlistFailure.value = false
        playlistLoading.value = true
        viewModelScope.launch {
            try {
                library.playlistSelection.value = read()
            } catch (_: LibraryAddException) {
                playlistFailure.value = true
                onFailure()
            } finally {
                playlistLoading.value = false
            }
        }
    }

    /** The crate gives one release page for each feed and group (musicindex ADR 0149 R-PODSEARCH-5). */
    private suspend fun releasePages(items: List<FeedPageItem>, source: FeedPageView?) =
        libraryAddTrackPageOpens(items).filterIsInstance<FeedPageEvent.Open>().map { open ->
            source?.takeIf { it.opens(open) } ?: pages.read(open, ready = ::loaded)
        }

    /**
     * Adds the selected page tracks in one Library update, also for a public playlist. One track reads its track page
     * with `libraryAddPageOpen`. More tracks read one release page for each feed and group with `libraryAddTracks`.
     */
    fun addTracks(items: List<FeedPageItem>, source: FeedPageView?, download: Boolean) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            playlistFailure.value = false
            playlistLoading.value = true
            try {
                val stored = items.associateWith { item ->
                    library.views.value.allTracks.find { it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid }
                }
                val missing = items.filter { stored[it] == null }
                val read = when {
                    missing.isEmpty() -> emptyList()
                    missing.size == 1 -> missing.single().let { item ->
                        val target = LibraryAddTarget.Track(item.feedGuid, item.trackGuid, item.group)
                        val open = libraryAddPageOpen(target) as? FeedPageEvent.Open ?: throw LibraryAddException.UnplayableRelease()
                        when (val added = libraryAddItems(target, source?.takeIf { it.opens(open) } ?: pages.read(open, ready = ::loaded))) {
                            is uniffi.musicindex_ffi.LibraryAddItems.Tracks -> added.tracks
                            is uniffi.musicindex_ffi.LibraryAddItems.Release -> throw LibraryAddException.UnplayableRelease()
                        }
                    }
                    else -> libraryAddTracks(missing, releasePages(missing, source))
                }
                val tracks = items.mapNotNull { item ->
                    stored[item] ?: read.find { it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid }
                }
                library.add(listOf(LibraryAddTarget.Tracks(tracks)), download = download)
            } catch (_: LibraryAddException) { playlistFailure.value = true }
            catch (_: LibraryBindingException) { playlistFailure.value = true }
            finally { playlistLoading.value = false }
        }
    }

    fun clearFailure() { mutableFailure.value = null }

    fun add(item: LibraryItem, download: Boolean = false) {
        clearFailure()
        if (item in adding) return
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val target = item.addTarget
                val open = runCatching { libraryAddPageOpen(target) }.getOrNull() as? FeedPageEvent.Open
                val page = open?.let { pages.read(it) { page -> page.canAdd(item) || loaded(page) } }
                if (page == null || !page.canAdd(item) || !library.add(target, page, download)) {
                    mutableFailure.value = RowFailure(item, (page?.state as? ListState.Failed)?.text)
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
                    ?.takeIf { uniffi.musicindex_ffi.isPrivateKey(it.feedGuid) }?.tracks
                is LibraryItem.Track -> library.views.value.allTracks.filter {
                    it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid && uniffi.musicindex_ffi.isPrivateKey(it.feedGuid)
                }.takeIf { it.isNotEmpty() }
            }
            val page = if (stored == null) pages.readRelease(item.feedGuid, item.group ?: MediumGroup.MUSIC, showAll = true, ready = ::loaded) else null
            val tracks = if (stored != null) {
                val items = stored.map(LibraryTrack::playItem)
                if (item is LibraryItem.Release) items.filter(FeedPageItem::isPlayable) else items
            } else when (item) {
                is LibraryItem.Release -> page?.rows?.playbackQueue()?.items.orEmpty()
                is LibraryItem.Track -> page?.queue().orEmpty().filter {
                    it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid
                }
            }
            if (page?.state is ListState.Failed || tracks.isEmpty()) {
                mutableFailure.value = RowFailure(item, (page?.state as? ListState.Failed)?.text)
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

/** A page read ends when it fails or when it has its header. */
private fun loaded(page: FeedPageView) = page.state is ListState.Failed || (page.state == ListState.Idle && page.header != null)

/** The page that holds a selection serves an open of the same release and group. */
private fun FeedPageView.opens(open: FeedPageEvent.Open) = release?.feedGuid == open.feedGuid && group == open.group
