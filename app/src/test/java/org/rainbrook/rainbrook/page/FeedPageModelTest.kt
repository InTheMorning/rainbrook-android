package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.CoverSource
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class FeedPageModelTest {
    private fun steps(name: String): org.json.JSONArray {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText()).getJSONArray("cases")
        return (0 until cases.length()).map { cases.getJSONObject(it) }.single { it.getString("name") == name }.getJSONArray("steps")
    }

    private fun org.json.JSONArray.answer(index: Int) = getJSONObject(index).getJSONObject("event").getJSONObject("body").toString().toByteArray()
    private fun options(batch: Boolean) = nodeOptions(200u, (if (batch) """{"capabilities":["track_batch"]}""" else """{"capabilities":[]}""").toByteArray())

    @Test fun aShowUsesSavedEpisodeOrderForRowsAndSourceOrderForPlayback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val selections = MutableStateFlow(readListSelections(null, ListLayout.ROWS).selectSort(PhoneList.EPISODES, ListSort.OLDEST))
        val cases = steps("Show sort keeps the feed and queue sequence")
        var requests = 0
        val model = FeedPageModel(FeedPageEvent.Open(FeedPageKind.RELEASE, "s", null, MediumGroup.PODCAST),
            { _, _, _ -> HttpResult(200, cases.answer(2 + requests++)) },
            MutableStateFlow<NodeOptions?>(options(false)), { testScheduler.currentTime }, backgroundScope,
            dispatcher, dispatcher, language = MutableStateFlow("en"), selections = selections)
        try {
            runCurrent()
            val view = model.views.value
            val page = view.screenState(CoverSource.Index)
            val first = page.rows[view.episodes!!.order.first().toInt()]
            assertEquals("older", first.trackGuid)
            assertEquals("older", page.queueFrom(first)!!.let { it.items[it.start].trackGuid })
            assertEquals("e", page.queueFromStart()!!.items.first().trackGuid)
            selections.value = selections.value.selectSort(PhoneList.EPISODES, ListSort.NEWEST)
            runCurrent()
            assertEquals(listOf(0u, 1u), model.views.value.episodes!!.order)
            assertEquals(3, requests)
        } finally {
            model.close()
            runCurrent()
        }
    }

    @Test fun knownOptionsSelectBatchOrSingleRequests() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        for (batch in listOf(true, false)) {
            val cases = steps(if (batch) "batch-release" else "album-and-funding-links")
            val requests = mutableListOf<Pair<String, String?>>()
            val model = FeedPageModel(FeedPageKind.RELEASE, "f", { url, body, _ ->
                requests.add(url to body)
                HttpResult(200, cases.answer(if (requests.size == 1) { if (batch) 2 else 1 } else { if (batch) 3 else requests.size }))
            }, MutableStateFlow<NodeOptions?>(options(batch)), { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
            runCurrent()
            assertEquals(if (batch) 2 else 3, requests.size)
            assertNull(requests.first().second)
            assertTrue(requests.first().first.contains("/feeds/f?"))
            if (batch) {
                assertTrue(requests.last().first.endsWith("/v1/track-batch?include=source_enclosures"))
                assertEquals(2, JSONObject(requests.last().second!!).getJSONArray("tracks").length())
            } else {
                assertTrue(requests.all { it.second == null })
                assertTrue(requests[1].first.endsWith("/tracks/a?include=source_enclosures"))
                assertTrue(requests[2].first.endsWith("/tracks/b?include=source_enclosures"))
            }
            assertTrue(model.views.value.canPlay)
            model.close()
            runCurrent()
        }
    }

    @Test fun lateOptionsConfigureTracksBeforeTheFeedAnswer() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val options = MutableStateFlow<NodeOptions?>(null)
        val cases = steps("batch-release")
        val started = CountDownLatch(1)
        val answer = CompletableFuture<HttpResult>()
        val requests = java.util.Collections.synchronizedList(mutableListOf<Pair<String, String?>>())
        val model = FeedPageModel(FeedPageKind.RELEASE, "f", { url, body, _ ->
            requests.add(url to body)
            if (body == null) {
                started.countDown()
                answer.get(5, TimeUnit.SECONDS)
            } else HttpResult(200, cases.answer(3))
        }, options, { testScheduler.currentTime }, backgroundScope, dispatcher, Dispatchers.IO, language = MutableStateFlow("en"))
        try {
            runCurrent()
            assertTrue(started.await(5, TimeUnit.SECONDS))
            assertEquals(1, requests.size)
            assertNull(requests.first().second)
            options.value = options(true)
            runCurrent()
            answer.complete(HttpResult(200, cases.answer(2)))
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (!model.views.value.canPlay && System.nanoTime() < deadline) {
                runCurrent()
                Thread.sleep(1)
            }
            assertTrue(model.views.value.canPlay)
            assertEquals(2, requests.size)
            assertTrue(requests.last().first.endsWith("/v1/track-batch?include=source_enclosures"))
            assertNotNull(requests.last().second)
        } finally {
            answer.complete(HttpResult(500, byteArrayOf()))
            model.close()
            runCurrent()
        }
    }

    @Test fun failedBatchKeepsRowsAndRetrySendsOnlyTheBatch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cases = steps("batch-failure-503")
        val requests = mutableListOf<Pair<String, String?>>()
        val model = FeedPageModel(FeedPageKind.RELEASE, "f", { url, body, _ ->
            requests.add(url to body)
            when (requests.size) {
                1 -> HttpResult(200, cases.answer(2))
                2 -> HttpResult(503, byteArrayOf())
                else -> HttpResult(200, cases.answer(5))
            }
        }, MutableStateFlow<NodeOptions?>(options(true)), { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runCurrent()
        val failed = model.views.value
        assertTrue(failed.state is ListState.Failed)
        assertEquals(2, failed.rows.size)
        assertTrue(failed.rows.all { it.pending })
        assertTrue(failed.screenState(CoverSource.Index).rows.none { failed.screenState(CoverSource.Index).showsLoading(it) })
        model.retry()
        runCurrent()
        assertEquals(3, requests.size)
        assertEquals(requests[1], requests[2])
        assertEquals(1, requests.count { it.second == null })
        assertEquals(failed.rows.map { it.id }, model.views.value.rows.map { it.id })
        assertTrue(model.views.value.canPlay)
        model.close()
        runCurrent()
    }

    @Test fun optionsAreSentOnceAndCloseCancelsTheWait() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val options = MutableStateFlow<NodeOptions?>(null)
        val cases = steps("batch-release")
        var calls = 0
        val model = FeedPageModel(FeedPageKind.RELEASE, "f", { _, _, _ ->
            calls++
            HttpResult(500, byteArrayOf())
        }, options, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runCurrent()
        model.close()
        runCurrent()
        options.value = options(true)
        runCurrent()
        model.retry()
        runCurrent()
        assertEquals(1, calls)
        assertEquals(ListState.Idle, model.views.value.state)

        val shared = MutableStateFlow<NodeOptions?>(options(true))
        val bodies = mutableListOf<String?>()
        val active = FeedPageModel(FeedPageKind.RELEASE, "f", { _, body, _ ->
            bodies.add(body)
            if (body == null) {
                shared.value = options(false)
                HttpResult(200, cases.answer(2))
            } else HttpResult(200, cases.answer(3))
        }, shared, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runCurrent()
        assertEquals(2, bodies.size)
        assertNotNull(bodies.last())
        assertTrue(active.views.value.canPlay)
        active.close()
        runCurrent()
    }
    @Test fun publisherWorksExposeLibListsAcrossPages() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cases = steps("artist-publisher-works")
        var requests = 0
        val model = FeedPageModel(FeedPageKind.ARTIST_PUBLISHER, "pub", { _, _, _ ->
            requests++
            HttpResult(200, cases.answer(requests))
        }, MutableStateFlow<NodeOptions?>(options(false)), { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runCurrent()
        assertEquals(2, requests)
        val works = requireNotNull(model.views.value.works)
        assertEquals(listOf("r1", "r2", "r5", "r3"), works.listed.map { it.feedGuid })
        assertEquals(listOf("r6"), works.claims.map { it.feedGuid })
        assertEquals(listOf(LinkState.CONFIRMED, LinkState.ROLE_FROM_RELEASE, LinkState.ROLE_FROM_RELEASE,
            LinkState.CONFIRMED), works.listed.map { it.state })
        assertEquals(LinkState.CLAIM, works.claims.single().state)
        assertTrue((works.listed + works.claims).none { it.feedGuid == "r4" })
        model.close()
        runCurrent()
    }
}
