package org.rainbrook.rainbrook.page

import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.FeedPageBinding
import org.rainbrook.rainbrook.search.ListRunner
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class FeedPageBindingTest {
    private val bodies = javaClass.getResourceAsStream("/feed-page-album-9658b5c.json")!!
        .bufferedReader().use { JSONObject(it.readText()) }

    private fun answer(url: String): HttpResult = HttpResult(200, bodies.getJSONObject(when {
        url.contains("/tracks/a") -> "2"
        url.contains("/tracks/b") -> "3"
        else -> "1"
    }).toString().toByteArray())

    @Test fun albumAndFundingLinksThroughRunner() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val urls = mutableListOf<String>()
        val runner = ListRunner(FeedPageBinding(FeedPage("https://node.example")), { url, _, _ ->
            urls.add(url)
            answer(url)
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runner.send(FeedPageEvent.Open(FeedPageKind.RELEASE, "f", null, MediumGroup.MUSIC))
        runCurrent()
        val view = runner.views.value
        assertEquals(3, urls.size)
        assertEquals(listOf("A", "B"), view.rows.map { it.title })
        assertTrue(view.canPlay)
        assertEquals("Album", view.header!!.title)
        assertEquals(3, view.header!!.fundingLinks.size)
        runner.close()
        runCurrent()
    }

    @Test fun failedFeedCanRetryAfterHttpOrNetworkFailure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        listOf(false, true).forEach { network ->
            var calls = 0
            val model = FeedPageModel(FeedPageKind.RELEASE, "f", { url, _, _ ->
                calls++
                if (calls <= if (network) 2 else 1) {
                    if (network) throw IOException("test network failure")
                    HttpResult(500, byteArrayOf())
                } else answer(url)
            }, MutableStateFlow<NodeOptions?>(null), { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
            runCurrent()
            assertTrue(model.views.value.state is ListState.Failed)
            val failedReads = if (network) 2 else 1
            assertEquals("musicindex ADR 0125 R-API-4 item 1", failedReads, calls)
            model.retry()
            runCurrent()
            assertEquals(failedReads + 3, calls)
            assertTrue(model.views.value.canPlay)
            model.close()
            runCurrent()
        }
    }

    @Test fun pausedModelDefersOpenAndCloseAbortsFurtherWork() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var calls = 0
        val model = FeedPageModel(FeedPageKind.PUBLIC_PLAYLIST, "f", { _, _, _ ->
            calls++
            HttpResult(500, byteArrayOf())
        }, MutableStateFlow<NodeOptions?>(null), { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, initiallyPaused = true, language = MutableStateFlow("en"))
        runCurrent()
        assertEquals(0, calls)
        model.resume()
        runCurrent()
        assertEquals(1, calls)
        model.close()
        runCurrent()
        assertEquals(ListState.Idle, model.views.value.state)
        model.retry()
        runCurrent()
        assertEquals(1, calls)
    }
}
