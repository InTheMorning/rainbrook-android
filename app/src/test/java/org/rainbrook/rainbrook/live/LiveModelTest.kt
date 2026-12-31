package org.rainbrook.rainbrook.live

import androidx.lifecycle.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.*
import org.rainbrook.rainbrook.station.*
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class LiveModelTest {
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }
    private class Store(var value: LiveSegment?) : LiveSegmentStore {
        override fun read() = value
        override fun set(segment: LiveSegment) { value = segment }
    }
    private class Recording(private val binding: LiveTabBinding) : ListBinding<LiveTabEvent, LiveTabView> by binding {
        val events = mutableListOf<LiveTabEvent>()
        var closed = false
        override fun update(event: LiveTabEvent): List<ListEffect> {
            events.add(event)
            return binding.update(event)
        }
        override fun update(batch: List<LiveTabEvent>) = batch.flatMap(::update)
        override fun close() { closed = true; binding.close() }
    }
    private fun body(url: String) = LiveModelTest::class.java.getResourceAsStream("/live/" + when {
        "view=upcoming" in url -> "upcoming"
        "status=ended" in url -> "ended"
        else -> "now"
    } + ".json")!!.use { it.readBytes() }

    private fun TestScope.withModel(stored: LiveSegment?, index: String? = null, check: TestScope.(LiveModel, Store, Recording, Owner) -> Unit) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val store = Store(stored)
        val binding = Recording(LiveTabBinding(LiveTabList("https://node.example")) { 1000000 })
        val model = LiveModel(binding, store, { url, _, _ -> HttpResult(200, body(url)) },
            { testScheduler.currentTime }, { 1000000 }, backgroundScope, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"), index = index)
        try { check(model, store, binding, owner) } finally {
            model.close()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun optionsFailureReplacesTheEmptySegmentUntilRetrySucceeds() = runTest {
        val base = "https://node.example"
        val language = MutableStateFlow("en")
        val dispatcher = StandardTestDispatcher(testScheduler)
        val rule = "musicindex ADR 0125 R-API-4"
        withModel(LiveSegment.MUSIC, index = base) { model, _, binding, _ ->
            var requests = 0
            val options = NodeOptionsModel(base, { _, _, _ ->
                if (++requests == 1) HttpResult(500, byteArrayOf()) else HttpResult(200, "{}".toByteArray())
            }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language)
            val library = LibraryModel.withBaseUrl(base)
            val stations = StationList(base)
            try {
                model.observe(MutableStateFlow(library.view("en")), MutableStateFlow(stations.view("en")),
                    options.options, MutableStateFlow(""), base = base, nodeOptions = options)
                model.open(emptyList())
                options.open()
                runCurrent()
                assertEquals(rule, ReadFailure.ANSWER, (model.options.value as? NodeOptionsState.Failed)?.failure)
                assertTrue(rule, binding.events.none { it is LiveTabEvent.Open })
                model.retry()
                runCurrent()
                assertEquals(rule, NodeOptionsState.Known, model.options.value)
                assertEquals(rule, 2, requests)
                assertTrue(rule, model.views.value.music.liveNow.isNotEmpty())
            } finally {
                options.close()
                stations.close()
                library.close()
            }
        }
    }

    @Test fun storedSegmentPrecedesOpenAndOpenRunsOnlyOnce() = runTest {
        withModel(LiveSegment.MY_STATIONS) { model, store, binding, _ ->
            model.open(listOf("f"))
            model.open(listOf("f"))
            runCurrent()
            val opening = binding.events.filter { it is LiveTabEvent.Segment || it is LiveTabEvent.Open }
            assertTrue(opening[0] is LiveTabEvent.Segment)
            assertTrue(opening[1] is LiveTabEvent.Open)
            assertEquals(1, binding.events.count { it is LiveTabEvent.Open })
            assertEquals(LiveSegment.MY_STATIONS, model.views.value.segment)
            model.select(LiveSegment.MUSIC)
            runCurrent()
            assertEquals(LiveSegment.MUSIC, model.views.value.segment)
            assertEquals(LiveSegment.MUSIC, store.value)
        }
    }

    @Test fun hideClosesTabAndNextOpenOpensItAgain() = runTest {
        withModel(null) { model, _, binding, _ ->
            model.open(emptyList())
            runCurrent()
            model.hide()
            runCurrent()
            assertTrue(binding.events.last() is LiveTabEvent.Closed)
            assertFalse(binding.closed)
            model.open(listOf("new-feed"))
            runCurrent()
            val events = binding.events.filter { it is LiveTabEvent.Open || it is LiveTabEvent.Closed }
            assertEquals(3, events.size)
            assertTrue(events[0] is LiveTabEvent.Open)
            assertTrue(events[1] is LiveTabEvent.Closed)
            assertEquals(listOf("new-feed"), (events[2] as LiveTabEvent.Open).feeds)
        }
    }

    @Test fun viewsWhileShownOpenTheTabForTheFirstCollectorAndCloseItAfterTheLast() = runTest {
        withModel(LiveSegment.MY_STATIONS) { model, _, binding, _ ->
            fun changes() = binding.events.filter { it is LiveTabEvent.Open || it is LiveTabEvent.Closed }.map { it is LiveTabEvent.Open }
            val first = backgroundScope.launch { model.viewsWhileShown.collect {} }
            runCurrent()
            val second = backgroundScope.launch { model.viewsWhileShown.collect {} }
            runCurrent()
            first.cancel()
            runCurrent()
            assertEquals("Two pages can show during a page change.", listOf(true), changes())
            second.cancel()
            runCurrent()
            assertEquals(listOf(true, false), changes())
        }
    }

    @Test fun noStoredSegmentLeavesSelectionToCrateAndSelectionIsSaved() = runTest {
        withModel(null) { model, store, binding, _ ->
            model.open(listOf("f"))
            runCurrent()
            assertEquals(1, binding.events.count { it is LiveTabEvent.Open })
            assertFalse(binding.events.any { it is LiveTabEvent.Segment })
            model.select(LiveSegment.MUSIC)
            runCurrent()
            assertEquals(LiveSegment.MUSIC, store.value)
        }
    }

    @Test fun crateKeepsMyStationsAndLoadsFollowedSections() {
        LiveTabList("https://node.example").use { list ->
            list.update(LiveTabEvent.Segment(LiveSegment.MY_STATIONS, 0u, 1000000))
            val pending = ArrayDeque(list.update(LiveTabEvent.Open(listOf("f"), 0u, 1000000)))
            while (pending.isNotEmpty()) {
                val effect = pending.removeFirst()
                if (effect is ListEffect.Send) pending.addAll(list.update(
                    LiveTabEvent.Response(effect.request, 200u, null, body(effect.url), 0u)))
            }
            val view = list.view("en")
            assertEquals(LiveSegment.MY_STATIONS, view.segment)
            assertEquals(listOf("a"), view.liveNow.map { it.id })
            val upcoming = view.startingSoon.single()
            assertEquals("b", upcoming.id)
            assertEquals(1003600L, upcoming.scheduledStart)
            assertFalse(upcoming.showsLiveDot)
            assertEquals(listOf("c"), view.recentlyLive.map { it.id })
            assertEquals(ListState.Idle, view.state)
        }
    }

    @Test fun addUsesStationListAndStationsEventSetsAddedWithoutHttp() = runTest {
        withModel(LiveSegment.MUSIC) { model, _, binding, _ ->
            val dispatcher = StandardTestDispatcher(testScheduler)
            var storedStations = "[]"
            val store = StationStore(object : StationValues {
                override fun read(key: String): String? = null
                override fun write(json: String, selected: String?) { storedStations = json }
            })
            val stations = StationsModel(store.load("https://node.example", "en"), store,
                { _, _, _ -> error("Add must not send HTTP") }, { testScheduler.currentTime },
                backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
            val library = LibraryModel.withBaseUrl("https://node.example")
            try {
                model.observe(MutableStateFlow(library.view("en")), stations.views,
                    MutableStateFlow(null), MutableStateFlow(""))
                model.open(emptyList())
                runCurrent()
                val row = model.views.value.music.liveNow.first { it.id == "a" }
                assertFalse(row.added)
                val requests = binding.events.count { it is LiveTabEvent.Response }
                val selected = stations.views.value.selected
                model.add(row.copy(feedTitle = "Feed title"), stations)
                runCurrent()
                val station = stations.views.value.rows.last()
                assertEquals(row.feedGuid, stations.views.value.feedGuids.single())
                assertEquals("Feed title", station.name)
                assertEquals("https://image.example/cover.jpg", row.imageUrl)
                assertEquals(row.imageUrl, station.imageUrl)
                val stored = org.json.JSONArray(storedStations)
                assertEquals(row.id, stored.getJSONObject(stored.length() - 1).getString("liveItemGuid"))
                assertEquals(StationKind.Feed(row.group, row.feedGuid), station.kind)
                assertNotNull(java.util.UUID.fromString(station.id))
                assertEquals(selected, stations.views.value.selected)
                assertTrue(model.views.value.music.liveNow.first { it.id == "a" }.added)
                assertEquals(requests, binding.events.count { it is LiveTabEvent.Response })
            } finally { stations.close(); library.close() }
        }
    }

    @Test fun libraryChangesSendOnlyFollowedFeedGuids() = runTest {
        withModel(LiveSegment.MY_STATIONS) { model, _, binding, _ ->
            LibraryModel.withBaseUrl("https://node.example").use { library ->
                StationList("https://node.example").use { stations ->
                    val content = MutableStateFlow(library.view("en"))
                    model.observe(content, MutableStateFlow(stations.view("en")), MutableStateFlow(null), MutableStateFlow(""))
                    model.open(emptyList())
                    runCurrent()
                    content.value = content.value.copy(followedFeeds = listOf("f"), follows = listOf(
                        Follow(FollowKind.ARTIST_NAME, "artist", "Artist"),
                        Follow(FollowKind.ARTIST_PUBLISHER, "publisher", "Publisher")))
                    runCurrent()
                    val follows = binding.events.filterIsInstance<LiveTabEvent.Follows>().last()
                    assertEquals(listOf("f"), follows.feeds)
                    assertEquals(1000000L, follows.unixSecs)
                    val count = binding.events.count { it is LiveTabEvent.Follows }
                    content.value = content.value.copy(followedFeedsState = ListState.Loading, follows = emptyList())
                    runCurrent()
                    assertEquals(count, binding.events.count { it is LiveTabEvent.Follows })
                }
            }
        }
    }

    @Test fun lifecycleAndRunnerTimerUseBothClocksAndCloseStopsEvents() = runTest {
        withModel(LiveSegment.MUSIC) { model, _, binding, owner ->
            model.open(emptyList())
            runCurrent()
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            runCurrent()
            assertTrue(binding.events.last() is LiveTabEvent.AppPaused)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            val resumed = binding.events.filterIsInstance<LiveTabEvent.AppResumed>().last()
            assertEquals(1000000L, resumed.unixSecs)
            advanceTimeBy(60001)
            runCurrent()
            val clock = binding.events.filterIsInstance<LiveTabEvent.Clock>().first()
            assertEquals(60000uL, clock.nowMs)
            assertEquals(1000000L, clock.unixSecs)
            model.close()
            runCurrent()
            assertTrue(binding.closed)
            val count = binding.events.size
            advanceTimeBy(120000)
            runCurrent()
            assertEquals(count, binding.events.size)
        }
    }
}
