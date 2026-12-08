package org.rainbrook.rainbrook.search

import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class SearchListRunnerTest {
    private fun list() = SearchList("https://node.example", SearchListOptions(SearchPlanOptions(false, false, false), false))
    private val empty = """{"data":[],"pagination":{"has_more":false},"meta":{"api_version":"v1","node_pubkey":"node"}}""".toByteArray()

    @Test fun sendsEffectUrlsAndPublishesTheCaseRows() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val case = JSONObject(File(requireNotNull(System.getProperty("musicindex.searchCases"))).readText()).getJSONArray("cases").getJSONObject(0)
        val steps = case.getJSONArray("steps")
        val effects = steps.getJSONObject(0).getJSONArray("effects")
        val responses = (1 until steps.length()).associate { index ->
            val event = steps.getJSONObject(index).getJSONObject("event")
            event.getLong("request") to event.getJSONObject("body").toString().toByteArray()
        }
        val urls = mutableListOf<String>()
        val runner = SearchListRunner(list(), { url, _ ->
            urls.add(url)
            val request = (0 until effects.length()).first { effects.getJSONObject(it).getString("url") == url } + 1L
            HttpResult(200, responses.getValue(request))
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher)
        runner.send(SearchListEvent.Open("rain"))
        runCurrent()
        assertEquals((0 until effects.length()).map { effects.getJSONObject(it).getString("url") }, urls)
        val expected = steps.getJSONObject(steps.length() - 1).getJSONObject("view")
        runner.views.value.scopes.forEach { scope ->
            val rows = expected.optJSONObject(scope.scope.name.lowercase())?.optJSONArray("rows")
            assertEquals(if (rows == null) emptyList<String>() else (0 until rows.length()).map { rows.getString(it) }, scope.rows.map { it.id })
        }
        runner.close()
        runCurrent()
    }

    @Test fun pauseDefersOpenAndLoadUntilResume() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var calls = 0
        val runner = SearchListRunner(list(), { _, _ -> calls++; HttpResult(200, empty) },
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher)
        runner.send(SearchListEvent.AppPaused)
        runner.send(SearchListEvent.Open("rain"))
        runner.send(SearchListEvent.LoadMore(SearchListScope.TRACKS))
        runCurrent()
        assertEquals(0, calls)
        runner.send(SearchListEvent.AppResumed(0u))
        runCurrent()
        assertEquals(3, calls)
        runner.send(SearchListEvent.AppPaused)
        runner.send(SearchListEvent.Open("snow"))
        runCurrent()
        assertEquals(3, calls)
        runner.send(SearchListEvent.AppResumed(0u))
        runCurrent()
        assertEquals(6, calls)
        runner.close()
        runCurrent()
    }

    @Test fun pauseDefersAnAvailableNextPage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.searchCases"))).readText())
        val page = cases.getJSONArray("cases").getJSONObject(1).getJSONArray("steps")
            .getJSONObject(3).getJSONObject("event").getJSONObject("body").toString().toByteArray()
        var calls = 0
        val runner = SearchListRunner(list(), { url, _ ->
            calls++
            HttpResult(200, if (url.contains("type=feed") && calls <= 3) page else empty)
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher)
        runner.send(SearchListEvent.Open("rain"))
        runCurrent()
        assertEquals(3, calls)
        assertTrue(runner.views.value.scopes.first().canLoadMore)
        runner.send(SearchListEvent.AppPaused)
        runner.send(SearchListEvent.LoadMore(SearchListScope.RELEASES))
        runCurrent()
        assertEquals(3, calls)
        runner.send(SearchListEvent.AppResumed(0u))
        runCurrent()
        assertEquals(4, calls)
        runner.close()
        runCurrent()
    }

    @Test fun retryAfterUsesTheWakeTime() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var calls = 0
        val runner = SearchListRunner(list(), { url, _ ->
            calls++
            if (calls <= 3 && url.contains("type=feed")) HttpResult(429, empty, "5") else HttpResult(200, empty)
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher)
        runner.send(SearchListEvent.Open("rain"))
        runCurrent()
        assertEquals(3, calls)
        assertTrue(runner.views.value.scopes.first().state is SearchListScopeState.Paused)
        advanceTimeBy(4999)
        runCurrent()
        assertEquals(3, calls)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(4, calls)
        assertEquals(SearchListScopeState.Idle, runner.views.value.scopes.first().state)
        runner.close()
        runCurrent()
    }

    @Test fun ioFailureBecomesNetworkFailed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val runner = SearchListRunner(list(), { _, _ -> throw IOException("offline") },
            { 0 }, backgroundScope, dispatcher, dispatcher)
        runner.send(SearchListEvent.Open("rain"))
        runCurrent()
        assertTrue(runner.views.value.scopes.all { it.state is SearchListScopeState.Failed })
        runner.close()
        runCurrent()
    }

    @Test fun closedAbortsRequestsAndIgnoresALateResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val started = CountDownLatch(3)
        val aborted = CountDownLatch(3)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(3)
        val runner = SearchListRunner(list(), { _, abort ->
            abort.register { aborted.countDown(); release.countDown() }
            started.countDown()
            try { release.await(5, TimeUnit.SECONDS) } catch (_: InterruptedException) { }
            finished.countDown()
            HttpResult(200, empty)
        }, { 0 }, backgroundScope, dispatcher, Dispatchers.IO)
        try {
            runner.send(SearchListEvent.Open("rain"))
            runCurrent()
            assertTrue(started.await(5, TimeUnit.SECONDS))
            runner.send(SearchListEvent.Closed)
            runCurrent()
            assertTrue(aborted.await(5, TimeUnit.SECONDS))
            val closed = runner.views.value
            assertTrue(finished.await(5, TimeUnit.SECONDS))
            runner.send(SearchListEvent.Response(1u, 200u, null, empty, 0u))
            runCurrent()
            assertEquals(closed, runner.views.value)
            assertTrue(closed.scopes.all { it.rows.isEmpty() && it.state == SearchListScopeState.Idle })
        } finally {
            release.countDown()
            runner.close()
            runCurrent()
        }
    }
}
