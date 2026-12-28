package org.rainbrook.rainbrook.station

import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class StationsModelTest {
    private val feed = """{"data":{"feed_guid":"f","title":"Feed","feed_url":"https://feed.example/rss",
        "copy_count":0,"created_at":0,"updated_at":0,"explicit":false,"tracks":[],"live_items":[{
        "live_item_guid":"live","status":"live","title":"Show","enclosure_url":"https://stream.example/live",
        "alternate_enclosures":[],"live_values":[],"confirming_relay":true,"in_now_view":true,
        "in_upcoming_view":false,"link_scheme_added":false}]},"meta":{"api_version":"1","node_pubkey":"node"},
        "pagination":{"has_more":false,"cursor":null}}""".toByteArray()

    @Test fun feedDeletionRestoresPositionSelectionAndStoredList() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val values = MemoryStationValues()
        val store = StationStore(values)
        val model = StationsModel(store.load("https://node.example", "en"), store,
            { _, _, _ -> HttpResult(200, feed) }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        model.send(StationEvent.AddTyped("first", "First", "https://first.example/live", "", ""))
        model.send(StationEvent.AddFeed("feed", "f", MediumGroup.PODCAST, "live", "Feed", null))
        model.send(StationEvent.AddTyped("last", "Last", "https://last.example/live", "", ""))
        model.send(StationEvent.Select("feed"))
        runCurrent()
        val before = model.views.value
        var deletion: StationDeletion? = null
        model.send(StationEvent.Delete("feed")) { deletion = it.deletion }
        runCurrent()
        assertNotNull(deletion)
        assertEquals(listOf("first", "last"), model.views.value.rows.map { it.id })
        assertNull(model.selected)
        model.send(StationEvent.Restore(deletion!!))
        runCurrent()
        assertEquals(before, model.views.value)
        store.load("https://node.example", "en").use { assertEquals(before, it.view("en")) }
        model.close()
        runCurrent()
    }

    @Test fun pendingFeedPlayUsesResponseAndNewPlayReplacesCallback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = StationStore(MemoryStationValues())
        val urls = mutableListOf<String>()
        val model = StationsModel(store.load("https://node.example", "en"), store,
            { url, _, _ -> urls.add(url); HttpResult(200, feed) },
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        model.send(StationEvent.AddTyped("typed", "Typed", "https://typed.example/live", "", ""))
        model.send(StationEvent.AddFeed("feed", "f", MediumGroup.PODCAST, "live", "Feed", null))
        var superseded = false
        var played: StationPlay? = null
        model.play("feed", { superseded = true })
        model.play("typed", { played = it })
        runCurrent()
        assertFalse(superseded)
        assertEquals("typed", played?.id)
        assertTrue(urls.isEmpty())
        played = null
        model.play("feed", { played = it }, select = true)
        runCurrent()
        assertEquals(listOf("https://node.example/podcast/v1/feeds/f"), urls)
        assertEquals(listOf("https://stream.example/live"), played?.candidates?.flatMap { it.sources })
        assertNull(played?.trackInfo)
        assertEquals("feed", model.selected?.id)
        assertTrue(model.views.value.rows.first { it.id == "feed" }.showsLiveDot)
        model.close()
        runCurrent()
    }

    @Test fun runnerSendsRetryClockAndNetworkFailure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = StationStore(MemoryStationValues())
        var requests = 0
        val model = StationsModel(store.load("https://node.example", "en"), store, { _, _, _ ->
            requests++
            when (requests) {
                1 -> HttpResult(429, byteArrayOf(), "1")
                2 -> HttpResult(200, feed)
                else -> throw IOException("test failure")
            }
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        model.send(StationEvent.AddFeed("feed", "f", MediumGroup.MUSIC, "live", "Feed", null))
        var played: StationPlay? = null
        model.play("feed", { played = it })
        runCurrent()
        assertNull(played)
        advanceTimeBy(1100)
        runCurrent()
        assertEquals("feed", played?.id)
        model.open()
        runCurrent()
        assertTrue(model.views.value.rows.last().state is StationState.Failed)
        model.close()
        runCurrent()
    }

    @Test fun leaveClosesTheFeedRetryAndOpenReadsAgain() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = StationStore(MemoryStationValues())
        var requests = 0
        val model = StationsModel(store.load("https://node.example", "en"), store, { _, _, _ ->
            requests++
            HttpResult(429, byteArrayOf(), "1")
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        model.send(StationEvent.AddFeed("feed", "f", MediumGroup.MUSIC, "live", "Feed", null))
        model.open()
        runCurrent()
        val opened = requests
        assertTrue(opened > 0)
        model.leave()
        runCurrent()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(opened, requests)
        model.open()
        runCurrent()
        assertTrue(requests > opened)
        model.close()
        runCurrent()
    }

    @Test fun visibleFeedRefreshesEveryMinuteUntilLeave() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = StationStore(MemoryStationValues())
        val requests = mutableListOf<Long>()
        val model = StationsModel(store.load("https://node.example", "en"), store, { _, _, _ ->
            requests += testScheduler.currentTime
            HttpResult(200, feed)
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        model.send(StationEvent.AddFeed("feed", "f", MediumGroup.MUSIC, "live", "Feed", null))
        model.open()
        runCurrent()
        advanceTimeBy(59_999)
        runCurrent()
        assertEquals(listOf(0L), requests)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(0L, 60_000L), requests)
        model.leave()
        runCurrent()
        advanceTimeBy(300_000)
        runCurrent()
        assertEquals(listOf(0L, 60_000L), requests)
        model.close()
        runCurrent()
    }

    @Test fun theClockUpdatesTheStateAfterTheStartTime() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = StationStore(MemoryStationValues())
        val start = 1_800_000_030L
        val upcoming = feed.decodeToString()
            .replace("\"status\":\"live\"", "\"status\":\"pending\",\"scheduled_start\":$start")
            .replace("\"enclosure_url\":\"https://stream.example/live\"", "\"enclosure_url\":null")
            .replace("\"in_now_view\":true", "\"in_now_view\":false")
            .replace("\"in_upcoming_view\":false", "\"in_upcoming_view\":true")
            .toByteArray()
        val model = StationsModel(store.load("https://node.example", "en"), store, { _, _, _ -> HttpResult(200, upcoming) },
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"),
            unixSeconds = { 1_800_000_000L + testScheduler.currentTime / 1000 })
        model.send(StationEvent.AddFeed("feed", "f", MediumGroup.PODCAST, "live", "Feed", null))
        model.open()
        runCurrent()
        assertEquals(StationRowState.Next(start), model.views.value.rows.single().rowState)
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(StationRowState.OffAir, model.views.value.rows.single().rowState)
        model.close()
        runCurrent()
    }

    @Test fun leavingTheStationListAbortsAnActiveHttpRequest() = runTest {
        val events = StandardTestDispatcher(testScheduler)
        val store = StationStore(MemoryStationValues())
        val started = CountDownLatch(1)
        val aborted = CountDownLatch(1)
        Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { io ->
            val model = StationsModel(store.load("https://node.example", "en"), store, { _, _, abort ->
                abort.register { aborted.countDown() }
                started.countDown()
                aborted.await(5, TimeUnit.SECONDS)
                throw IOException("Request stopped")
            }, { testScheduler.currentTime }, backgroundScope, events, io, language = MutableStateFlow("en"))
            try {
                model.send(StationEvent.AddFeed("feed", "f", MediumGroup.MUSIC, "live", "Feed", null))
                model.open()
                runCurrent()
                assertTrue(started.await(5, TimeUnit.SECONDS))
                model.leave()
                runCurrent()
                assertEquals(0L, aborted.count)
            } finally {
                model.close()
                runCurrent()
            }
        }
    }

    @Test fun leaveKeepsTheReadOfAWaitingPlay() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = StationStore(MemoryStationValues())
        var requests = 0
        val model = StationsModel(store.load("https://node.example", "en"), store, { _, _, _ ->
            requests++
            if (requests == 1) HttpResult(429, byteArrayOf(), "1") else HttpResult(200, feed)
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        model.send(StationEvent.AddFeed("feed", "f", MediumGroup.MUSIC, "live", "Feed", null))
        var played: StationPlay? = null
        model.open()
        model.play("feed", { played = it })
        runCurrent()
        model.leave()
        runCurrent()
        assertNull(played)
        advanceTimeBy(1100)
        runCurrent()
        assertEquals("feed", played?.id)
        assertEquals(2, requests)
        advanceTimeBy(300_000)
        runCurrent()
        assertEquals(2, requests)
        model.close()
        runCurrent()
    }

    @Test fun rejectedEditorEventKeepsStoredTextAndReportsCrateError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val values = MemoryStationValues()
        val store = StationStore(values)
        val model = StationsModel(store.load("https://node.example", "en"), store,
            { _, _, _ -> error("No HTTP request was expected") },
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        var error: StationError? = null
        val before = values.values.toMap()
        model.send(StationEvent.AddTyped("bad", "Invalid", "", "", ""), onError = { error = it })
        runCurrent()
        val code = requireNotNull(error)
        assertTrue(code is StationError.Stream)
        assertTrue(stationErrorText(code, "fr").isNotEmpty())
        assertEquals(before, values.values)
        assertEquals(0, values.writes)
        model.close()
        runCurrent()
    }

    // musicindex ADR 0165 R-SELECT-6 items 2 and 3, and ADR 0140 R-STATION-3 item 4.
    @Test fun selectedStreamStaysInTheStoredListAndPlaysFirst() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val values = MemoryStationValues()
        val store = StationStore(values)
        val model = StationsModel(store.load("https://node.example", "en"), store,
            { _, _, _ -> error("No HTTP request was expected") },
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        val first = "https://first.example/live"
        val second = "https://second.example/live"
        model.send(StationEvent.AddTyped("typed", "Typed", first, second, ""))
        runCurrent()
        val alternate = model.views.value.rows.single().candidates[1]
        model.send(StationEvent.SelectStream("typed", alternate))
        var played: StationPlay? = null
        model.play("typed", { played = it })
        runCurrent()
        assertEquals(listOf(second, first), played?.candidates?.flatMap { it.sources })
        store.load("https://node.example", "en").use { stored ->
            val row = stored.view("en").rows.single()
            assertEquals(listOf(second, first), row.candidates.flatMap { it.sources })
            assertEquals(first, row.stream)
            assertEquals(second, row.alternateStream)
        }
        model.close()
        runCurrent()
    }

    @Test fun selectionBeforeFeedRetryKeepsPlayCallback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = StationStore(MemoryStationValues())
        var requests = 0
        val model = StationsModel(store.load("https://node.example", "en"), store, { _, _, _ ->
            requests++
            if (requests == 1) HttpResult(404, byteArrayOf()) else HttpResult(200, feed)
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        model.send(StationEvent.AddFeed("feed", "f", MediumGroup.MUSIC, "live", "Feed", null))
        model.open()
        runCurrent()
        assertEquals(StationState.OffAir, model.views.value.rows.last().state)
        var played: StationPlay? = null
        model.play("feed", { played = it }, select = true)
        runCurrent()
        assertEquals("feed", played?.id)
        model.close()
        runCurrent()
    }

    // Rainbrook ADR 0029 Decision 3: a Stop ends the wait of a Play.
    @Test fun cancelledPlayDoesNotStartAfterItsRead() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = StationStore(MemoryStationValues())
        var requests = 0
        val model = StationsModel(store.load("https://node.example", "en"), store, { _, _, _ ->
            requests++
            if (requests == 1) HttpResult(429, byteArrayOf(), "1") else HttpResult(200, feed)
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        model.send(StationEvent.AddFeed("feed", "f", MediumGroup.MUSIC, "live", "Feed", null))
        var played: StationPlay? = null
        model.play("feed", { played = it })
        runCurrent()
        model.cancelPlay()
        runCurrent()
        advanceTimeBy(10_000)
        runCurrent()
        assertNull(played)
        model.close()
        runCurrent()
    }

}
