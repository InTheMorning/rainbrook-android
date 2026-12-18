package org.rainbrook.rainbrook.library

import androidx.lifecycle.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.page.PageModels
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryRowModelTest {
    @Test fun privateQueueActionsUseStoredTracksWithoutIndexRequests() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(null)
        val pages = PageModels({ _, _, _ -> error("No index request was expected.") }, options,
            MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle)
        val files = LibraryFiles(temporary.newFolder())
        files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes())
        val library = LibraryContent(files, { _, _, _ -> error("No Library request was expected.") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle, MutableStateFlow(""), options)
        val queued = mutableListOf<List<FeedPageItem>>()
        val row = LibraryRowModel(library, pages) { tracks, _ -> queued.add(tracks) }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            runCurrent()
            val release = library.views.value.releases.single()
            val track = release.tracks.single()
            row.upNext(LibraryItem.Release(release.feedGuid), UpNextPlace.entries.first())
            row.upNext(LibraryItem.Track(track.feedGuid, track.trackGuid), UpNextPlace.entries.first())
            runCurrent()
            assertEquals(2, queued.size)
            assertTrue(queued.all { it.single().trackGuid == track.trackGuid })
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    @get:Rule val temporary = TemporaryFolder()
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private fun answer(index: Int): ByteArray {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText()).getJSONArray("cases")
        val steps = (0 until cases.length()).map { cases.getJSONObject(it) }
            .single { it.getString("name") == "batch-release" }.getJSONArray("steps")
        return steps.getJSONObject(index).getJSONObject("event").getJSONObject("body").toString().toByteArray()
    }

    @Test fun readsAddsAndRemovesReleaseOrSingleTrackWithoutAnOpenPage() = runTest {
        for (item in listOf(LibraryItem.Release("f"), LibraryItem.Track("f", "a"))) {
            val dispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            val owner = Owner()
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
            val requests = mutableListOf<String>()
            val pages = PageModels({ url, body, _ ->
                requests.add(url)
                HttpResult(200, answer(if (body == null) 2 else 3))
            }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle)
            val files = LibraryFiles(temporary.newFolder())
            val library = LibraryContent(files, { _, _, _ -> error("Unexpected Library request") },
                { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
                MutableStateFlow(""), options)
            val queued = mutableListOf<Pair<List<FeedPageItem>, UpNextPlace>>()
            val row = LibraryRowModel(library, pages) { tracks, place -> queued.add(tracks to place) }
            val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
            try {
                runCurrent()
                row.add(item)
                runCurrent()
                row.add(item)
                runCurrent()
                assertTrue(requests.isEmpty())
                assertEquals(LibraryItemState.NotInLibrary, row.saved.value.state(item))
                row.remove(item)
                runCurrent()
                owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
                runCurrent()
                assertTrue("A removal must cancel the addition", requests.isEmpty())
                row.add(item)
                runCurrent()
                assertEquals(2, requests.size)
                assertNull(row.failure.value)
                assertEquals(LibraryItemState.InLibrary, row.saved.value.state(item))
                if (item is LibraryItem.Release) {
                    assertEquals(LibraryItemState.InLibrary, row.saved.value.state(LibraryItem.Track("f", "a")))
                    assertEquals(LibraryItemState.InLibrary, row.saved.value.state(LibraryItem.Track("f", "b")))
                }
                LibraryModel().use { restored ->
                    restored.update(LibraryEvent.Load(files.readLibrary(), files.readFollows()))
                    assertTrue(if (item is LibraryItem.Release) restored.containsFeed("f") else restored.containsTrack("a"))
                }
                owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
                runCurrent()
                assertEquals(2, requests.size)
                for (place in UpNextPlace.entries) {
                    row.upNext(item, place)
                    runCurrent()
                    assertNull(row.failure.value)
                    assertEquals(place, queued.last().second)
                    assertEquals(if (item is LibraryItem.Release) listOf("a", "b") else listOf("a"),
                        queued.last().first.map { it.trackGuid })
                    assertTrue(queued.last().first.all { it.feedGuid == "f" })
                }
                assertEquals(2, queued.size)
                row.remove(item)
                runCurrent()
                assertEquals(LibraryItemState.NotInLibrary, row.saved.value.state(item))
            } finally {
                store.clear()
                runCurrent()
                Dispatchers.resetMain()
            }
        }
    }

    @Test fun failedOrUnusablePageKeepsLibraryAndGivesRowFailure() = runTest {
        for (mode in listOf("failed", "missing-track", "empty-release")) {
            val dispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            val owner = Owner()
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
            val pages = PageModels({ _, body, _ ->
                if (mode == "failed") HttpResult(404, byteArrayOf())
                else if (mode == "empty-release") {
                    val feed = JSONObject(String(answer(2)))
                    feed.getJSONObject("data").put("tracks", org.json.JSONArray())
                    HttpResult(200, feed.toString().toByteArray())
                } else HttpResult(200, answer(if (body == null) 2 else 3))
            }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle)
            val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
                { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
                MutableStateFlow(""), options)
            val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue action") }
            val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
            val item = if (mode == "missing-track") LibraryItem.Track("f", "missing") else LibraryItem.Release("f")
            try {
                row.add(item)
                runCurrent()
                assertEquals(item, row.failure.value?.item)
                if (mode == "failed") assertFalse(row.failure.value?.text.isNullOrEmpty())
                else assertNull(row.failure.value?.text)
                assertTrue(library.views.value.releases.isEmpty())
                assertTrue(library.views.value.allTracks.isEmpty())
                row.clearFailure()
                assertNull(row.failure.value)
                row.upNext(item, UpNextPlace.entries.first())
                runCurrent()
                assertEquals(item, row.failure.value?.item)
                if (mode == "failed") assertFalse(row.failure.value?.text.isNullOrEmpty())
            } finally {
                store.clear()
                runCurrent()
                Dispatchers.resetMain()
            }
        }
    }
    @Test fun pageSelectionResolvesOneReleaseAndAddsBothTracks() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
        val requests = mutableListOf<String>()
        val pages = PageModels({ url, body, _ ->
            requests.add(url)
            HttpResult(200, answer(if (body == null) 2 else 3))
        }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle)
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options)
        val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue step") }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            runCurrent()
            val targets = listOf("a", "b").map { LibraryAddTarget.Track("f", it) }
            row.addTracks(targets, null, false)
            runCurrent()
            assertEquals(setOf("a", "b"), library.views.value.allTracks.map { it.trackGuid }.toSet())
            assertEquals(2, requests.size)
            assertFalse(row.playlistFailure.value)
            assertFalse(row.playlistLoading.value)
            row.addTracks(targets, null, false)
            runCurrent()
            assertEquals(2, requests.size)
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

}
