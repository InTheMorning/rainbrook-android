package org.rainbrook.rainbrook.library

import androidx.lifecycle.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.json.JSONObject
import org.rainbrook.rainbrook.page.pageItem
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
            MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val files = LibraryFiles(temporary.newFolder())
        files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes())
        val library = LibraryContent(files, { _, _, _ -> error("No Library request was expected.") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle, MutableStateFlow(""), options, language = MutableStateFlow("en"))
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

    @Test fun queuePlaylistActionUsesAStoredPrivateTrackAndKeepsTheSequence() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
        val requests = mutableListOf<String>()
        val pages = PageModels({ url, body, _ ->
            requests.add(url + (body ?: ""))
            HttpResult(200, musicAnswer(url, body))
        }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val files = LibraryFiles(temporary.newFolder())
        files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes())
        val library = LibraryContent(files, { _, _, _ -> error("No Library request was expected.") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle, MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue step") }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            runCurrent()
            val stored = library.views.value.allTracks.single()
            // A URL has the key with percent encoding, so the test looks for the part after "private:".
            val privateParts = listOf(stored.feedGuid, stored.trackGuid).map { it.substringAfterLast(':') }
            assertTrue(privateParts.none(String::isBlank))
            val private = QueueItem(group = stored.group, id = "one", feedGuid = stored.feedGuid, trackGuid = stored.trackGuid,
                title = stored.title, artist = null, imageUrl = null, audioUrl = stored.audioUrl, candidates = stored.candidates,
                durationSeconds = null, isExplicit = stored.isExplicit, versions = stored.versions)
            val other = private.copy(group = MediumGroup.MUSIC, id = "two", feedGuid = "f", trackGuid = "a", title = "a")
            row.runBatch(QueueBatchAction.ADD_TO_PLAYLIST, listOf(private, other, private.copy(id = "three")))
            runCurrent()
            assertFalse(row.playlistFailure.value)
            assertEquals(listOf(stored.trackGuid, "a", stored.trackGuid),
                library.playlistSelection.value?.tracks?.map { it.trackGuid })
            assertTrue(requests.toString(), requests.isNotEmpty())
            assertTrue("A stored private track must not cause a page read: $requests",
                requests.none { request -> privateParts.any { it in request } })

            // The queue keeps a private track after its feed leaves the Library.
            library.removeRelease(stored.feedGuid)
            runCurrent()
            row.runBatch(QueueBatchAction.ADD_TO_PLAYLIST, listOf(private, other))
            runCurrent()
            assertEquals(listOf("a"), library.playlistSelection.value?.tracks?.map { it.trackGuid })
            row.runBatch(QueueBatchAction.ADD_TO_PLAYLIST, listOf(private))
            runCurrent()
            assertEquals(listOf("a"), library.playlistSelection.value?.tracks?.map { it.trackGuid })
            assertFalse("The pages show playlistFailure, so a batch of the queue must not change it.",
                row.playlistFailure.value)
            row.playlist(LibraryItem.Track(private.feedGuid, private.trackGuid))
            runCurrent()
            assertTrue(row.playlistFailure.value)
            assertFalse("The crate opens no page for a private key. Do not wait for that page (LibraryRowModel.hasNoPage).",
                row.playlistLoading.value)
            assertTrue(requests.none { request -> privateParts.any { it in request } })
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    // musicindex ADR 0171 R-QUEUESELECT-2 item 11 and R-QUEUESELECT-3 items 1 and 5.
    @Test fun queueBatchContinuesWithoutAFeedThatGivesAnError() = runTest {
        for (action in listOf(QueueBatchAction.ADD_TO_PLAYLIST, QueueBatchAction.ADD_TO_LIBRARY)) {
            val batch = runQueueBatch(action, failing = setOf("g"))
            val good = listOf("f" to "a", "h" to "b")
            if (action == QueueBatchAction.ADD_TO_PLAYLIST) {
                assertEquals(good, batch.selection)
                assertTrue(batch.stored.isEmpty())
            } else {
                assertEquals(good.toSet(), batch.stored.toSet())
                assertNull(batch.selection)
            }
            assertFalse(batch.playlistFailure)
        }
    }

    @Test fun queueBatchWithNoGoodPageChangesNothing() = runTest {
        for (action in listOf(QueueBatchAction.ADD_TO_PLAYLIST, QueueBatchAction.ADD_TO_LIBRARY)) {
            val batch = runQueueBatch(action, failing = setOf("f", "g", "h"))
            assertNull(batch.selection)
            assertTrue(batch.stored.isEmpty())
            assertFalse(batch.playlistFailure)
        }
    }

    @Test fun pageDownloadContinuesAfterAFeedThatGivesAnError() = runTest {
        val batch = runBatch(failing = setOf("g")) { row, queued -> row.downloadTracks(queued.map { it.pageItem() }, null) }
        assertEquals(listOf("f" to "a", "h" to "b"), batch.stored)
        assertEquals(LibraryItem.Track("g", "a", MediumGroup.MUSIC), batch.failure?.item)
        assertFalse(batch.playlistFailure)
    }

    private class Batch(val selection: List<Pair<String, String>>?, val stored: List<Pair<String, String>>,
        val playlistFailure: Boolean, val failure: RowFailure?)

    private fun TestScope.runQueueBatch(action: QueueBatchAction, failing: Set<String>) =
        runBatch(failing) { row, queued -> row.runBatch(action, queued) }

    /** Runs an action on tracks of three feeds. A read of a feed in [failing] gets an HTTP error. */
    private fun TestScope.runBatch(failing: Set<String>, run: (LibraryRowModel, List<QueueItem>) -> Unit): Batch {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
        val pages = PageModels({ url, body, _ ->
            val feed = Regex("/feeds/(\\w)|\"feed_guid\"\\s*:\\s*\"(\\w)\"").find(url + body.orEmpty())!!
                .groupValues.drop(1).first(String::isNotEmpty)
            if (feed in failing) HttpResult(500, byteArrayOf()) else {
                val answer = musicAnswer(url.replace("/feeds/$feed", "/feeds/f"), body?.let { "" })
                HttpResult(200, String(answer).replace("\":\"f\"", "\":\"$feed\"").toByteArray())
            }
        }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue step") }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            runCurrent()
            val queued = listOf("f" to "a", "g" to "a", "h" to "b").map { (feed, track) ->
                QueueItem(group = MediumGroup.MUSIC, id = feed, feedGuid = feed, trackGuid = track, title = track, artist = null,
                    imageUrl = null, audioUrl = "https://audio.example/$track", candidates = emptyList(), durationSeconds = null,
                    isExplicit = false, versions = emptyList())
            }
            run(row, queued)
            runCurrent()
            return Batch(library.playlistSelection.value?.tracks?.map { it.feedGuid to it.trackGuid },
                library.views.value.allTracks.map { it.feedGuid to it.trackGuid }, row.playlistFailure.value, row.failure.value)
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    @get:Rule val temporary = TemporaryFolder()
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @Test fun addingAReleaseReadsAndSavesItsHiddenTrack() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val lifecycle = Owner().lifecycle.apply { handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":[]}""".encodeToByteArray()))
        val fixture = JSONObject(File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText())
        val cases = fixture.getJSONArray("cases")
        val steps = (0 until cases.length()).map(cases::getJSONObject)
            .single { it.getString("name") == "A saved release keeps the blocked row and indexes only playable tracks" }.getJSONArray("steps")
        val bodies = (0 until steps.length()).map { steps.getJSONObject(it).getJSONObject("event") }
            .filter { it.getString("type") == "response" }.map { it.getJSONObject("body").toString().encodeToByteArray() }
        var requests = 0
        val pages = PageModels({ _, _, _ -> HttpResult(200, bodies[requests++]) }, options,
            MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, lifecycle,
            language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected Library request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue action") }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            val item = LibraryItem.Release("f", MediumGroup.MUSIC)
            row.add(item)
            row.add(item)
            assertEquals(setOf(item), row.addingItems.value)
            runCurrent()
            assertEquals(3, requests)
            assertTrue(row.addingItems.value.isEmpty())
            assertNull(row.failure.value)
            assertEquals(mapOf("a" to true, "b" to false),
                library.views.value.releases.single().tracks.associate { it.trackGuid to it.isExplicit })
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    private fun answer(index: Int): ByteArray {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText()).getJSONArray("cases")
        val steps = (0 until cases.length()).map { cases.getJSONObject(it) }
            .single { it.getString("name") == "batch-release" }.getJSONArray("steps")
        return steps.getJSONObject(index).getJSONObject("event").getJSONObject("body").toString().toByteArray()
    }

    /**
     * The answers of the case batch-release. A track open of the crate (`libraryAddPageOpen`) reads one track with
     * `/tracks/GUID`, and gets the track of the batch answer.
     */
    private fun musicAnswer(url: String, body: String?): ByteArray {
        if ("/feeds/g" in url || body?.contains(Regex("\"feed_guid\"\\s*:\\s*\"g\"")) == true) {
            return String(musicAnswer(url.replace("/feeds/g", "/feeds/f"), body?.let { "" })).replace("\":\"f\"", "\":\"g\"").toByteArray()
        }
        if (body != null) return answer(3)
        val trackGuid = Regex("/tracks/([^/?]+)").find(url)?.groupValues?.get(1) ?: return answer(2)
        val answer = JSONObject(String(answer(3)))
        val batch = answer.getJSONArray("data")
        val entry = (0 until batch.length()).map { batch.getJSONObject(it) }.single { it.getString("track_guid") == trackGuid }
        return answer.put("data", entry.getJSONObject("track")).toString().toByteArray()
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
                HttpResult(200, musicAnswer(url, body))
            }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
            val files = LibraryFiles(temporary.newFolder())
            val library = LibraryContent(files, { _, _, _ -> error("Unexpected Library request") },
                { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
                MutableStateFlow(""), options, language = MutableStateFlow("en"))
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
                assertNull(library.pill.value)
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

    @Test fun queueAlbumReadAddsOtherTracksOrReportsTheFailure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE) }
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
        var trackCount = 2
        var failRead = false
        val pages = PageModels({ url, body, _ ->
            if (failRead) HttpResult(500, byteArrayOf()) else {
                val answer = JSONObject(String(musicAnswer(url, body)))
                val tracks = if (body == null) answer.getJSONObject("data").getJSONArray("tracks")
                    else answer.getJSONArray("data")
                while (tracks.length() > trackCount) tracks.remove(tracks.length() - 1)
                HttpResult(200, answer.toString().toByteArray())
            }
        }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher,
            owner.lifecycle, language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue step") }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        val queued = mutableListOf<String>()
        val failures = mutableListOf<QueueAlbumFailure>()
        try {
            PlaybackQueue().use { queue ->
                val current = QueueItem(false, MediumGroup.MUSIC, "current", "f", "a", "Current", null, null,
                    "https://audio.example/a", emptyList(), emptyList(), null)
                val selected = QueueMoreAlbum("f", null, null)
                queue.update(QueueEvent.StartContext(listOf(current), 0u, null))
                val view = MutableStateFlow(queue.view())
                var reads = 0
                fun startRead() = row.addMoreFrom(selected, view, { item ->
                    if (++reads == 1) {
                        queue.update(QueueEvent.StartContext(listOf(current.copy(id = "second", feedGuid = "g")), 0u, null))
                        view.value = queue.view()
                    }
                    library.queueMore(queue, null).also {
                        if (reads == 2) assertEquals("g", item?.feedGuid)
                    }
                }, { queueMoreTracks(it, queue) }, { items, place ->
                    assertEquals(UpNextPlace.END, place)
                    items.map { it.trackGuid }.also(queued::addAll)
                }, failures::add)
                startRead()
                runCurrent()
                assertEquals(2, reads)
                assertTrue(row.queueAlbumLoading.value)
                assertTrue(queued.isEmpty())
                queue.update(QueueEvent.AddToQueue(listOf(current.copy(id = "queued-a"))))
                view.value = queue.view()
                owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
                runCurrent()
                assertFalse(row.queueAlbumLoading.value)
                assertEquals(listOf("b"), queued)
                assertTrue(failures.isEmpty())

                for (count in listOf(1, 0)) {
                    trackCount = count
                    startRead()
                    runCurrent()
                    assertEquals(QueueAlbumFailure.NoOtherTracks, failures.last())
                }
                assertEquals(2, failures.size)

                trackCount = 2
                queue.update(QueueEvent.AddToQueue(listOf(current.copy(id = "queued-b", trackGuid = "b"))))
                view.value = queue.view()
                startRead()
                runCurrent()
                assertEquals(QueueAlbumFailure.AllTracksInQueue, failures.last())

                failRead = true
                startRead()
                runCurrent()
                assertTrue(failures.last() is QueueAlbumFailure.Read)
                assertEquals(4, failures.size)
                assertEquals(listOf("b"), queued)
                assertNull(row.failure.value)
            }
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    @Test fun upNextFiltersAReleaseAndKeepsAnExplicitTrack() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
        val pages = PageModels({ url, body, _ ->
            val response = musicAnswer(url, body)
            if (body == null) HttpResult(200, response) else {
                val batch = JSONObject(String(response))
                batch.getJSONArray("data").getJSONObject(1).getJSONObject("track").put("enclosure_type", "video/webm")
                HttpResult(200, batch.toString().toByteArray())
            }
        }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val queued = mutableListOf<List<FeedPageItem>>()
        val row = LibraryRowModel(library, pages) { tracks, _ -> queued.add(tracks) }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            for (place in UpNextPlace.entries) {
                row.upNext(LibraryItem.Release("f"), place)
                runCurrent()
                assertEquals(listOf("a"), queued.last().map { it.trackGuid })
                row.upNext(LibraryItem.Track("f", "b"), place)
                runCurrent()
                assertEquals("b", queued.last().single().trackGuid)
                assertEquals("video/webm", queued.last().single().candidates.single().mimeType)
            }
            assertEquals(4, queued.size)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun failedOrUnusablePageKeepsLibraryAndGivesRowFailure() = runTest {
        for (mode in listOf("failed", "missing-track", "empty-release")) {
            val dispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            val owner = Owner()
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
            val pages = PageModels({ url, body, _ ->
                if (mode == "failed") HttpResult(404, byteArrayOf())
                else if (mode == "empty-release") {
                    val feed = JSONObject(String(answer(2)))
                    feed.getJSONObject("data").put("tracks", org.json.JSONArray())
                    HttpResult(200, feed.toString().toByteArray())
                } else HttpResult(200, musicAnswer(url, body))
            }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
            val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
                { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
                MutableStateFlow(""), options, language = MutableStateFlow("en"))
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
    private fun podcastStep(url: String): HttpResult {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText())
            .getJSONArray("cases")
        val steps = (0 until cases.length()).map { cases.getJSONObject(it) }
            .single { it.getString("name") == "episode-page-reads-the-podcast-group" }.getJSONArray("steps")
        return if (!url.startsWith("${defaultNode()}/podcast/")) HttpResult(404, byteArrayOf())
        else HttpResult(200, steps.getJSONObject(if (url.contains("/tracks/")) 2 else 1)
            .getJSONObject("event").getJSONObject("body").toString().toByteArray())
    }

    /**
     * musicindex ADR 0149 R-PODSEARCH-1 item 5 and open point 4: the add of a show row and of an episode row reads the
     * page in the group podcast. The Library keeps the show as a release.
     */
    @Test fun showAndEpisodeRowsOfPodcastSearchAddFromThePodcastGroup() = runTest {
        val show = SearchListRow(false, "feed:s", SearchRowEntity.FEED, "s", null, null, "Show title", "Show",
            RowDotColor.FEED, false, null, null, false, null, null, null, SearchListRowTarget.Show("s", "Show title"))
        val episode = SearchListRow(false, "track:s:e", SearchRowEntity.TRACK, "e", "s", "Show title", "Episode one", "Episode",
            RowDotColor.TRACK, false, null, null, false, null, null, null, SearchListRowTarget.Episode("s", "e", "Episode one"))
        for (searchRow in listOf(show, episode)) {
            val dispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            val owner = Owner()
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, "{}".toByteArray()))
            val requests = mutableListOf<String>()
            val pages = PageModels({ url, _, _ -> requests.add(url); podcastStep(url) }, options, MutableStateFlow(""),
                { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
            val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
                { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
                MutableStateFlow(""), options, language = MutableStateFlow("en"))
            val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue step") }
            val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
            try {
                runCurrent()
                val item = requireNotNull(searchRow.libraryItem())
                row.add(item)
                runCurrent()
                assertNull(row.failure.value)
                assertTrue(requests.toString(), requests.isNotEmpty() &&
                    requests.all { it.startsWith("${defaultNode()}/podcast/v1/feeds/s") })
                assertEquals(LibraryItemState.InLibrary, row.saved.value.state(item))
                assertEquals(listOf("e"), library.views.value.allTracks.map { it.trackGuid })
                assertEquals(if (searchRow == show) listOf("s") else emptyList<String>(),
                    library.views.value.releases.map { it.feedGuid })
            } finally {
                store.clear()
                runCurrent()
                Dispatchers.resetMain()
            }
        }
    }

    /**
     * Podcast search task 003 step 3: the Library add of a queued item gives the group of its `QueueItem` to
     * `readRelease`. The app has no Library control in the Up Next sheet or the player, so this is the call that such a
     * control must make.
     */
    @Test fun queuedPodcastItemAddsFromThePodcastGroup() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, "{}".toByteArray()))
        val requests = mutableListOf<String>()
        val pages = PageModels({ url, _, _ -> requests.add(url); podcastStep(url) }, options, MutableStateFlow(""),
            { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue step") }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            runCurrent()
            val queued = QueueItem(group = MediumGroup.PODCAST, id = "id", feedGuid = "s", trackGuid = "e", title = "Episode one", artist = null, imageUrl = null,
                audioUrl = "https://example.com/e.mp3", candidates = emptyList(), durationSeconds = null, isExplicit = false, versions = emptyList())
            val item = LibraryItem.Track(queued.feedGuid, queued.trackGuid, queued.group)
            assertEquals(MediumGroup.PODCAST, item.group)
            row.add(item)
            runCurrent()
            assertNull(row.failure.value)
            assertTrue(requests.toString(), requests.isNotEmpty() &&
                requests.all { it.startsWith("${defaultNode()}/podcast/v1/feeds/s") })
            assertEquals(listOf("e"), library.views.value.allTracks.map { it.trackGuid })
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    /**
     * Podcast search task 003 step 4: a stored show keeps its group. Up Next of the stored show reads the page in the
     * group podcast, and its page open is the podcast page.
     */
    // musicindex ADR 0149 R-PODSEARCH-5: a podcast track of a selection reads its page in the group podcast, from the
    // open of the crate, also with no source page.
    @Test fun podcastAddTracksItemOpensItsPageInThePodcastGroup() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, "{}".toByteArray()))
        val requests = mutableListOf<String>()
        val pages = PageModels({ url, _, _ -> requests.add(url); podcastStep(url) }, options, MutableStateFlow(""),
            { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue step") }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            runCurrent()
            row.addTracks(listOf(pageItem("s", "e", MediumGroup.PODCAST)), null, false)
            runCurrent()
            assertFalse(row.playlistFailure.value)
            assertTrue(requests.toString(), requests.isNotEmpty() &&
                requests.all { it.startsWith("${defaultNode()}/podcast/v1/feeds/s") })
            assertEquals(listOf("e"), library.views.value.allTracks.map { it.trackGuid })
            assertEquals(MediumGroup.PODCAST, library.views.value.allTracks.single().group)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun storedPodcastReleaseReadsItsPageInThePodcastGroup() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, "{}".toByteArray()))
        val requests = mutableListOf<String>()
        val pages = PageModels({ url, _, _ -> requests.add(url); podcastStep(url) }, options, MutableStateFlow(""),
            { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val queued = mutableListOf<List<FeedPageItem>>()
        val row = LibraryRowModel(library, pages) { tracks, _ -> queued.add(tracks) }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            runCurrent()
            row.add(LibraryItem.Release("s", MediumGroup.PODCAST))
            runCurrent()
            val stored = library.views.value.releases.single()
            assertEquals(MediumGroup.PODCAST, stored.group)
            assertEquals(org.rainbrook.rainbrook.navigation.Page.Podcast("s", null, stored.title),
                org.rainbrook.rainbrook.ui.libraryReleasePage(stored.feedGuid, stored.title, stored.group))
            requests.clear()
            row.upNext(LibraryItem.Release(stored.feedGuid, stored.group), UpNextPlace.entries.first())
            runCurrent()
            assertTrue(requests.toString(), requests.isNotEmpty() &&
                requests.all { it.startsWith("${defaultNode()}/podcast/v1/feeds/s") })
            assertTrue(queued.single().all { it.group == MediumGroup.PODCAST })
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    /** musicindex ADR 0149 open points 3 and 4: the header of a show page gives Library, and its add keeps a release. */
    @Test fun showPageHeaderAddsTheShowAsARelease() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, "{}".toByteArray()))
        val pages = PageModels({ url, _, _ -> podcastStep(url) }, options, MutableStateFlow(""), { false },
            { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("pages", pages); put("library", library) }
        try {
            runCurrent()
            val page = pages.model(org.rainbrook.rainbrook.navigation.Page.Podcast("s", null, "Show title"))
            runCurrent()
            val view = page.views.value
            assertEquals(PageRightIcon.LIBRARY, view.header?.actions?.right)
            assertTrue(view.canAddRelease)
            // The call of the header button in FeedPageScreen.
            assertTrue(library.add(LibraryAddTarget.ReleaseFeed("s", MediumGroup.PODCAST), view))
            runCurrent()
            assertEquals(listOf("s"), library.views.value.releases.map { it.feedGuid })
            assertEquals(listOf("e"), library.views.value.allTracks.map { it.trackGuid })
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    /**
     * The crate gives Download and Auto-boost to each page of the kind release, also to a show page and an episode page.
     * The header Download of a show page downloads the show, and of an episode page its rows, in the group podcast.
     */
    @Test fun podcastPageHeaderDownloadsInThePodcastGroup() = runTest {
        for (trackGuid in listOf(null, "e")) {
            val dispatcher = StandardTestDispatcher(testScheduler)
            Dispatchers.setMain(dispatcher)
            val owner = Owner()
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, "{}".toByteArray()))
            val requests = mutableListOf<String>()
            val pages = PageModels({ url, _, _ -> requests.add(url); podcastStep(url) }, options, MutableStateFlow(""),
                { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
            val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
                { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
                MutableStateFlow(""), options, language = MutableStateFlow("en"))
            val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue step") }
            val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
            try {
                runCurrent()
                val page = pages.model(org.rainbrook.rainbrook.navigation.Page.Podcast("s", trackGuid, "Title"))
                runCurrent()
                val view = page.views.value
                assertEquals(PageKind.RELEASE, view.header?.kind)
                val menu = org.rainbrook.rainbrook.page.PageMenu.shown(view.header?.actions?.menu.orEmpty())
                assertTrue(menu.toString(), PageMenuItem.DOWNLOAD in menu && PageMenuItem.AUTO_BOOST in menu)
                val release = if (trackGuid == null) LibraryItem.Release("s", MediumGroup.PODCAST) else null
                row.downloadPage(release, view, view.rows.mapNotNull { it.item })
                runCurrent()
                assertNull(row.failure.value)
                assertTrue(requests.toString(), requests.isNotEmpty() &&
                    requests.all { it.startsWith("${defaultNode()}/podcast/v1/feeds/s") })
                assertEquals(listOf("e"), library.views.value.allTracks.map { it.trackGuid })
                assertEquals(if (trackGuid == null) listOf("s") else emptyList<String>(),
                    library.views.value.releases.map { it.feedGuid })
            } finally {
                store.clear()
                runCurrent()
                Dispatchers.resetMain()
            }
        }
    }

    private fun pageItem(feedGuid: String, trackGuid: String, group: MediumGroup = MediumGroup.MUSIC) =
        FeedPageItem(group = group, feedGuid = feedGuid, trackGuid = trackGuid, title = trackGuid, artist = null,
            imageUrl = null, audioUrl = "https://audio.example/$trackGuid",
            candidates = listOf(MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = null,
                sources = listOf("https://audio.example/$trackGuid"), title = null, bitrate = null, height = null, lang = null,
                codecs = null, rel = null)), durationSecs = null, isExplicit = false, versions = emptyList())

    /** Adds a page selection with the fake of batch-release, and gives the requests and the stored tracks. */
    private fun TestScope.addSelection(items: List<FeedPageItem>, repeat: Boolean): Pair<List<String>, List<Pair<String, String>>> {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
        val requests = mutableListOf<String>()
        val pages = PageModels({ url, body, _ ->
            requests.add(url)
            HttpResult(200, musicAnswer(url, body))
        }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue step") }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            runCurrent()
            row.addTracks(items, null, false)
            runCurrent()
            assertFalse(row.playlistFailure.value)
            assertFalse(row.playlistLoading.value)
            val first = requests.toList()
            if (repeat) {
                row.addTracks(items, null, false)
                runCurrent()
                assertEquals("A stored selection reads no page", first, requests)
            }
            return first to library.views.value.allTracks.map { it.feedGuid to it.trackGuid }
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    // A selection of more than one track reads one release page for each feed and group (libraryAddTrackPageOpens).
    @Test fun pageSelectionResolvesOneReleaseAndAddsBothTracks() = runTest {
        val (requests, tracks) = addSelection(listOf(pageItem("f", "a"), pageItem("f", "b")), repeat = true)
        assertEquals(setOf("f" to "a", "f" to "b"), tracks.toSet())
        assertEquals(requests.toString(), 2, requests.size)
    }

    @Test fun downloadOfAPageWithAHiddenTrackAddsTheCompleteRelease() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
        val pages = PageModels({ url, body, _ ->
            HttpResult(200, if (body == null) musicAnswer(url, null) else JSONObject(String(musicAnswer(url, body))).apply {
                val rows = getJSONArray("data")
                (0 until rows.length()).map(rows::getJSONObject).single { it.getString("track_guid") == "a" }
                    .getJSONObject("track").put("explicit", true)
            }.toString().toByteArray())
        }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val library = LibraryContent(LibraryFiles(temporary.newFolder()), { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options, language = MutableStateFlow("en"))
        val row = LibraryRowModel(library, pages) { _, _ -> error("Unexpected queue step") }
        val store = ViewModelStore().apply { put("pages", pages); put("library", library); put("row", row) }
        try {
            runCurrent()
            val page = pages.model(org.rainbrook.rainbrook.navigation.Page.Release("f", "Title"))
            runCurrent()
            val view = page.views.value
            assertEquals(1u, view.hiddenCount)
            row.downloadPage(LibraryItem.Release("f"), view, view.rows.mapNotNull { it.item })
            runCurrent()
            assertNull(row.failure.value)
            assertEquals(listOf("f"), library.views.value.releases.map { it.feedGuid })
            assertEquals(mapOf("a" to true, "b" to false),
                library.views.value.allTracks.associate { it.trackGuid to it.isExplicit })
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    @Test fun pageSelectionWithNoItemCandidateUsesThePageRow() = runTest {
        val items = listOf(pageItem("f", "a"), pageItem("f", "b")).map { it.copy(candidates = emptyList()) }
        val (requests, tracks) = addSelection(items, repeat = false)
        assertEquals(setOf("f" to "a", "f" to "b"), tracks.toSet())
        assertEquals(requests.toString(), 2, requests.size)
    }

    @Test fun pageSelectionOfTwoFeedsReadsOneReleasePageForEachFeed() = runTest {
        val (requests, tracks) = addSelection(listOf(pageItem("f", "a"), pageItem("g", "b")), repeat = false)
        assertEquals(listOf("f" to "a", "g" to "b"), tracks)
        assertEquals(requests.toString(), 4, requests.size)
        assertEquals(requests.toString(), 1, requests.count { "/feeds/f?" in it })
        assertEquals(requests.toString(), 1, requests.count { "/feeds/g?" in it })
    }

}
