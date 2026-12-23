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
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryContentTest {
    @get:Rule val temporary = TemporaryFolder()
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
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
            owner.lifecycle, filter, options)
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
            options.value = nodeOptions(200u, "{}".toByteArray())
            filter.value = "-artist:\"${release.artist}\""
            runCurrent()
            assertTrue(names.last().isEmpty())
            LibraryModel.withBaseUrl(defaultNode()).use { expected ->
                expected.update(LibraryEvent.Load(files.readLibrary(), files.readFollows()))
                expected.update(LibraryEvent.SavedFilter(filter.value))
                expected.update(LibraryEvent.Sort(LibraryList.RELEASES, ListSort.Z_TO_A))
                assertEquals(expected.view().lists.releases, model.views.value.lists.releases)
            }
            filter.value = ""
            runCurrent()
            assertEquals(release.title, names.last().single().name)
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
            owner.lifecycle, MutableStateFlow(""), MutableStateFlow(null))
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
        val options = nodeOptions(200u, """{"capabilities":["playlist_links"],"include_params":{"feed_list":["link_facts"]}}"""
            .toByteArray())
        val initial = "https://old-index.example"
        val replacement = "https://new-index.example"
        val catalog = MutableStateFlow<Pair<String, NodeOptions?>>(initial to options)
        val model = LibraryContent(files, { url, _, _ ->
            urls.add(url)
            HttpResult(200, """{"data":[],"pagination":{"has_more":false}}""".toByteArray())
        }, { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, MutableStateFlow(""), initialIndex = initial, catalog = catalog)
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
                """{"capabilities":["playlist_links"],"include_params":{"feed_list":["link_facts"]}}""".toByteArray())))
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
            owner.lifecycle, MutableStateFlow(""), MutableStateFlow(null), restoreStation = { restored.add(it) })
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
            seed.view().releases.first().tracks.take(2)
        }
        assertEquals(2, tracks.size)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val store = ViewModelStore()
        val model = LibraryContent(files, { _, _, _ -> error("No request was expected") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, MutableStateFlow(""), MutableStateFlow(null))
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
