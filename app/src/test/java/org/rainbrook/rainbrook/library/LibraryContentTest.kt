package org.rainbrook.rainbrook.library

import androidx.lifecycle.*
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.test.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.download.DownloadCenter
import org.rainbrook.rainbrook.download.DownloadFiles
import org.rainbrook.rainbrook.download.DownloadTasks
import org.rainbrook.rainbrook.page.PageModels
import org.rainbrook.rainbrook.page.playItem
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.MemorySavedFilterValues
import org.rainbrook.rainbrook.search.SavedFilterStore
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryContentTest {
    @get:Rule val temporary = TemporaryFolder()
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @Test fun firstSegmentWaitsForStoredRowsAndDoesNotNeedNodeOptions() = runTest {
        withFirstSegmentContent(LibraryFiles(temporary.newFolder())) { model, _ ->
            assertEquals(firstSegmentRule, LibrarySegment.Artists, model.firstSegment.value)
        }
        val files = LibraryFiles(temporary.newFolder()).apply { saveFollows(storedNewRow.toByteArray()) }
        withFirstSegmentContent(files) { model, _ ->
            assertEquals(firstSegmentRule, 1u, model.views.value.lists.new.count)
            assertEquals(firstSegmentRule, LibrarySegment.New, model.firstSegment.value)
        }
    }

    @Test fun laterNewRowsAndNodeChangesKeepTheFirstSegment() = runTest {
        val files = LibraryFiles(temporary.newFolder()).apply { saveFollows(storedNewRow.toByteArray()) }
        withFirstSegmentContent(files, beforeShow = { model ->
            runCurrent()
            assertNull(firstSegmentRule, model.firstSegment.value)
            model.markHeard("curator:list")
            runCurrent()
            assertEquals(firstSegmentRule, 0u, model.views.value.lists.new.count)
        }) { model, catalog ->
            assertEquals(firstSegmentRule, LibrarySegment.Artists, model.firstSegment.value)
            val undo = model.pill.value?.undo
            assertNotNull(firstSegmentRule, undo)
            model.undo(requireNotNull(undo))
            runCurrent()
            assertEquals(firstSegmentRule, 1u, model.views.value.lists.new.count)
            assertEquals(firstSegmentRule, LibrarySegment.Artists, model.firstSegment.value)
            model.prepareFirstSegment()
            assertEquals(firstSegmentRule, LibrarySegment.Artists, model.firstSegment.value)

            catalog.value = "https://new-index.example" to null
            runCurrent()
            assertEquals(firstSegmentRule, 1u, model.views.value.lists.new.count)
            assertEquals(firstSegmentRule, LibrarySegment.Artists, model.firstSegment.value)
            model.prepareFirstSegment()
            assertEquals(firstSegmentRule, LibrarySegment.Artists, model.firstSegment.value)
        }
    }

    private suspend fun TestScope.withFirstSegmentContent(
        files: LibraryFiles,
        beforeShow: (LibraryContent) -> Unit = {},
        test: suspend (LibraryContent, MutableStateFlow<Pair<String, NodeOptions?>>) -> Unit,
    ) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val initial = "https://old-index.example"
        val catalog = MutableStateFlow<Pair<String, NodeOptions?>>(initial to null)
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val model = LibraryContent(files, { _, _, _ -> error(firstSegmentRule) },
            { testScheduler.currentTime }, { 1_800_000_000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), initialIndex = initial, catalog = catalog, language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("library", model) }
        try {
            beforeShow(model)
            val show = launch { model.prepareFirstSegment() }
            assertNull(firstSegmentRule, model.firstSegment.value)
            show.join()
            test(model, catalog)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private val firstSegmentRule = "musicindex ADR 0155 R-NEW-1"
    private val storedNewRow = """
        {"follows":[],"newItems":{"curators":[{"playlistGuid":"list","title":"List",
        "curatorKey":"key","curatorName":"Name","foundAt":1}]}}
    """.trimIndent()

    @Test fun loadsSearchesSortsAndPersistsEditsThroughOneOwner() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val files = LibraryFiles(temporary.root)
        files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes())
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val store = ViewModelStore()
        val options = MutableStateFlow<NodeOptions?>(null)
        val filter = MutableStateFlow("")
        val model = LibraryContent(files, { _, _, _ -> error("No request was expected") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, filter, options, language = MutableStateFlow("en"))
        store.put("library", model)
        try {
            runCurrent()
            val release = model.views.value.releases.first()
            val memberships = mutableListOf<Boolean>()
            val collecting = backgroundScope.launch { model.containsFeed(release.feedGuid).collect { memberships.add(it) } }
            val names = mutableListOf<List<LibraryNameRow>>()
            val naming = backgroundScope.launch {
                model.fieldNames(LibraryNameField.RELEASE, release.title).collect { names.add(it) }
            }
            model.search(release.title)
            runCurrent()
            assertTrue(model.views.value.lists.search.isNotEmpty())
            assertTrue(memberships.isNotEmpty())
            assertTrue(memberships.all { it })
            assertEquals(release.title, names.last().single().name)
            model.sort(LibraryList.RELEASES, ListSort.Z_TO_A)
            runCurrent()
            assertEquals(ListSort.Z_TO_A, model.views.value.lists.sorts[1])
            val releasesBefore = model.views.value.lists.releases
            val searchBefore = model.views.value.lists.search
            val namesBefore = names.last()
            options.value = nodeOptions(200u, "{}".toByteArray())
            filter.value = "-artist:\"${release.artist}\""
            runCurrent()
            assertEquals(releasesBefore, model.views.value.lists.releases)
            assertEquals(searchBefore, model.views.value.lists.search)
            assertEquals(namesBefore, names.last())
            model.removeRelease(release.feedGuid)
            runCurrent()
            assertEquals(false, memberships.last())
            assertEquals(release.title, names.last().single().name)
            LibraryModel().use { restored ->
                restored.update(LibraryEvent.Load(files.readLibrary(), files.readFollows()))
                assertFalse(restored.containsFeed(release.feedGuid))
            }
            for (track in model.views.value.singleTracks.filter { it.releaseTitle == release.title }) {
                model.removeTrack(track.trackGuid)
                runCurrent()
            }
            assertTrue(names.last().isEmpty())
            collecting.cancel()
            naming.cancel()
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun followMembershipUsesBindingKeyRulesAndChangesWithTheView() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val store = ViewModelStore()
        val model = LibraryContent(LibraryFiles(temporary.root), { _, _, _ -> HttpResult(200, "{}".toByteArray()) },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, MutableStateFlow(""), MutableStateFlow(null), language = MutableStateFlow("en"))
        store.put("library", model)
        try {
            val follow = Follow(FollowKind.CURATOR, "café", "Curator")
            val values = mutableListOf<Boolean>()
            val collecting = backgroundScope.launch { model.isFollowed(follow.copy(key = "cafe\u0301")).collect { values.add(it) } }
            runCurrent()
            assertEquals(false, values.last())
            model.follow(follow)
            runCurrent()
            assertEquals(true, values.last())
            model.unfollow(follow)
            runCurrent()
            assertEquals(false, values.last())
            collecting.cancel()
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun indexChangeKeepsLibraryFollowsAndPlaylistsAndUsesTheNewBase() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val files = LibraryFiles(temporary.root)
        files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes())
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val store = ViewModelStore()
        val urls = mutableListOf<String>()
        val options = nodeOptions(200u, """{"capabilities":["playlist_links"],
            "include_params":{"feed_list":["link_facts"]},
            "list_filters":{"feeds/recent":{"feed":["not_host"]}}}""".toByteArray())
        val values = MemorySavedFilterValues("-host:wavlake.com -artist:Ada")
        SavedFilterStore(values).setPublicPlaylists(false)
        val filter = SavedFilterStore(values)
        val initial = "https://old-index.example"
        val replacement = "https://new-index.example"
        val catalog = MutableStateFlow<Pair<String, NodeOptions?>>(initial to options)
        val model = LibraryContent(files, { url, _, _ ->
            urls.add(url)
            HttpResult(200, """{"data":[],"pagination":{"has_more":false,"cursor":null},
                "meta":{"api_version":"v1","node_pubkey":"test"}}""".toByteArray())
        }, { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, filter.text, initialIndex = initial, catalog = catalog, language = MutableStateFlow("en"),
            publicPlaylists = filter.publicPlaylists)
        store.put("library", model)
        try {
            runCurrent()
            val before = model.views.value
            val follow = Follow(FollowKind.CURATOR, "curator", "Curator")
            model.follow(follow)
            model.playlistDraft = PlaylistSelection(before.allTracks.take(1))
            assertTrue(model.createPlaylist("Favorites"))
            runCurrent()
            val playlists = model.playlists.value
            model.shown(LibrarySegment.Playlists)
            runCurrent()
            assertEquals(FilterState.Off, model.views.value.publicFilter)
            assertTrue(urls.toString(), urls.any { "medium=musicL" in it })
            assertFalse(urls.any { "not_host=" in it })

            filter.setPublicPlaylists(true)
            runCurrent()
            assertTrue(urls.toString(), urls.any { "medium=musicL" in it && "not_host=wavlake.com" in it })
            assertTrue(model.views.value.publicFilter is FilterState.Partial)

            filter.setPublicPlaylists(false)
            runCurrent()
            assertEquals(FilterState.Off, model.views.value.publicFilter)
            val added = before.allTracks.take(2).mapIndexed { index, track -> track.copy(trackGuid = "batch-$index") }
            assertTrue(model.add(LibraryAddTarget.Tracks(added)))
            runCurrent()
            val undo = requireNotNull(model.pill.value?.undo)
            val keptTracks = model.views.value.allTracks
            assertTrue(keptTracks.map { it.trackGuid }.containsAll((before.allTracks + added).map { it.trackGuid }))

            urls.clear()
            catalog.value = replacement to options
            runCurrent()
            model.shown(LibrarySegment.Playlists)
            runCurrent()
            assertEquals(before.releases, model.views.value.releases)
            assertNull(model.pill.value)
            model.undo(undo)
            runCurrent()
            assertEquals(keptTracks, model.views.value.allTracks)
            assertTrue(follow in model.views.value.follows)
            assertEquals(playlists, model.playlists.value)
            assertTrue(urls.isNotEmpty())
            assertTrue(urls.toString(), urls.all { it.startsWith("$replacement/") })
            assertTrue(urls.toString(), urls.any { "medium=musicL" in it })
            assertFalse(urls.any { "not_host=" in it })
            assertEquals(FilterState.Off, model.views.value.publicFilter)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.withHeardNodeChange(
        time: UndoPillTime = UndoPillTime.Usual,
        restore: (List<IndexedQueueItem>) -> Unit = {},
        removeAdded: (List<String>) -> Unit = {},
        test: TestScope.(LibraryContent, MutableStateFlow<Pair<String, NodeOptions?>>) -> Unit,
    ) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val files = LibraryFiles(temporary.newFolder())
        files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes())
        files.saveFollows(storedNewRow.toByteArray())
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val initial = "https://old-index.example"
        val catalog = MutableStateFlow<Pair<String, NodeOptions?>>(initial to null)
        val model = LibraryContent(files, { _, _, _ -> HttpResult(200, "{}".toByteArray()) },
            { testScheduler.currentTime }, { 1_800_000_000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), undoTime = { time }, restoreUpNext = restore,
            removeAddedFromUpNext = removeAdded, initialIndex = initial, catalog = catalog,
            language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("library", model) }
        try {
            runCurrent()
            assertTrue(model.views.value.lists.new.sections.any { section -> section.rows.any { it.id == "curator:list" } })
            model.markHeard("curator:list")
            runCurrent()
            assertNotNull(model.pill.value?.undo)
            assertTrue(model.views.value.lists.new.sections.none { section -> section.rows.any { it.id == "curator:list" } })
            test(model, catalog)
            assertTrue(model.views.value.lists.new.sections.none { section -> section.rows.any { it.id == "curator:list" } })
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun nodeChangeEndsVisibleHeardUndo() = runTest {
        for (time in listOf(UndoPillTime.Usual, UndoPillTime.UntilNextAction)) {
            withHeardNodeChange(time) { model, catalog ->
                val undo = requireNotNull(model.pill.value?.undo)
                catalog.value = "https://new-index.example" to null
                runCurrent()
                assertNull(model.pill.value)
                model.undo(undo)
                runCurrent()
            }
        }
    }

    @Test fun nodeChangeKeepsQueueAdditionAndEndsCoveredHeardUndo() = runTest {
        val removed = mutableListOf<List<String>>()
        withHeardNodeChange(removeAdded = { removed.add(it) }) { model, catalog ->
            model.addedToUpNext(UpNextPlace.NEXT, listOf("one", "two"))
            runCurrent()
            val addition = requireNotNull(model.pill.value)
            val undo = requireNotNull(addition.undo)
            catalog.value = "https://new-index.example" to null
            runCurrent()
            assertEquals(addition, model.pill.value)
            model.undo(undo)
            runCurrent()
            assertEquals(listOf(listOf("one", "two")), removed)
            assertNull(model.pill.value)
        }
    }

    @Test fun nodeChangeKeepsLibraryBatchAndEndsBothUndos() = runTest {
        withHeardNodeChange { model, catalog ->
            val tracks = model.views.value.allTracks.take(2).mapIndexed { index, track -> track.copy(trackGuid = "batch-heard-$index") }
            assertEquals(2, tracks.size)
            assertTrue(model.add(LibraryAddTarget.Tracks(tracks)))
            runCurrent()
            val undo = requireNotNull(model.pill.value?.undo)
            catalog.value = "https://new-index.example" to null
            runCurrent()
            assertNull(model.pill.value)
            model.undo(undo)
            runCurrent()
            assertTrue(model.views.value.allTracks.map { it.trackGuid }.containsAll(tracks.map { it.trackGuid }))
        }
    }

    @Test fun nodeChangeKeepsQueueRemovalUndo() = runTest {
        val restored = mutableListOf<List<IndexedQueueItem>>()
        withHeardNodeChange(restore = { restored.add(it) }) { model, catalog ->
            val items = listOf(IndexedQueueItem(1u, QueueItem(group = MediumGroup.MUSIC, id = "id", feedGuid = "feed",
                trackGuid = "track", title = "Track", artist = "Artist", imageUrl = null,
                audioUrl = "https://example.org/track.mp3", candidates = emptyList(), durationSeconds = 60.0,
                isExplicit = false, versions = emptyList())))
            model.removedFromUpNext(items)
            runCurrent()
            val pill = requireNotNull(model.pill.value)
            catalog.value = "https://new-index.example" to null
            runCurrent()
            assertEquals(pill, model.pill.value)
            model.undo(requireNotNull(pill.undo))
            runCurrent()
            assertEquals(listOf(items), restored)
        }
    }

    @Test fun replacementModelKeepsArtistPushReadsOn() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val files = LibraryFiles(temporary.root)
        files.saveFollows("""{"follows":[{"kind":"artistName","key":"artist-key","name":"Artist"}]}""".toByteArray())
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val store = ViewModelStore()
        val urls = mutableListOf<String>()
        val initial = "https://old-index.example"
        val replacement = "https://new-index.example"
        val options = nodeOptions(200u, """{"list_filters":{"feeds/by-name":{"feed":["not_host"]}}}""".toByteArray())
        val catalog = MutableStateFlow<Pair<String, NodeOptions?>>(initial to options)
        val model = LibraryContent(files, { url, _, _ ->
            urls.add(url)
            val status = if (url == "$initial/v1/feeds/by-name?artist_key=artist-key") 500 else 200
            HttpResult(status, """{"data":[],"pagination":{"has_more":false,"cursor":null},
                "meta":{"api_version":"v1","node_pubkey":"test"}}""".toByteArray())
        }, { testScheduler.currentTime }, { 1_800_000_000 }, dispatcher, dispatcher,
            owner.lifecycle, MutableStateFlow("-host:wavlake.com"), initialIndex = initial, catalog = catalog,
            language = MutableStateFlow("en"))
        store.put("library", model)
        try {
            runCurrent()
            assertFalse(urls.any { it == "$initial/v1/feeds/by-name?artist_key=artist-key" })
            model.pushArtists(true)
            runCurrent()
            assertTrue(urls.any { it == "$initial/v1/feeds/by-name?artist_key=artist-key" })
            catalog.value = replacement to options
            runCurrent()
            assertTrue(urls.any { it == "$replacement/v1/feeds/by-name?artist_key=artist-key" })
            assertTrue(model.views.value.artistPushFeedsKnown)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun processPauseDefersPublicReadsUntilResume() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        val store = ViewModelStore()
        val urls = mutableListOf<String>()
        val model = LibraryContent(LibraryFiles(temporary.root), { url, _, _ ->
            urls.add(url)
            HttpResult(200, "{\"data\":[],\"pagination\":{\"has_more\":false}}".toByteArray())
        }, { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, MutableStateFlow(""), MutableStateFlow(nodeOptions(200u,
                """{"capabilities":["playlist_links"],"include_params":{"feed_list":["link_facts"]}}""".toByteArray())), language = MutableStateFlow("en"))
        store.put("library", model)
        try {
            model.shown(LibrarySegment.Playlists)
            runCurrent()
            assertTrue(urls.isEmpty())
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertTrue(urls.isNotEmpty())
            val count = urls.size
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            model.shown(LibrarySegment.Playlists)
            runCurrent()
            assertEquals(count, urls.size)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertTrue(urls.size > count)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun stationPillRestoresBothSourceKindsThroughTheCallback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val store = ViewModelStore()
        val restored = mutableListOf<StationDeletion>()
        val model = LibraryContent(LibraryFiles(temporary.root), { _, _, _ -> HttpResult(200, "{}".toByteArray()) },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, MutableStateFlow(""), MutableStateFlow(null), restoreStation = { restored.add(it) }, language = MutableStateFlow("en"))
        store.put("library", model)
        try {
            StationList("https://node.example").use { stations ->
                stations.update(StationEvent.AddTyped("typed", "Typed", "https://stream.example/live", "", ""))
                stations.update(StationEvent.AddFeed("feed", "f", MediumGroup.PODCAST, "live", "Feed", null))
                listOf("typed" to "Typed", "feed" to "Feed").forEach { (id, name) ->
                    val deletion = stations.update(StationEvent.Delete(id)).deletion!!
                    model.removedStation(deletion)
                    runCurrent()
                    val pill = model.pill.value!!
                    assertTrue(pill.text.contains(name))
                    model.undo(pill.number)
                    runCurrent()
                    assertEquals(deletion, restored.last())
                    assertNull(model.pill.value)
                }
            }
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun batchTrackAddsAndPlaylistRemovalUseOneUndo() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val files = LibraryFiles(temporary.root)
        val tracks = LibraryModel().use { seed ->
            seed.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
            seed.view("en").releases.first().tracks.take(2)
        }
        assertEquals(2, tracks.size)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val store = ViewModelStore()
        val model = LibraryContent(files, { _, _, _ -> error("No request was expected") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, MutableStateFlow(""), MutableStateFlow(null), language = MutableStateFlow("en"))
        store.put("library", model)
        try {
            runCurrent()
            assertTrue(model.add(tracks.map { LibraryAddTarget.Tracks(listOf(it)) }))
            runCurrent()
            assertEquals(tracks.map { it.trackGuid }.toSet(), model.views.value.allTracks.map { it.trackGuid }.toSet())
            model.playlistDraft = PlaylistSelection(tracks)
            assertTrue(model.createPlaylist("Two tracks"))
            runCurrent()
            val playlist = model.playlists.value.playlists.single()
            model.removePlaylistEntry(playlist.id, playlist.entries)
            runCurrent()
            assertEquals(emptyList<PersonalPlaylistEntry>(), model.playlists.value.playlists.single().entries)
            val pill = model.pill.value!!
            assertEquals("Removed 2 tracks", pill.text)
            model.undo(pill.number)
            runCurrent()
            assertEquals(playlist.entries, model.playlists.value.playlists.single().entries)
            assertNull(model.pill.value)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private suspend fun TestScope.withAdditionLibrary(removeFromQueue: (List<String>) -> Unit = {},
        libraryBytes: ByteArray = File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(),
        check: suspend (LibraryContent, Owner, List<LibraryTrack>) -> Unit) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val files = LibraryFiles(temporary.root)
        files.saveLibrary(libraryBytes)
        val library = LibraryContent(files, { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), removeAddedFromUpNext = removeFromQueue, language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("library", library) }
        try {
            runCurrent()
            check(library, owner, library.views.value.allTracks.take(2))
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    // musicindex ADR 0174 R-NOTICE-6 item 7: a batch replaces a saved release, and Undo puts the earlier values back.
    @Test fun batchRefreshesASavedReleaseAndUndoRestoresIt() = runTest {
        withAdditionLibrary { library, _, tracks ->
            val release = library.views.value.releases.first()
            val single = tracks.first().copy(feedGuid = release.feedGuid, trackGuid = "single-in-new-content")
            assertTrue(library.add(LibraryAddTarget.Tracks(listOf(single))))
            runCurrent()
            val releasesBefore = library.views.value.releases
            val singlesBefore = library.views.value.singleTracks
            assertTrue(singlesBefore.any { it.trackGuid == single.trackGuid })

            val guids = release.tracks.map { it.trackGuid } + single.trackGuid + "track-in-new-content"
            val newTitle = "${release.title} (new)"
            val page = releasePage(release, newTitle, guids)
            val newItem = tracks.last().copy(feedGuid = "new-item-feed", trackGuid = "new-item")
            assertTrue(library.add(listOf(LibraryAddTarget.ReleaseFeed(release.feedGuid, release.group),
                LibraryAddTarget.Tracks(listOf(newItem))), page))
            runCurrent()

            val saved = library.views.value.releases.single { it.feedGuid == release.feedGuid }
            assertEquals(newTitle, saved.title)
            assertEquals(guids, saved.tracks.map { it.trackGuid })
            assertTrue(library.views.value.singleTracks.none { it.trackGuid == single.trackGuid })
            val pill = requireNotNull(library.pill.value)
            assertEquals("Added 1 track to Library", pill.text)

            library.undo(requireNotNull(pill.undo))
            runCurrent()
            assertEquals(releasesBefore, library.views.value.releases)
            assertEquals(singlesBefore, library.views.value.singleTracks)
            assertTrue(library.views.value.allTracks.none { it.trackGuid == newItem.trackGuid })
        }
    }

    // A release page with one playable row for each track GUID.
    private fun releasePage(release: LibraryRelease, title: String, guids: List<String>): FeedPageView {
        val rows = guids.mapIndexed { index, guid ->
            val url = "https://example.org/$index.mp3"
            val item = FeedPageItem(group = release.group, feedGuid = release.feedGuid, trackGuid = guid,
                title = "Title $index", artist = null, imageUrl = null, audioUrl = url,
                candidates = listOf(MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = "audio/mpeg",
                    sources = listOf(url), title = null, bitrate = null, height = null, lang = null, codecs = null,
                    rel = null)),
                durationSecs = 60, isExplicit = false, versions = emptyList())
            FeedPageRow(playBlock = null, feedGuid = null, trackGuid = null, id = index.toULong(), title = item.title,
                titleIsFallback = false, artist = null, artistIsFallback = false, durationSecs = 60,
                imageUrl = null, pending = false, item = item, queueIndex = index.toULong(), isExplicit = false)
        }
        return FeedPageView(addReleaseReason = null, group = release.group, kind = FeedPageKind.RELEASE, state = ListState.Idle,
            header = null, footer = null, rows = rows, canPlay = true, canAddRelease = true, completeTracks = true, isWithheld = false,
            explicitNote = null, hiddenCount = 0u, explicitUnknown = false,
            release = FeedPageRelease(isExplicit = false, feedGuid = release.feedGuid, title = title,
                releaseDate = null, imageUrl = null, releaseKind = null, trackCount = rows.size.toULong(),
                typeWord = null, releaseArtist = release.artist, releaseArtistSource = null, publishers = emptyList()))
    }

    private class Tasks : DownloadTasks {
        private var count = 0
        override fun create(job: DownloadJob, needsUnmetered: Boolean) = "task-${count++}"
        override fun resume(id: String) = Unit
        override fun cancel(id: String) = Unit
        override fun recovered() = emptyList<ExistingTask>()
    }

    private fun TestScope.withDownloadNodeChange(
        test: TestScope.(LibraryContent, DownloadCenter, MutableStateFlow<Pair<String, NodeOptions?>>) -> Unit,
    ) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val files = LibraryFiles(temporary.newFolder())
        files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes())
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val center = DownloadCenter(DownloadFiles(temporary.newFolder()), Tasks(), backgroundScope) {
            testScheduler.currentTime
        }
        val initial = "https://old-index.example"
        val catalog = MutableStateFlow<Pair<String, NodeOptions?>>(initial to null)
        val model = LibraryContent(files, { _, _, _ -> HttpResult(200, "{}".toByteArray()) },
            { testScheduler.currentTime }, { 1_800_000_000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), downloads = center, initialIndex = initial, catalog = catalog,
            language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("library", model) }
        try {
            center.start()
            runCurrent()
            test(model, center, catalog)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun nodeChangeEndsTheUndoOfADownloadThatRefreshedARelease() = runTest {
        withDownloadNodeChange { model, center, catalog ->
            val release = model.views.value.releases.first()
            val newTitle = "${release.title} (new)"
            val guids = release.tracks.map { it.trackGuid } + "track-in-new-content"
            assertTrue(model.add(LibraryAddTarget.ReleaseFeed(release.feedGuid, release.group),
                releasePage(release, newTitle, guids), download = true))
            runCurrent()
            val undo = requireNotNull(model.pill.value?.undo)
            val releases = model.views.value.releases
            val singles = model.views.value.singleTracks
            assertEquals(newTitle, releases.single { it.feedGuid == release.feedGuid }.title)
            catalog.value = "https://new-index.example" to null
            runCurrent()
            assertNull(model.pill.value)
            model.undo(undo)
            runCurrent()
            assertEquals(releases, model.views.value.releases)
            assertEquals(singles, model.views.value.singleTracks)
            assertTrue(guids.all { center.hasDownload(it) })
        }
    }

    @Test fun nodeChangeKeepsTheUndoOfADownloadThatDidNotChangeTheLibrary() = runTest {
        withDownloadNodeChange { model, center, catalog ->
            val release = model.views.value.releases.first()
            val guids = listOf("first-track", "second-track")
            val page = releasePage(release, release.title, guids)
            val target = LibraryAddTarget.ReleaseFeed(release.feedGuid, release.group)
            assertTrue(model.add(target, page))
            runCurrent()
            val releases = model.views.value.releases
            assertTrue(model.add(target, page, download = true))
            runCurrent()
            val pill = requireNotNull(model.pill.value)
            assertTrue(guids.all { center.hasDownload(it) })
            catalog.value = "https://new-index.example" to null
            runCurrent()
            assertEquals(pill, model.pill.value)
            model.undo(requireNotNull(pill.undo))
            runCurrent()
            assertNull(model.pill.value)
            assertTrue(guids.none { center.hasDownload(it) })
            assertEquals(releases, model.views.value.releases)
        }
    }

    @Test fun undoOfPlaylistAdditionKeepsTheOldEntryAndTheNewPlaylist() = runTest {
        withAdditionLibrary { library, _, tracks ->
            assertTrue(library.createPlaylist("Existing"))
            val existing = library.playlists.value.playlists.single().id
            assertTrue(library.addToPlaylist(existing, tracks.take(1)))
            val original = library.playlists.value.playlists.single().entries.single()
            assertTrue(library.addToPlaylist(existing, tracks))
            assertEquals(3, library.playlists.value.playlists.single().entries.size)
            library.undo(requireNotNull(library.pill.value?.undo))
            runCurrent()
            assertEquals(listOf(original), library.playlists.value.playlists.single().entries)
            assertNull(library.pill.value)

            library.playlistDraft = PlaylistSelection(tracks)
            assertTrue(library.createPlaylist("New"))
            val created = library.playlists.value.playlists.single { it.name == "New" }
            assertEquals(2, created.entries.size)
            library.undo(requireNotNull(library.pill.value?.undo))
            runCurrent()
            assertTrue(library.playlists.value.playlists.single { it.id == created.id }.entries.isEmpty())
            assertNull(library.pill.value)
        }
    }

    @Test fun queueUndoRemovesOnlyTheAddedIdsAndOneTrackHasNoUndo() = runTest {
        PlaybackQueue().use { queue ->
            withAdditionLibrary(removeFromQueue = { queue.update(QueueEvent.RemoveAdded(it)) }) { library, _, tracks ->
                val item = tracks.first().let { track ->
                    QueueItem(group = MediumGroup.MUSIC, id = "original", feedGuid = track.feedGuid,
                        trackGuid = track.trackGuid, title = track.title, artist = track.artist,
                        imageUrl = null, audioUrl = "https://example.org/track.mp3", candidates = emptyList(),
                        durationSeconds = 60.0, isExplicit = false, versions = emptyList())
                }
                queue.update(QueueEvent.AddToQueue(listOf(item)))
                val added = listOf(item.copy(id = "copy-1"), item.copy(id = "copy-2"))
                queue.update(QueueEvent.AddToQueue(added))
                library.addedToUpNext(UpNextPlace.END, added.map { it.id })
                runCurrent()
                library.undo(requireNotNull(library.pill.value?.undo))
                runCurrent()
                assertEquals(listOf(item), queue.view().upNext)
                assertNull(library.pill.value)

                queue.update(QueueEvent.PlayNext(added.take(1)))
                library.addedToUpNext(UpNextPlace.NEXT, added.take(1).map { it.id })
                runCurrent()
                assertEquals("Plays next", library.pill.value?.text)
                assertNull(library.pill.value?.undo)
                assertNull(library.pillArtwork.value)
                advanceTimeBy(3000)
                runCurrent()
                assertNull(library.pill.value)
                assertEquals(listOf(added.first(), item), queue.view().upNext)
            }
        }
    }

    @Test fun queueToolsReadAnEmptyLibraryAfterLoad() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val store = ViewModelStore()
        try {
            PlaybackQueue().use { queue ->
                val track = QueueItem(false, MediumGroup.MUSIC, "current", "f", "a", "Track", null, null,
                    "https://audio.example/a", emptyList(), emptyList(), null)
                queue.update(QueueEvent.StartContext(listOf(track), 0u, null))
                val (library, releases) = withContext(dispatcher) {
                    val model = LibraryContent(LibraryFiles(temporary.root), { _, _, _ -> error("Unexpected request") },
                        { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
                        MutableStateFlow(""), language = MutableStateFlow("en"))
                    store.put("library", model)
                    assertEquals(RandomAlbum.NotAvailable(QueueToolReason.LIBRARY_NOT_READ), model.randomAlbum(emptyList()))
                    assertEquals(QueueMore.NotAvailable(QueueToolReason.LIBRARY_NOT_READ), model.queueMore(queue, null))
                    model to model.views.value.releases
                }
                library.awaitLoaded()
                assertEquals(releases, library.views.value.releases)
                assertEquals(RandomAlbum.NotAvailable(QueueToolReason.NO_ALBUM_IN_LIBRARY), library.randomAlbum(emptyList()))
                assertTrue(library.queueMore(queue, null) is QueueMore.Album)
            }
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    @Test fun randomAlbumsAppendInTrackOrderAndOnlyTheLastAlbumCanBeUndone() = runTest {
        val bytes = randomAlbumLibrary()
        PlaybackQueue().use { queue ->
            withAdditionLibrary(removeFromQueue = { queue.update(QueueEvent.RemoveAdded(it)) },
                libraryBytes = bytes) { library, _, _ ->
                val releases = library.views.value.releases.associateBy { it.feedGuid }
                fun addAlbum(): List<QueueItem> {
                    var appended = emptyList<QueueItem>()
                    library.addRandomAlbum(queue::feedGuids) { tracks, place ->
                        assertEquals(UpNextPlace.END, place)
                        appended = tracks.map { queueItem(it, "queued-${it.trackGuid}") }
                        assertEquals(QueueResult.None, queue.update(QueueEvent.AddToQueue(appended)))
                        appended.map { it.id }
                    }
                    runCurrent()
                    val release = releases.getValue(appended.first().feedGuid)
                    assertEquals(release.tracks.map { it.trackGuid }, appended.map { it.trackGuid })
                    val pill = requireNotNull(library.pill.value)
                    assertEquals("Added \"${release.title}\" to Queue", pill.text)
                    assertEquals(pill.undo to EntityCoverArt.Image(
                        Cover(requireNotNull(release.artworkUrl), keyCoverSource(release.feedGuid))),
                        library.pillArtwork.value)
                    assertNotNull(pill.undo)
                    return appended
                }

                assertTrue(library.randomAlbum(queue.feedGuids()) is RandomAlbum.Available)
                val first = addAlbum()
                assertNull(queue.view().current)
                assertTrue(library.randomAlbum(queue.feedGuids()) is RandomAlbum.Available)
                val second = addAlbum()
                assertEquals(setOf(1, 2), setOf(first.size, second.size))
                assertEquals(first + second, queue.view().upNext)
                assertEquals(RandomAlbum.NotAvailable(QueueToolReason.ALL_ALBUMS_IN_QUEUE),
                    library.randomAlbum(queue.feedGuids()))
                library.addRandomAlbum(queue::feedGuids) { _, _ -> error("No album was available") }
                runCurrent()

                library.undo(requireNotNull(library.pill.value?.undo))
                runCurrent()
                assertEquals(first, queue.view().upNext)
                assertNull(library.pillArtwork.value)

                addAlbum()
                val item = first.first().copy(id = "ordinary")
                queue.update(QueueEvent.AddToQueue(listOf(item)))
                library.addedToUpNext(UpNextPlace.END, listOf(item.id))
                runCurrent()
                assertEquals("Added to Queue", library.pill.value?.text)
                assertNull(library.pillArtwork.value)
                assertEquals(RandomAlbum.NotAvailable(QueueToolReason.ALL_ALBUMS_IN_QUEUE),
                    library.randomAlbum(queue.feedGuids()))
                queue.update(QueueEvent.ClearUpNext)
                assertTrue(library.randomAlbum(queue.feedGuids()) is RandomAlbum.Available)
            }
        }
    }

    @Test fun queueMoreAddsTheAlbumRestAndThenOneNewArtistReleasePerTap() = runTest {
        PlaybackQueue().use { queue ->
            withAdditionLibrary(libraryBytes = randomAlbumLibrary(extraRelease = true)) { library, owner, _ ->
                val dispatcher = StandardTestDispatcher(testScheduler)
                val pages = PageModels({ _, _, _ -> error("Unexpected page read") }, MutableStateFlow(null),
                    MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher,
                    owner.lifecycle, language = MutableStateFlow("en"))
                val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue addition") }
                val store = ViewModelStore().apply { put("pages", pages); put("row", row) }
                try {
                    val album = library.views.value.releases.single { it.tracks.size == 2 }
                    val first = album.tracks.first()
                    queue.update(QueueEvent.StartContext(listOf(queueItem(first.playItem(), "current")), 0u, null))
                    queue.update(QueueEvent.AddToQueue(listOf(queueItem(first.playItem(), "already queued"))))
                    val view = MutableStateFlow(queue.view())
                    suspend fun readMore(item: QueueItem?) = library.queueMore(queue, item?.title)
                    fun tap(choice: QueueMoreAlbum?) {
                        row.addMoreFrom(choice, view, ::readMore, { queueMoreTracks(it, queue) }, { items, place ->
                            assertEquals(UpNextPlace.END, place)
                            val added = items.map { queueItem(it, "new-${it.trackGuid}") }
                            assertEquals(QueueResult.None, queue.update(QueueEvent.AddToQueue(added)))
                            view.value = queue.view()
                            added.map { it.id }
                        }, { error("Unexpected queue album failure: $it") })
                        runCurrent()
                    }
                    val menu = readMore(view.value.current) as QueueMore.Album
                    tap(menu.album)
                    assertEquals(listOf(first.trackGuid) + album.tracks.drop(1).map { it.trackGuid },
                        view.value.upNext.map { it.trackGuid })
                    assertEquals("Added \"${album.title}\" to Queue", library.pill.value?.text)
                    assertEquals(library.pill.value?.undo to EntityCoverArt.Image(
                        Cover(requireNotNull(album.artworkUrl), keyCoverSource(album.feedGuid))), library.pillArtwork.value)
                    val firstRelease = requireNotNull(menu.artistRelease)
                    tap(null)
                    assertEquals(firstRelease.feedGuid, view.value.upNext.last().feedGuid)
                    val nextRelease = (readMore(view.value.current) as QueueMore.Artist).release
                    assertNotEquals(firstRelease.feedGuid, nextRelease.feedGuid)
                    tap(null)
                    assertEquals(nextRelease.feedGuid, view.value.upNext.last().feedGuid)
                    assertEquals("Added \"${nextRelease.title}\" to Queue", library.pill.value?.text)
                    assertEquals(QueueMore.NotAvailable(QueueToolReason.ARTIST_RELEASES_IN_QUEUE), readMore(view.value.current))
                    assertEquals("current", view.value.current?.id)
                    assertEquals(view.value.upNext.size, view.value.upNext.map { it.id }.toSet().size)
                } finally { store.clear(); runCurrent() }
            }
        }
    }

    private fun randomAlbumLibrary(extraRelease: Boolean = false): ByteArray {
        val file = File(requireNotNull(System.getProperty("musicindex.iphoneLibrary")))
        val contents = JSONObject(file.readText())
        val releases = contents.getJSONArray("releases")
        val album = releases.getJSONObject(0)
        val ep = JSONObject(album.toString()).apply {
            put("feedGuid", "fixture-ep")
            put("title", "Example EP")
            put("releaseKind", "ep")
            put("typeWord", "EP")
            put("trackCount", 1)
            put("artworkURL", "https://example.org/ep.jpg")
            val track = getJSONArray("tracks").getJSONObject(0).apply {
                put("feedGuid", "fixture-ep")
                put("trackGuid", "fixture-ep-track")
                put("releaseTitle", "Example EP")
                put("releaseKind", "ep")
                put("typeWord", "EP")
                put("trackCount", 1)
            }
            put("tracks", JSONArray().put(track))
        }
        releases.put(ep)
        if (extraRelease) {
            val single = JSONObject(ep.toString()).apply {
                put("feedGuid", "fixture-single")
                put("title", "Example Single")
                getJSONArray("tracks").getJSONObject(0)
                    .put("feedGuid", "fixture-single").put("trackGuid", "fixture-single-track")
                    .put("releaseTitle", "Example Single")
            }
            releases.put(single)
        }
        return contents.toString().toByteArray()
    }

    @Test fun backgroundKeepsTheAddedTracksAndEndsUndo() = runTest {
        withAdditionLibrary { library, owner, tracks ->
            val added = tracks.mapIndexed { index, track -> track.copy(trackGuid = "new-$index") }
            assertTrue(library.add(LibraryAddTarget.Tracks(added)))
            runCurrent()
            val undo = requireNotNull(library.pill.value?.undo)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            runCurrent()
            assertNull(library.pill.value)
            library.undo(undo)
            runCurrent()
            assertTrue(library.views.value.allTracks.map { it.trackGuid }.containsAll(added.map { it.trackGuid }))
        }
    }

}
