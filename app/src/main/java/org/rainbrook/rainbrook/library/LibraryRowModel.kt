package org.rainbrook.rainbrook.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.rainbrook.rainbrook.page.pageItem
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
import uniffi.musicindex_ffi.LibraryBatchItem
import uniffi.musicindex_ffi.LibraryRelease
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.LibraryAddException
import uniffi.musicindex_ffi.libraryAddTracks
import uniffi.musicindex_ffi.libraryAddItems
import uniffi.musicindex_ffi.libraryBatchPageOpens
import uniffi.musicindex_ffi.libraryBatchTracks
import uniffi.musicindex_ffi.libraryAddPageOpen
import uniffi.musicindex_ffi.libraryAddTrackPageOpens
import uniffi.musicindex_ffi.FeedPageEvent
import uniffi.musicindex_ffi.LibraryBatchTracks
import uniffi.musicindex_ffi.LibraryBindingException
import uniffi.musicindex_ffi.QueueBatchAction
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.QueueMore
import uniffi.musicindex_ffi.QueueMoreAlbum
import uniffi.musicindex_ffi.QueueView
import uniffi.musicindex_ffi.isPrivateKey

data class RowFailure(val item: LibraryItem, val text: String?)

internal sealed interface QueueAlbumFailure {
    data class Read(val text: String?) : QueueAlbumFailure
    data object NoOtherTracks : QueueAlbumFailure
    data object AllTracksInQueue : QueueAlbumFailure
}

class LibraryRowModel(private val library: LibraryContent, private val pages: PageModels,
    private val enqueue: (List<FeedPageItem>, UpNextPlace) -> Unit,
) : ViewModel() {
    val saved = library.saved
    val downloadRevision = library.downloads?.revision
    internal fun waitReason(item: LibraryItem.Track, language: String) = library.downloads?.waitReason(item.trackGuid, language)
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

    fun downloadPage(release: LibraryItem.Release?, source: FeedPageView?, shown: List<FeedPageItem>,
        selected: Int = shown.size) {
        clearFailure()
        if (release != null && source != null && source.hiddenCount > 0u && library.tracks(release).isEmpty()) {
            add(release, download = true, selected = selected)
            return
        }
        if (release == null || library.tracks(release).isNotEmpty() || source == null ||
            !library.add(release.addTarget, source, download = true, selected = selected)) {
            downloadTracks(shown, source, selected)
        }
    }

    /**
     * Downloads the tracks of a page in one batch. A page read that fails does not stop the other tracks, and the row of
     * the first track that failed shows the failure. [selected] also counts the tracks that failed.
     */
    fun downloadTracks(items: List<FeedPageItem>, source: FeedPageView?, selected: Int = items.size) {
        clearFailure()
        if (items.isEmpty()) return
        viewModelScope.launch {
            playlistLoading.value = true
            val failed = try {
                val batch = batchTracks(items, source)
                if (batch.tracks.isNotEmpty()) {
                    library.add(listOf(LibraryAddTarget.Tracks(batch.tracks)), download = true, selected = selected)
                }
                batch.unused.firstOrNull()
            } catch (_: LibraryBindingException) {
                items.first()
            } finally { playlistLoading.value = false }
            failed?.let { mutableFailure.value = RowFailure(LibraryItem.Track(it.feedGuid, it.trackGuid, it.group), null) }
        }
    }
    val views = library.views
    private val mutableFailure = MutableStateFlow<RowFailure?>(null)
    val failure = mutableFailure.asStateFlow()
    private val adding = mutableMapOf<LibraryItem, Job>()
    private val mutableAddingItems = MutableStateFlow(emptySet<LibraryItem>())
    val addingItems = mutableAddingItems.asStateFlow()

    val playlistFailure = MutableStateFlow(false)
    val playlistLoading = MutableStateFlow(false)
    fun playlist(items: List<FeedPageItem>, source: FeedPageView?) {
        if (items.isNotEmpty()) openPlaylist(items.size) { libraryTracks(items, source, trackPage = false) }
    }

    /**
     * Runs a batch action of the queue. The queue does the other actions. A failure shows no message (musicindex
     * ADR 0171 open point 2). It does not change [playlistFailure], because the pages show that value.
     */
    fun runBatch(action: QueueBatchAction, items: List<QueueItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val tracks = try {
                batchTracks(items.map(QueueItem::pageItem), null).tracks
            } catch (_: LibraryBindingException) {
                return@launch
            }
            if (tracks.isEmpty()) return@launch
            when (action) {
                QueueBatchAction.ADD_TO_PLAYLIST -> library.selectPlaylist(tracks, items.size)
                QueueBatchAction.ADD_TO_LIBRARY, QueueBatchAction.DOWNLOAD ->
                    library.add(listOf(LibraryAddTarget.Tracks(tracks)), download = action == QueueBatchAction.DOWNLOAD,
                        selected = items.size)
                QueueBatchAction.REMOVE, QueueBatchAction.PLAY_NEXT, QueueBatchAction.ADD_TO_QUEUE -> Unit
            }
        }
    }

    fun playlist(item: LibraryItem.Track) {
        clearFailure()
        openPlaylist(onFailure = { mutableFailure.value = RowFailure(item, null) }) {
            val stored = library.tracks(item).filter { it.feedGuid == item.feedGuid }
            if (stored.isNotEmpty()) stored
            else {
                if (hasNoPage(item.feedGuid, item.trackGuid)) throw LibraryAddException.UnresolvedTrack()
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

    private fun openPlaylist(selected: Int = 1, onFailure: () -> Unit = {}, read: suspend () -> List<LibraryTrack>) {
        if (playlistLoading.value) return
        playlistFailure.value = false
        playlistLoading.value = true
        viewModelScope.launch {
            try {
                library.selectPlaylist(read(), selected)
            } catch (_: LibraryAddException) {
                playlistFailure.value = true
                onFailure()
            } catch (_: LibraryBindingException) {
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

    /** The result names each track that the batch cannot use, also after a page read that fails. */
    private suspend fun batchTracks(items: List<FeedPageItem>, source: FeedPageView?): LibraryBatchTracks {
        val batch = items.map { LibraryBatchItem(it, storedTrack(it)) }
        val read = libraryBatchPageOpens(batch).filterIsInstance<FeedPageEvent.Open>()
            .map { open -> source?.takeIf { it.opens(open) } ?: pages.read(open, ready = ::loaded) }
        return libraryBatchTracks(batch, read)
    }

    private fun storedTrack(item: FeedPageItem) =
        library.views.value.allTracks.find { it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid }

    /**
     * The Library gives each stored track, and a page read gives each other track. With [trackPage], one track reads
     * its track page with `libraryAddPageOpen`. The other reads get one release page for each feed
     * and group with `libraryAddTracks`. The result keeps the sequence and each repeated item. A private track that left
     * the Library is not in the result.
     */
    private suspend fun libraryTracks(items: List<FeedPageItem>, source: FeedPageView?, trackPage: Boolean): List<LibraryTrack> {
        val stored = items.associateWith(::storedTrack)
        val missing = items.filter { stored[it] == null && !hasNoPage(it.feedGuid, it.trackGuid) }.distinct()
        val read = when {
            missing.isEmpty() -> emptyList()
            trackPage && missing.size == 1 -> missing.single().let { item ->
                val target = LibraryAddTarget.Track(item.feedGuid, item.trackGuid, item.group)
                val open = libraryAddPageOpen(target) as? FeedPageEvent.Open ?: throw LibraryAddException.UnplayableRelease()
                when (val added = libraryAddItems(target, source?.takeIf { it.opens(open) } ?: pages.read(open, ready = ::loaded))) {
                    is LibraryAddItems.Tracks -> added.tracks
                    is LibraryAddItems.Release -> throw LibraryAddException.UnplayableRelease()
                }
            }
            else -> libraryAddTracks(missing, releasePages(missing, source))
        }
        return items.mapNotNull { item ->
            stored[item] ?: read.find { it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid }
        }.ifEmpty { throw LibraryAddException.UnresolvedTrack() }
    }

    /** Adds the selected page tracks in one Library update, also for a public playlist. */
    fun addTracks(items: List<FeedPageItem>, source: FeedPageView?, download: Boolean, selected: Int = items.size) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            playlistFailure.value = false
            playlistLoading.value = true
            try {
                library.add(listOf(LibraryAddTarget.Tracks(libraryTracks(items, source, trackPage = true))), download = download,
                    selected = selected)
            } catch (_: LibraryAddException) { playlistFailure.value = true }
            catch (_: LibraryBindingException) { playlistFailure.value = true }
            finally { playlistLoading.value = false }
        }
    }

    private val moreFromLock = Mutex()
    private val mutableQueueAlbumLoading = MutableStateFlow(false)
    internal val queueAlbumLoading = mutableQueueAlbumLoading.asStateFlow()

    internal fun addMoreFrom(menuAlbum: QueueMoreAlbum?, queue: StateFlow<QueueView>,
        queueMore: suspend (QueueItem?) -> QueueMore,
        tracksOutsideQueue: (List<LibraryTrack>) -> List<LibraryTrack>,
        addToUpNext: (List<FeedPageItem>, UpNextPlace) -> List<String>,
        onFailure: (QueueAlbumFailure) -> Unit) {
        viewModelScope.launch {
            moreFromLock.withLock {
                var snapshot: QueueView
                var more: QueueMore
                do {
                    snapshot = queue.value
                    more = queueMore(snapshot.current)
                } while (snapshot != queue.value)
                if (menuAlbum == null) {
                    val release = when (more) {
                        is QueueMore.Album -> more.artistRelease
                        is QueueMore.Artist -> more.release
                        is QueueMore.NotAvailable -> null
                    }
                    release?.let { library.addAlbumToQueue(it, it.tracks, addToUpNext) }
                } else {
                    val album = if (snapshot.current?.feedGuid == menuAlbum.feedGuid) {
                        (more as? QueueMore.Album)?.album ?: return@withLock
                    } else menuAlbum
                    try {
                        addMoreFromAlbum(album, tracksOutsideQueue, addToUpNext, onFailure)
                    } catch (_: LibraryBindingException) {
                        onFailure(QueueAlbumFailure.Read(null))
                    }
                }
            }
        }
    }

    private suspend fun addMoreFromAlbum(album: QueueMoreAlbum,
        tracksOutsideQueue: (List<LibraryTrack>) -> List<LibraryTrack>,
        addToUpNext: (List<FeedPageItem>, UpNextPlace) -> List<String>, onFailure: (QueueAlbumFailure) -> Unit) {
        val release = album.release ?: readQueueAlbum(album, onFailure) ?: return
        val tracks = tracksOutsideQueue(release.tracks)
        when {
            tracks.isNotEmpty() -> library.addAlbumToQueue(release, tracks, addToUpNext)
            release.tracks.size <= 1 -> onFailure(QueueAlbumFailure.NoOtherTracks)
            else -> onFailure(QueueAlbumFailure.AllTracksInQueue)
        }
    }

    private suspend fun readQueueAlbum(album: QueueMoreAlbum, onFailure: (QueueAlbumFailure) -> Unit): LibraryRelease? {
        mutableQueueAlbumLoading.value = true
        try {
            val page = pages.readRelease(album.feedGuid, MediumGroup.MUSIC, showAll = true, ready = ::loaded)
            val target = LibraryAddTarget.ReleaseFeed(album.feedGuid, MediumGroup.MUSIC)
            val release = if (page.state is ListState.Failed) null else try {
                (libraryAddItems(target, page) as? LibraryAddItems.Release)?.release
            } catch (_: LibraryAddException) {
                null
            }
            if (release == null) {
                val readError = page.state as? ListState.Failed
                val trackCount = page.release?.trackCount
                val failure = if (readError == null && trackCount != null && trackCount <= 1uL) {
                    QueueAlbumFailure.NoOtherTracks
                } else {
                    QueueAlbumFailure.Read(readError?.text)
                }
                onFailure(failure)
            }
            return release
        } finally {
            mutableQueueAlbumLoading.value = false
        }
    }

    fun clearFailure() { mutableFailure.value = null }

    fun add(item: LibraryItem, download: Boolean = false, selected: Int? = null) {
        clearFailure()
        if (item in adding) return
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val target = item.addTarget
                val open = (runCatching { libraryAddPageOpen(target) }.getOrNull() as? FeedPageEvent.Open)
                    ?.takeUnless { hasNoPage(item.feedGuid, (item as? LibraryItem.Track)?.trackGuid) }
                val page = open?.let {
                    when (item) {
                        is LibraryItem.Release -> pages.readRelease(item.feedGuid, it.group, showAll = true, ready = ::loaded)
                        is LibraryItem.Track -> pages.read(it, showAll = true) { page -> page.canAdd(item) || loaded(page) }
                    }
                }
                if (page == null || !page.canAdd(item) || !library.add(target, page, download, selected)) {
                    mutableFailure.value = RowFailure(item, (page?.state as? ListState.Failed)?.text)
                }
            } finally {
                if (adding[item] == coroutineContext[Job]) {
                    adding.remove(item)
                    mutableAddingItems.value = adding.keys.toSet()
                }
            }
        }
        adding[item] = job
        mutableAddingItems.value = adding.keys.toSet()
        job.start()
    }

    fun upNext(item: LibraryItem, place: UpNextPlace) {
        clearFailure()
        viewModelScope.launch {
            val stored = when (item) {
                is LibraryItem.Release -> library.views.value.releases.find { it.feedGuid == item.feedGuid }
                    ?.takeIf { isPrivateKey(it.feedGuid) }?.tracks
                is LibraryItem.Track -> library.views.value.allTracks.filter {
                    it.feedGuid == item.feedGuid && it.trackGuid == item.trackGuid && isPrivateKey(it.feedGuid)
                }.takeIf { it.isNotEmpty() }
            }
            val page = if (stored == null && !hasNoPage(item.feedGuid, null)) pages.readRelease(item.feedGuid, item.group ?: MediumGroup.MUSIC, showAll = true, ready = ::loaded) else null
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

/** The crate opens no page for a private key, so a read of that page has no end. */
private fun hasNoPage(feedGuid: String, trackGuid: String?) =
    isPrivateKey(feedGuid) || trackGuid?.let(::isPrivateKey) == true

/** A page read ends when it fails or when it has its header. */
private fun loaded(page: FeedPageView) = page.state is ListState.Failed || (page.state == ListState.Idle && page.header != null)

/** The page that holds a selection serves an open of the same release and group. */
private fun FeedPageView.opens(open: FeedPageEvent.Open) = release?.feedGuid == open.feedGuid && group == open.group
