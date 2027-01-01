package org.rainbrook.rainbrook.library

import org.rainbrook.rainbrook.download.DownloadCenter
import org.rainbrook.rainbrook.RainbrookApplication
import kotlinx.coroutines.channels.Channel
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.page.playItem
import kotlin.random.Random
import java.util.UUID
import java.io.IOException
import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.search.NodeOptionsOwner
import org.rainbrook.rainbrook.search.LibraryBinding
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.ListRunner
import org.rainbrook.rainbrook.search.SavedFilterStore
import org.rainbrook.rainbrook.search.catalogFilter
import org.rainbrook.rainbrook.search.listHttp
import uniffi.musicindex_ffi.*

internal fun noticeDurationMillis(context: Context): Long? {
    val usual = 10_000
    val accessibility = context.getSystemService(AccessibilityManager::class.java)
    return when {
        accessibility.isTouchExplorationEnabled -> null
        Build.VERSION.SDK_INT >= 29 -> accessibility.getRecommendedTimeoutMillis(
            usual, AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS,
        ).coerceAtLeast(usual).toLong()
        else -> usual.toLong()
    }
}

data class PlaylistSelection(val tracks: List<LibraryTrack>, val selected: Int = tracks.size)

class LibraryContent(
    private val files: LibraryFiles,
    http: ListHttp,
    private val clock: () -> Long,
    private val unixSeconds: () -> Long,
    private val events: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
    // The app supplies the process lifecycle. Tests supply a LifecycleRegistry.
    @SuppressLint("StaticFieldLeak") private val lifecycle: Lifecycle,
    savedFilter: StateFlow<String>,
    options: Flow<NodeOptions?> = flowOf(null),
    private val undoTime: () -> UndoPillTime = { UndoPillTime.Usual },
    private val restoreUpNext: (List<IndexedQueueItem>) -> Unit = {},
    private val removeAddedFromUpNext: (List<String>) -> Unit = {},
    private val restoreStation: (StationDeletion) -> Unit = {},
    private val privateHttp: suspend (PrivateFeedRequest) -> PrivateFeedResponse = PrivateFeedHttp()::fetch,
    val downloads: DownloadCenter? = null,
    private val downloadSettings: StateFlow<DownloadSettings> = MutableStateFlow(defaultDownloadSettings()),
    initialIndex: String = defaultNode(),
    catalog: Flow<Pair<String, NodeOptions?>> = options.map { initialIndex to it },
    private val language: StateFlow<String>,
    publicPlaylists: StateFlow<Boolean> = MutableStateFlow(true),
    val showExplicit: StateFlow<Boolean> = MutableStateFlow(false),
) : ViewModel() {
    companion object {
        fun create(context: Context, savedFilter: SavedFilterStore, options: NodeOptionsOwner,
            language: StateFlow<String>,
            restoreUpNext: (List<IndexedQueueItem>) -> Unit,
            removeAddedFromUpNext: (List<String>) -> Unit,
            restoreStation: (StationDeletion) -> Unit = {}): LibraryContent {
            val transport = HttpUrlConnectionTransport()
            return LibraryContent(LibraryFiles(context.filesDir),
                listHttp(transport),
                SystemClock::elapsedRealtime, { System.currentTimeMillis() / 1000 },
                Dispatchers.Default.limitedParallelism(1), Dispatchers.IO,
                ProcessLifecycleOwner.get().lifecycle, savedFilter.text, undoTime = {
                    noticeDurationMillis(context)?.let { UndoPillTime.AtLeast(it.toULong()) }
                        ?: UndoPillTime.UntilNextAction
                }, restoreUpNext = restoreUpNext, removeAddedFromUpNext = removeAddedFromUpNext,
                restoreStation = restoreStation, downloads = DownloadCenter.get(context),
                downloadSettings = (context.applicationContext as RainbrookApplication).downloadSettings.settings,
                initialIndex = options.model.value.base,
                catalog = options.catalog, language = language, publicPlaylists = savedFilter.publicPlaylists, showExplicit = savedFilter.showExplicit)
        }
    }

    private var pushArtistsOn: Boolean? = null
    private var model = LibraryModel.withBaseUrl(initialIndex)
    private val downloadEffects = Channel<List<LibraryTrack>>(Channel.UNLIMITED)
    private var binding = LibraryBinding(model, files, unixSeconds, download = ::downloadEffect)

    private fun downloadEffect(tracks: List<LibraryTrack>) {
        if (downloads != null) downloadEffects.trySend(tracks)
    }

    private fun autoDownloadPodcasts(on: Boolean = downloadSettings.value.podcasts.autoDownload) =
        LibraryEvent.AutoDownloadPodcasts(on, clock().toULong(), unixSeconds())
    private val runner = ListRunner(binding, http, clock, viewModelScope, events, io, language)
    private val playlistsModel = PlaylistsModel()
    private val playlistState = MutableStateFlow(playlistsModel.view())
    val playlists = playlistState.asStateFlow()
    private val snapshotState = MutableStateFlow(playlistsModel.snapshot())
    val playlistSnapshot = snapshotState.asStateFlow()
    private val playlistErrorState = MutableStateFlow(false)
    val playlistError = playlistErrorState.asStateFlow()
    val playlistSelection = MutableStateFlow<PlaylistSelection?>(null)
    var playlistDraft: PlaylistSelection? = null

    fun selectPlaylist(tracks: List<LibraryTrack>, selected: Int = tracks.size) {
        playlistSelection.value = PlaylistSelection(tracks, selected)
    }
    private val pillModel = PillModel()
    private val pillState = MutableStateFlow<Pill?>(null)
    val pill: StateFlow<Pill?> = pillState.asStateFlow()
    private val pillArtworkState = MutableStateFlow<Pair<ULong, EntityCoverArt>?>(null)
    internal val pillArtwork = pillArtworkState.asStateFlow()
    private sealed interface Kept {
        data class Library(val items: LibraryBeforeRemoval) : Kept
        data class Heard(val rowId: String) : Kept
        data class Playlists(val snapshot: PlaylistsSnapshot, val reopenId: String?) : Kept
        data class UpNext(val items: List<IndexedQueueItem>) : Kept
        data class Station(val deletion: StationDeletion) : Kept
    }
    private var pendingDownloads: List<String> = emptyList()
    private var kept: Kept? = null
    private sealed interface KeptAddition {
        data class Batch(val changedLibrary: Boolean) : KeptAddition
        data class Playlist(val id: String, val entryIds: List<String>) : KeptAddition
        data class UpNext(val ids: List<String>) : KeptAddition
    }
    private var keptAddition: Pair<ULong, KeptAddition>? = null
    private var removalUndo: ULong? = null
    private var undoNumber = 0uL
    private var pillTimer: Job? = null
    val views = runner.views
    internal suspend fun awaitLoaded() = loaded.await()
    internal fun savedItems() = model.savedItems()
    // A node change or a model replacement can give the same view.
    private val fieldNamesRevision = MutableStateFlow(0L)
    val saved: StateFlow<SavedItems> = views.map { view ->
        SavedItems(view.releases.map { it.feedGuid }.toSet(), view.allTracks.map { it.trackGuid }.toSet())
    }.flowOn(events).stateIn(viewModelScope, SharingStarted.Eagerly, SavedItems())
    private val loaded = CompletableDeferred<Unit>()
    private val firstSegmentState = MutableStateFlow<LibrarySegment?>(null)
    val firstSegment = firstSegmentState.asStateFlow()
    private var indexReady = false
    private var shownSegment: LibrarySegment? = null
    private var searchText = ""
    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> {
                pillEvent(PillEvent.Background)
                send(LibraryEvent.AppPaused)
            }
            Lifecycle.Event.ON_START -> send(LibraryEvent.AppResumed)
            else -> Unit
        }
    }

    init {
        if (downloads != null) viewModelScope.launch(io) {
            downloads.ready.await()
            for (tracks in downloadEffects) downloads.enqueue(tracks)
        }
        viewModelScope.launch(events) {
            language.collect { pillState.value = pillModel.view(language.value).pill }
        }
        viewModelScope.launch {
            val bytes = withContext(io) { Triple(files.readLibrary(), files.readFollows(), files.readPlaylists()) }
            withContext(events) { playlistsModel.update(PlaylistsEvent.Load(bytes.third)); publishPlaylists() }
            var podcastsOn = downloadSettings.value.podcasts.autoDownload
            runner.dispatch {
                buildList {
                    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) add(LibraryEvent.AppPaused)
                    add(binding.clock(clock().toULong()))
                    add(LibraryEvent.Load(bytes.first, bytes.second))
                    add(autoDownloadPodcasts(podcastsOn))
                }
            }
            loaded.complete(Unit)
            launch {
                downloadSettings.map { it.podcasts.autoDownload }.distinctUntilChanged().collect { on ->
                    if (on != podcastsOn) {
                        runner.dispatch { listOf(autoDownloadPodcasts(on)) }
                        podcastsOn = on
                    }
                }
            }
            launch {
                combine(views.map { it.follows }.distinctUntilChanged(), savedFilter) { follows, text -> follows to text }
                    .drop(1).collect { readFollowedFeeds(refresh = true) }
            }
            var index = initialIndex
            combine(savedFilter, catalog, publicPlaylists, showExplicit) { text, selection, on, show ->
                Triple(selection, on, catalogFilter(text, selection.second, show))
            }.distinctUntilChanged()
                .collect { (selection, on, filter) ->
                    val (base, node) = selection
                    val filterEvents = buildList {
                        add(LibraryEvent.PublicPlaylistsFilter(on))
                        if (node != null) add(LibraryEvent.NodeOptions(node))
                        // The filter applies to public playlists and the followed feeds of the Live tab.
                        add(LibraryEvent.Filter(filter))
                    }
                    if (index != base) {
                        runner.replace(http) {
                            indexReady = false
                            val previous = binding.view(language.value)
                            binding.update(LibraryEvent.AppPaused)
                            val library = files.readLibrary()
                            val follows = files.readFollows()
                            // The new binding has no in-memory record for Undo Mark as Heard.
                            if (kept is Kept.Heard) removalUndo?.let {
                                updatePill(PillEvent.Undo(it, clock().toULong()), previous)
                            }
                            // A batch can change the Library with a count of 0, for example when it replaces a release.
                            val batch = keptAddition?.takeIf { (it.second as? KeptAddition.Batch)?.changedLibrary == true }
                            if (batch != null) {
                                // The new model has no record of the Library batch.
                                // Close its pill and keep its items.
                                keptAddition = null
                                updatePill(PillEvent.Undo(batch.first, clock().toULong()), previous)
                            }
                            model = LibraryModel.withBaseUrl(base)
                            binding = LibraryBinding(model, files, unixSeconds, download = ::downloadEffect)
                            binding to buildList {
                                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) add(LibraryEvent.AppPaused)
                                add(binding.clock(clock().toULong()))
                                add(LibraryEvent.Load(library, follows))
                                LibraryList.entries.zip(previous.lists.sorts).forEach { (list, sort) ->
                                    add(LibraryEvent.Sort(list, sort))
                                }
                                add(LibraryEvent.PodcastView(previous.lists.podcasts.view))
                                add(LibraryEvent.Search(searchText))
                                addAll(filterEvents)
                                add(autoDownloadPodcasts())
                                addAll(configureIndex(node))
                            }
                        }
                        index = base
                    } else {
                        runner.dispatch { filterEvents + configureIndex(node) }
                    }
                    fieldNamesRevision.update { it + 1 }
                }
        }
        lifecycle.addObserver(observer)
    }

    /** Asks the crate one time for the first segment, after the load (musicindex ADR 0155 R-NEW-1 item 6). */
    suspend fun prepareFirstSegment() {
        loaded.await()
        runner.read {
            if (firstSegmentState.value == null) {
                firstSegmentState.value = model.firstSegment()?.let(LibrarySegment::fromBinding) ?: LibrarySegment.Artists
            }
        }
    }

    internal suspend fun pushArtists(on: Boolean) {
        loaded.await()
        runner.dispatch {
            pushArtistsOn = on
            if (indexReady) listOf(LibraryEvent.PushArtists(on, clock().toULong(), unixSeconds())) else emptyList()
        }
    }

    private fun send(event: LibraryEvent) {
        viewModelScope.launch { loaded.await(); runner.send(event) }
    }

    private fun publishPlaylists() {
        playlistState.value = playlistsModel.view()
        snapshotState.value = playlistsModel.snapshot()
    }

    private fun savePlaylistChange(change: () -> List<PlaylistsEffect>): Boolean {
        return try {
            val effects = change()
            effects.forEach { effect -> when (effect) {
                is PlaylistsEffect.SavePlaylists -> files.savePlaylists(effect.json)
            } }
            publishPlaylists()
            playlistErrorState.value = false
            effects.isNotEmpty()
        } catch (_: IOException) {
            playlistFailed()
            false
        } catch (_: LibraryBindingException) {
            playlistFailed()
            false
        }
    }

    private fun playlistFailed() {
        playlistsModel.update(PlaylistsEvent.Load(runCatching { files.readPlaylists() }.getOrNull()))
        publishPlaylists()
        playlistErrorState.value = true
    }

    private suspend fun changePlaylist(event: PlaylistsEvent, removal: Removal? = null,
        reopenId: String? = null): Boolean = withContext(events) {
        loaded.await()
        val before = playlistsModel.snapshot()
        if (savePlaylistChange { playlistsModel.update(event) }) {
            if (removal != null) {
                removed(removal, views.value)
                kept = Kept.Playlists(before, reopenId)
            } else updatePill(PillEvent.Action, views.value)
            true
        } else false
    }

    private fun entries(tracks: List<LibraryTrack>) = tracks.map { PersonalPlaylistEntry(UUID.randomUUID().toString(), it) }
    suspend fun createPlaylist(name: String): Boolean {
        val id = UUID.randomUUID().toString()
        val draft = playlistDraft
        val entries = entries(draft?.tracks.orEmpty())
        return addPlaylistEntries(id, entries, draft?.selected ?: 0,
            PlaylistsEvent.Create(id, name, entries, System.currentTimeMillis().toULong()))
    }

    suspend fun addToPlaylist(id: String, tracks: List<LibraryTrack>, selected: Int = tracks.size): Boolean {
        val entries = entries(tracks)
        return addPlaylistEntries(id, entries, selected, PlaylistsEvent.Add(id, entries))
    }

    private suspend fun addPlaylistEntries(id: String, entries: List<PersonalPlaylistEntry>,
        selected: Int, event: PlaylistsEvent): Boolean = withContext(events) {
        loaded.await()
        if (!savePlaylistChange { playlistsModel.update(event) }) return@withContext false
        if (selected > 1 && entries.isNotEmpty()) {
            val playlist = playlistState.value.playlists.first { it.id == id }
            added(++undoNumber, Addition(AddedTo.Playlist(playlist.name), selected.toUInt(), entries.size.toUInt()),
                KeptAddition.Playlist(id, entries.map { it.id }))
        } else updatePill(PillEvent.Action, views.value)
        true
    }
    fun movePlaylist(id: String, from: Int, to: Int) {
        viewModelScope.launch { changePlaylist(PlaylistsEvent.Move(id, listOf(from.toUInt()), to.toUInt())) }
    }
    fun removePlaylistEntry(id: String, entry: PersonalPlaylistEntry) = removePlaylistEntry(id, listOf(entry))
    fun removePlaylistEntry(id: String, entries: List<PersonalPlaylistEntry>) {
        if (entries.isEmpty()) return
        viewModelScope.launch { changePlaylist(PlaylistsEvent.Remove(id, entries.map { it.id }),
            Removal(RemovedItem.TRACK, entries.first().track.title, entries.size.toUInt())) }
    }
    fun deletePlaylist(playlist: PersonalPlaylist, onPageDeleted: (() -> Unit)? = null) {
        viewModelScope.launch {
            val removed = changePlaylist(PlaylistsEvent.Delete(playlist.id), Removal(RemovedItem.PLAYLIST, playlist.name, 1u),
                reopenId = playlist.id.takeIf { onPageDeleted != null })
            if (removed) onPageDeleted?.invoke()
        }
    }

    private val privateRefresh = Mutex()

    private suspend fun fetchPrivateFeed(step: PrivateFeedStep): PrivateFeedOutcome = when (step) {
        is PrivateFeedStep.Done -> step.outcome
        is PrivateFeedStep.Request -> {
            val response = withContext(io) { privateHttp(step.request) }
            currentCoroutineContext().ensureActive()
            privateFeedFinish(step.request, response)
        }
    }

    suspend fun addPrivateFeed(url: String): PrivateFeedFetchError? {
        loaded.await()
        val outcome = fetchPrivateFeed(privateFeedAdd(url.trim(), System.currentTimeMillis().toULong()))
        currentCoroutineContext().ensureActive()
        outcome.error?.let { return it }
        val feed = outcome.feed ?: return PrivateFeedFetchError.UNREADABLE
        val releaseId = UUID.randomUUID().toString()
        runner.dispatch { updatePill(PillEvent.Action, it) + LibraryEvent.AddPrivateFeed(feed, outcome.source, releaseId,
            feed.items.map { UUID.randomUUID().toString() }) }
        val release = views.value.releases.find { it.feedGuid == "private:$releaseId" }
        if (release != null && downloads != null) {
            downloads.ready.await()
            downloads.enqueueAdded(listOf(LibraryAddItems.Release(release)))
        }
        return null
    }

    suspend fun refreshPrivateFeeds() {
        loaded.await()
        if (!privateRefresh.tryLock()) return
        try {
            for (entry in views.value.privateFeeds) {
                val before = views.value
                if (!before.privateFeeds.contains(entry)) continue
                val release = before.releases.find { it.feedGuid == entry.feedGuid } ?: continue
                try {
                    val outcome = fetchPrivateFeed(privateFeedRefresh(entry.source, System.currentTimeMillis().toULong()))
                    currentCoroutineContext().ensureActive()
                    runner.dispatch { current ->
                        if (current.privateFeeds == before.privateFeeds && current.releases.contains(release)) {
                            listOf(LibraryEvent.ApplyPrivateFeed(entry.feedGuid, outcome,
                                before.allTracks.filter { downloads?.hasDownload(it.trackGuid) == true }.map { it.trackGuid },
                                outcome.feed?.items.orEmpty().map { UUID.randomUUID().toString() }))
                        } else emptyList()
                    }
                } catch (_: IOException) {
                } catch (_: LibraryBindingException) {
                }
            }
        } finally { privateRefresh.unlock() }
    }

    fun readFollowedFeeds(refresh: Boolean = false) {
        viewModelScope.launch {
            loaded.await()
            runner.dispatch { if (indexReady) followedFeedEvents(refresh) else emptyList() }
        }
    }

    private fun followedFeedEvents(refresh: Boolean): List<LibraryEvent> {
        val now = binding.clock(clock().toULong())
        return listOf(now, LibraryEvent.ReadFollowedFeeds(now.nowMs, now.unixSecs, refresh))
    }

    private fun configureIndex(options: NodeOptions?): List<LibraryEvent> {
        if (indexReady || options == null) return emptyList()
        indexReady = true
        return buildList {
            addAll(followedFeedEvents(refresh = false))
            shownSegment?.let { addAll(segmentEvents(it)) }
            pushArtistsOn?.let { add(LibraryEvent.PushArtists(it, clock().toULong(), unixSeconds())) }
        }
    }

    fun played(event: LibraryEvent.Played) = send(event)
    fun markHeard(rowId: String) {
        viewModelScope.launch {
            loaded.await()
            runner.send({ view ->
                if (view.lists.new.sections.any { section -> section.rows.any { it.id == rowId } })
                    listOf(LibraryEvent.MarkHeard(rowId))
                else emptyList()
            }) { before, after ->
                if (before.lists.new != after.lists.new) {
                    removed(Removal(RemovedItem.HEARD, "", 1u), after)
                    kept = Kept.Heard(rowId)
                }
            }
        }
    }

    fun search(text: String) {
        viewModelScope.launch {
            loaded.await()
            runner.send({
                searchText = text
                listOf(LibraryEvent.Search(text))
            })
        }
    }
    fun selectPodcastView(view: PodcastView) = send(LibraryEvent.PodcastView(view))
    fun sort(list: LibraryList, sort: ListSort) = send(LibraryEvent.Sort(list, sort))
    fun removeRelease(feedGuid: String) = remove({ listOf(LibraryEvent.RemoveRelease(feedGuid)) }) { view ->
        view.releases.find { it.feedGuid == feedGuid }?.let { Removal(RemovedItem.RELEASE, it.title, 1u) }
    }
    fun removeTrack(trackGuid: String) = remove({ listOf(LibraryEvent.RemoveTrack(trackGuid)) }) { view ->
        view.allTracks.find { it.trackGuid == trackGuid }?.let { Removal(RemovedItem.TRACK, it.title, 1u) }
    }
    /**
     * Rainbrook ADR 0044 items 23 and 24: removes the selected items with one undo pill. A selected artist stands for
     * each release and each single track of its feeds.
     */
    fun removeSelection(selection: LibrarySelectionItems) = remove({ view ->
        when (selection) {
            is LibrarySelectionItems.Artists -> view.releases.filter { it.feedGuid in selection.feedGuids }
                .map { LibraryEvent.RemoveRelease(it.feedGuid) } +
                view.singleTracks.filter { it.feedGuid in selection.feedGuids }.map { LibraryEvent.RemoveTrack(it.trackGuid) }
            is LibrarySelectionItems.Releases -> selection.feedGuids.map { LibraryEvent.RemoveRelease(it) }
            is LibrarySelectionItems.Tracks -> selection.trackGuids.map { LibraryEvent.RemoveTrack(it) }
        }
    }) { Removal(selection.item, selection.titles.firstOrNull().orEmpty(), selection.titles.size.toUInt()) }
    private fun remove(events: (LibraryView) -> List<LibraryEvent>, removal: (LibraryView) -> Removal?) {
        viewModelScope.launch {
            loaded.await()
            downloads?.ready?.await()
            runner.send(events) { before, after ->
                if (before.releases != after.releases || before.singleTracks != after.singleTracks) {
                    removal(before)?.let {
                        removed(it, after)
                        val remaining = after.allTracks.map { it.trackGuid }.toSet()
                        markDownloads(before.allTracks.filterNot { it.trackGuid in remaining }.map { it.trackGuid })
                        kept = Kept.Library(LibraryBeforeRemoval(before, after))
                    }
                }
            }
        }
    }

    private fun removed(removal: Removal, view: LibraryView) {
        val undo = ++undoNumber
        updatePill(PillEvent.Removed(undo, removal, undoTime(), clock().toULong()), view)
        removalUndo = undo
    }

    private fun added(undo: ULong, addition: Addition, value: KeptAddition, artwork: EntityCoverArt? = null) {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        updatePill(PillEvent.Added(undo, addition, undoTime(), clock().toULong()), views.value,
            artwork?.let { undo to it } ?: pillArtworkState.value)
        if (pillState.value?.undo == undo) keptAddition = undo to value
    }

    private fun undoAddition(undo: ULong, value: KeptAddition) {
        when (value) {
            is KeptAddition.Batch -> {
                val laterDownloads = downloads?.laterDownloads(undo).orEmpty()
                val keep = model.batchKept(undo, laterDownloads)
                runner.sendNow(LibraryEvent.UndoAddBatch(undo, laterDownloads))
                downloads?.let { it.send(DownloadEvent.UndoEnqueueBatch(undo, keep, it.now())) }
            }
            is KeptAddition.Playlist -> savePlaylistChange {
                playlistsModel.update(PlaylistsEvent.Remove(value.id, value.entryIds))
            }
            is KeptAddition.UpNext -> viewModelScope.launch(Dispatchers.Main.immediate) {
                removeAddedFromUpNext(value.ids)
            }
        }
    }

    private fun updatePill(event: PillEvent, now: LibraryView,
        artwork: Pair<ULong, EntityCoverArt>? = pillArtworkState.value,
        onPlaylistRestored: ((PersonalPlaylist) -> Unit)? = null): List<LibraryEvent> {
        val restore = mutableListOf<LibraryEvent>()
        for (end in pillModel.update(event)) {
            val undo = when (end) {
                is UndoEnd.PutBack -> end.undo
                is UndoEnd.Discard -> end.undo
                is UndoEnd.KeepAddition -> end.undo
            }
            val addition = keptAddition?.takeIf { it.first == undo }
            if (addition != null) {
                keptAddition = null
                if (end is UndoEnd.PutBack) undoAddition(undo, addition.second)
            } else if (undo == removalUndo) {
                if (end is UndoEnd.PutBack) {
                    when (val value = kept) {
                        is Kept.Library -> restore += restoreEvents(value.items, now)
                        is Kept.Heard -> restore += LibraryEvent.UndoMarkHeard(value.rowId)
                        is Kept.Playlists -> {
                            val saved = savePlaylistChange { playlistsModel.restore(value.snapshot) }
                            if (saved && value.reopenId != null && onPlaylistRestored != null) {
                                playlistState.value.playlists.find { it.id == value.reopenId }?.let { playlist ->
                                    viewModelScope.launch(Dispatchers.Main.immediate) { onPlaylistRestored(playlist) }
                                }
                            }
                        }
                        is Kept.Station -> viewModelScope.launch(Dispatchers.Main.immediate) {
                            restoreStation(value.deletion)
                        }
                        is Kept.UpNext -> viewModelScope.launch(Dispatchers.Main.immediate) {
                            restoreUpNext(value.items)
                        }
                        null -> Unit
                    }
                }
                downloads?.let { center ->
                    if (end is UndoEnd.PutBack) {
                        center.send(DownloadEvent.Keep(pendingDownloads, center.now()))
                    } else center.send(DownloadEvent.Commit(pendingDownloads, center.now()))
                }
                pendingDownloads = emptyList()
                kept = null
                removalUndo = null
            }
        }
        val visible = pillModel.view(language.value).pill
        pillArtworkState.value = artwork?.takeIf { it.first == visible?.undo }
        pillState.value = visible
        pillTimer?.cancel()
        pillTimer = pillState.value?.endsAtMs?.let { at ->
            viewModelScope.launch(events) {
                val nowMs = clock().toULong()
                delay(if (at > nowMs) (at - nowMs).coerceAtMost(Long.MAX_VALUE.toULong()).toLong() else 0)
                pillEvent(PillEvent.Clock(clock().toULong()))
            }
        }
        return restore
    }

    private fun pillEvent(event: PillEvent, onPlaylistRestored: ((PersonalPlaylist) -> Unit)? = null) {
        viewModelScope.launch {
            loaded.await()
            runner.send({ updatePill(event, it, onPlaylistRestored = onPlaylistRestored) })
        }
    }

    fun removedFromUpNext(items: List<IndexedQueueItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            loaded.await()
            runner.send({ emptyList() }) { _, after ->
                removed(Removal(RemovedItem.TRACK, items.first().item.title, items.size.toUInt()), after)
                kept = Kept.UpNext(items)
            }
        }
    }

    fun removedStation(deletion: StationDeletion) {
        val name = when (val source = deletion.station.source) {
            is StationSource.Typed -> source.name
            is StationSource.Feed -> source.title
        }
        viewModelScope.launch {
            loaded.await()
            runner.send({ emptyList() }) { _, after ->
                removed(Removal(RemovedItem.STATION, name, 1u), after)
                kept = Kept.Station(deletion)
            }
        }
    }

    internal suspend fun randomAlbum(queueFeedGuids: List<String>, seed: ULong = 0uL): RandomAlbum =
        runner.read { model.randomAlbum(queueFeedGuids, seed) }
            ?: RandomAlbum.NotAvailable(QueueToolReason.LIBRARY_NOT_READ)

    internal suspend fun queueMore(queue: PlaybackQueue, albumTitle: String?): QueueMore =
        runner.read { model.queueMore(queue, albumTitle) }
            ?: QueueMore.NotAvailable(QueueToolReason.LIBRARY_NOT_READ)

    internal fun addRandomAlbum(queueFeedGuids: () -> List<String>,
        addToUpNext: (List<FeedPageItem>, UpNextPlace) -> List<String>) {
        viewModelScope.launch {
            loaded.await()
            val seed = Random.nextLong().toULong()
            var guids: List<String>
            var album: LibraryRelease?
            // The queue can change during the Library read.
            do {
                guids = queueFeedGuids()
                album = (randomAlbum(guids, seed) as? RandomAlbum.Available)?.release
            } while (guids != queueFeedGuids())
            if (album == null) return@launch
            addAlbumToQueue(album, album.tracks, addToUpNext)
        }
    }

    internal fun addAlbumToQueue(album: LibraryRelease, tracks: List<LibraryTrack>,
        addToUpNext: (List<FeedPageItem>, UpNextPlace) -> List<String>) {
        if (tracks.isEmpty()) return
        val ids = addToUpNext(tracks.map { it.playItem() }, UpNextPlace.END)
        val artwork = album.artworkUrl?.let { EntityCoverArt.Image(Cover(it, keyCoverSource(album.feedGuid))) }
            ?: EntityCoverArt.Placeholder
        showQueueAddition(AddedTo.UpNextAlbum(album.title), ids, ids.size, artwork)
    }

    fun addedToUpNext(place: UpNextPlace, ids: List<String>, selected: Int = ids.size) =
        showQueueAddition(AddedTo.UpNext(place), ids, selected)

    private fun showQueueAddition(destination: AddedTo, ids: List<String>, selected: Int,
        artwork: EntityCoverArt? = null) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            loaded.await()
            runner.send({ emptyList() }) { _, _ ->
                added(++undoNumber, Addition(destination, selected.toUInt(), ids.size.toUInt()),
                    KeptAddition.UpNext(ids), artwork)
            }
        }
    }

    private var shown = 0uL
    /** Returns true one time for each pill. A new activity does not announce the same pill again (ADR 0007 R-UNDO-3). */
    fun firstShow(number: ULong): Boolean = (number != shown).also { shown = number }
    fun undo(number: ULong, onPlaylistRestored: ((PersonalPlaylist) -> Unit)? = null) =
        pillEvent(PillEvent.Undo(number, clock().toULong()), onPlaylistRestored)
    fun action() = pillEvent(PillEvent.Action)
    private fun sendAction(event: LibraryEvent) {
        viewModelScope.launch {
            loaded.await()
            runner.send({ updatePill(PillEvent.Action, it) + event })
        }
    }
    fun follow(follow: Follow) = sendAction(LibraryEvent.Follow(follow))
    fun unfollow(follow: Follow) = sendAction(LibraryEvent.Unfollow(follow.kind, follow.key))
    fun tracks(item: LibraryItem): List<LibraryTrack> = when (item) {
        is LibraryItem.Release -> views.value.releases.find { it.feedGuid == item.feedGuid }?.tracks.orEmpty()
        is LibraryItem.Track -> views.value.allTracks.filter { it.trackGuid == item.trackGuid }
    }
    fun itemState(item: LibraryItem): LibraryItemState {
        val view = views.value
        return when (item) {
            is LibraryItem.Track -> downloads?.trackState(item.trackGuid, view.allTracks.any { it.trackGuid == item.trackGuid })
                ?: saved.value.state(item)
            is LibraryItem.Release -> downloads?.releaseState(view.releases.any { it.feedGuid == item.feedGuid },
                tracks(item).map { DownloadTrack(it.trackGuid, true) }) ?: saved.value.state(item)
        }
    }

    /**
     * The state of the button of a release page. A saved release has the state of its Library row. A release that is not
     * saved has the state of its page tracks (musicindex ADR 0179 R-LIBRARY-7 item 11).
     */
    fun pageReleaseState(release: LibraryItem.Release, inLibrary: Boolean, trackGuids: List<String>): LibraryItemState =
        if (inLibrary) itemState(release)
        else downloads?.releaseState(false, trackGuids.map { DownloadTrack(it, true) }) ?: LibraryItemState.NotInLibrary

    fun pageDownloads(tracks: List<Pair<LibraryItem.Track?, PlayBlock?>>, complete: Boolean): PageDownloads {
        val ready = downloads?.ready?.let { it.isCompleted && !it.isCancelled } == true
        return PageDownloads(complete, tracks.map { (item, block) ->
            PageTrackDownload(if (ready && item != null) itemState(item) else null, block)
        })
    }
    fun stopDownload(item: LibraryItem) = stopDownloads(tracks(item).map { it.trackGuid })
    /** Stops the downloads that wait or run, and keeps the complete files. */
    fun stopDownloads(trackGuids: List<String>) { downloads?.send(DownloadEvent.Stop(trackGuids, downloads.now())) }
    fun downloadStored(item: LibraryItem) = downloadTracks(tracks(item))
    fun removeDownload(item: LibraryItem) {
        viewModelScope.launch {
            loaded.await()
            downloads?.ready?.await()
            val tracks = tracks(item)
            removeDownloads(tracks.map { it.trackGuid }, tracks.firstOrNull()?.title.orEmpty(), tracks.size)
        }
    }
    /** Rainbrook ADR 0044 item 24: removes the downloads of the selected items with one undo pill. */
    fun removeSelectedDownloads(tracks: List<LibraryTrack>, titles: List<String>) {
        viewModelScope.launch {
            loaded.await()
            downloads?.ready?.await()
            val guids = tracks.map { it.trackGuid }.filter { downloads?.hasDownload(it) == true }
            if (guids.isNotEmpty()) removeDownloads(guids, titles.firstOrNull().orEmpty(), titles.size)
        }
    }
    fun removePageDownloads(trackGuids: List<String>, title: String, all: Boolean) {
        viewModelScope.launch {
            loaded.await()
            downloads?.ready?.await()
            val item = if (all) RemovedItem.ALL_DOWNLOADS else RemovedItem.DOWNLOAD
            removeDownloads(trackGuids.distinct(), title, onlyAvailable = true, item = item)
        }
    }
    private fun removeDownloads(guids: List<String>, title: String, count: Int = guids.size,
        onlyAvailable: Boolean = false, item: RemovedItem = RemovedItem.DOWNLOAD) {
        runner.send({ emptyList() }) { _, after ->
            val removed = if (onlyAvailable) guids.filter { downloads?.hasDownload(it) == true } else guids
            if (onlyAvailable && removed.isEmpty()) return@send
            val removedCount = if (onlyAvailable) removed.size else count
            removed(Removal(item, title, removedCount.toUInt()), after)
            markDownloads(removed)
        }
    }
    private fun markDownloads(guids: List<String>) {
        val center = downloads ?: return
        pendingDownloads = guids
        center.send(DownloadEvent.MarkForDeletion(guids, center.now()))
    }
    fun downloadTracks(tracks: List<LibraryTrack>) =
        addResolved(listOf(LibraryAddItems.Tracks(tracks)), tracks, tracks.size, download = true)

    fun add(target: LibraryAddTarget, page: FeedPageView? = null, download: Boolean = false,
        selected: Int? = null): Boolean = add(listOf(target), page, download, selected)

    fun add(targets: List<LibraryAddTarget>, page: FeedPageView? = null, download: Boolean = false,
        selected: Int? = null): Boolean {
        return try {
            val items = targets.map { libraryAddItems(it, page) }
            val tracks = items.flatMap { item -> when (item) {
                is LibraryAddItems.Release -> item.release.tracks
                is LibraryAddItems.Tracks -> item.tracks
            } }
            val count = selected ?: if (download) tracks.size else items.sumOf { item -> when (item) {
                is LibraryAddItems.Release -> 1
                is LibraryAddItems.Tracks -> item.tracks.size
            } }
            addResolved(items, tracks, count, download)
            true
        } catch (_: LibraryAddException) { false }
    }

    private fun addResolved(items: List<LibraryAddItems>, tracks: List<LibraryTrack>, selected: Int, download: Boolean) {
        if (selected == 0 || tracks.isEmpty() && items.none { it is LibraryAddItems.Release }) return
        viewModelScope.launch {
            loaded.await()
            downloads?.ready?.await()
            if (download && tracks.isNotEmpty()) {
                val blocks = tracks.map { playBlock(it.isExplicit, showExplicit.value) }
                if (blocks.all { it != null }) {
                    org.rainbrook.rainbrook.player.PlaybackCenter.showPlayBlock(requireNotNull(blocks.first()))
                    return@launch
                }
            }
            var undo = 0uL
            runner.send({ view ->
                if (selected > 1) {
                    undo = ++undoNumber
                    listOf(LibraryEvent.AddBatch(undo, items))
                } else updatePill(PillEvent.Action, view) + items.map { LibraryEvent.Add(it) }
            }) { before, after ->
                if (selected > 1) {
                    if (download) downloads?.enqueueBatch(undo, tracks)
                    else downloads?.enqueueAdded(items, undo)
                    val to = when {
                        download -> AddedTo.Downloads
                        items.all { it is LibraryAddItems.Release } -> AddedTo.LibraryReleases
                        else -> AddedTo.LibraryTracks
                    }
                    val count = if (download) downloads?.batchCount(undo) ?: 0u else model.batchCount(undo)
                    val changed = before.releases != after.releases || before.singleTracks != after.singleTracks
                    added(undo, Addition(to, selected.toUInt(), count), KeptAddition.Batch(changed))
                } else if (download) downloads?.enqueue(tracks)
                else downloads?.enqueueAdded(items)
            }
        }
    }

    fun shown(segment: LibrarySegment) {
        viewModelScope.launch {
            loaded.await()
            runner.dispatch {
                shownSegment = segment
                if (indexReady) segmentEvents(segment) else emptyList()
            }
        }
    }
    private fun segmentEvents(segment: LibrarySegment): List<LibraryEvent> = when (segment) {
        LibrarySegment.Artists -> listOf(LibraryEvent.ReadArtistFacts(clock().toULong(), unixSeconds(), false))
        LibrarySegment.Playlists -> listOf(LibraryEvent.ReadPublicData(clock().toULong(), unixSeconds()))
        else -> emptyList()
    }

    /** The saved episodes of a show. The flow gives no list before the Library loads, so a page shows no false empty text. */
    fun showEpisodes(feedGuid: String) = views.map { loaded.await(); withContext(events) { model.showEpisodes(feedGuid) } }
    fun fieldNames(field: LibraryNameField, prefix: String): Flow<List<LibraryNameRow>> =
        combine(views, fieldNamesRevision) { _, _ -> model.fieldNames(field, prefix) }
            .flowOn(events).distinctUntilChanged()
    fun containsFeed(feedGuid: String) = views.map { withContext(events) { model.containsFeed(feedGuid) } }
    fun containsTrack(trackGuid: String) = views.map { withContext(events) { model.containsTrack(trackGuid) } }
    /** The rows of the **Live** section of an artist page (Rainbrook ADR 0058 item 34). The binding selects them. */
    fun liveRows(follow: Follow, liveTab: Flow<LiveTabView>): Flow<List<LiveTabRow>> =
        combine(views, liveTab) { _, tab -> model.liveRows(follow, tab) }.flowOn(events).distinctUntilChanged()
    fun isFollowed(follow: Follow) = views.map { withContext(events) { model.isFollowed(follow.kind, follow.key) } }

    override fun onCleared() {
        lifecycle.removeObserver(observer)
        runner.close {
            pillTimer?.cancel()
            keptAddition = null
            kept = null
            pillModel.close()
            playlistsModel.close()
        }
    }
}
