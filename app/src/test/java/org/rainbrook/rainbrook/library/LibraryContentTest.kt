package org.rainbrook.rainbrook.library

import androidx.lifecycle.*
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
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

    @Test fun anotherBellRemovalOrUpNextEndsTheBellUndo() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val files = LibraryFiles(temporary.root)
        files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes())
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val model = LibraryContent(files, { _, _, _ -> error("No request was expected") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, MutableStateFlow(""), language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("library", model) }
        try {
            runCurrent()
            val release = model.views.value.releases.first()
            val replace: List<() -> Unit> = listOf(
                { model.bellChanged("second", "Second show") {} },
                { model.removeRelease(release.feedGuid) },
                { model.addedToUpNext(UpNextPlace.NEXT, 1) },
            )
            for (showAnotherPill in replace) {
                var restored = false
                model.bellChanged("feed", "Show") { restored = true }
                runCurrent()
                val undo = requireNotNull(model.pill.value?.undo)
                showAnotherPill()
                runCurrent()
                assertNotEquals(undo, model.pill.value?.undo)
                model.undo(undo)
                runCurrent()
                assertFalse(restored)
            }
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun bellOffEndsOnlyThePillForTheSameFeed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val files = LibraryFiles(temporary.root)
        files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes())
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val model = LibraryContent(files, { _, _, _ -> error("No request was expected") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, MutableStateFlow(""), language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("library", model) }
        try {
            runCurrent()
            var restored = false
            model.bellChanged("feed", "Show") { restored = true }
            runCurrent()
            assertNotNull(model.pill.value)
            model.bellOff("feed")
            runCurrent()
            assertNull(model.pill.value)
            assertFalse(restored)

            val release = model.views.value.releases.first()
            model.removeRelease(release.feedGuid)
            runCurrent()
            val removal = requireNotNull(model.pill.value?.undo)
            model.bellChanged("feed", "Show") { restored = true }
            runCurrent()
            val bell = requireNotNull(model.pill.value?.undo)
            assertNotEquals(removal, bell)
            model.bellOff("other")
            runCurrent()
            assertEquals(bell, model.pill.value?.undo)
            model.bellChanged("feed", "Show", null)
            runCurrent()
            assertEquals(removal, model.pill.value?.undo)
            assertFalse(restored)
            assertTrue(model.views.value.releases.none { it.feedGuid == release.feedGuid })
            model.undo(removal)
            runCurrent()
            assertTrue(model.views.value.releases.any { it.feedGuid == release.feedGuid })
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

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
            model.playlistDraft = before.allTracks.take(1)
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
            urls.clear()
            catalog.value = replacement to options
            runCurrent()
            model.shown(LibrarySegment.Playlists)
            runCurrent()
            assertEquals(before.releases, model.views.value.releases)
            assertEquals(before.allTracks, model.views.value.allTracks)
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
            model.playlistDraft = tracks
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

}
