package org.rainbrook.rainbrook.search

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.boost.EpisodePlaySongs
import org.rainbrook.rainbrook.boost.episodeBatch
import org.rainbrook.rainbrook.boost.episodeOptions
import org.rainbrook.rainbrook.boost.episodeValue
import org.rainbrook.rainbrook.page.ArtistNamePageModel
import org.rainbrook.rainbrook.page.FeedPageModel
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.*

private const val RULE = "musicindex ADR 0125 R-API-4"
private const val BASE = "https://node.example"
private val LANGUAGE = MutableStateFlow("en")
private val EMPTY_OPTIONS = HttpResult(200, """{"capabilities":[]}""".toByteArray())

@OptIn(ExperimentalCoroutinesApi::class)
class NodeOptionsModelTest {
    private fun TestScope.model(http: ListHttp): NodeOptionsModel {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return NodeOptionsModel(BASE, http, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, LANGUAGE)
    }

    @Test fun twoTransportErrorsGiveTransportFailure() = runTest {
        var requests = 0
        val model = model { _, _, _ -> requests++; throw IOException("Offline") }
        model.open()
        runCurrent()
        assertEquals(RULE, 2, requests)
        assertEquals(RULE, ReadFailure.TRANSPORT, (model.views.value.state as? NodeOptionsState.Failed)?.failure)
        assertNull(RULE, model.options.value)
    }

    @Test fun aKnownStatusGivesAnswerFailureAndOnlyOpenRepeatsTheRead() = runTest {
        var requests = 0
        val model = model { _, _, _ -> if (++requests == 1) HttpResult(500, byteArrayOf()) else EMPTY_OPTIONS }
        model.open()
        runCurrent()
        assertEquals(RULE, 1, requests)
        assertEquals(RULE, ReadFailure.ANSWER, (model.views.value.state as? NodeOptionsState.Failed)?.failure)
        model.resume()
        runCurrent()
        assertEquals(RULE, 1, requests)
        model.open()
        runCurrent()
        assertEquals(RULE, 2, requests)
        assertEquals(RULE, NodeOptionsState.Known, model.views.value.state)
    }

    @Test fun pauseDefersTheTransportRepeatUntilResume() = runTest {
        var requests = 0
        lateinit var model: NodeOptionsModel
        model = model { _, _, _ ->
            if (++requests == 1) {
                model.pause()
                throw IOException("Offline")
            }
            EMPTY_OPTIONS
        }
        model.open()
        runCurrent()
        assertEquals(RULE, 1, requests)
        assertEquals(RULE, NodeOptionsState.Loading, model.views.value.state)
        model.resume()
        runCurrent()
        assertEquals(RULE, 2, requests)
        assertEquals(RULE, NodeOptionsState.Known, model.views.value.state)
    }

    @Test fun aLateAnswerCannotChangeTheNewNode() = runTest {
        val bases = MutableStateFlow(BASE)
        val started = CountDownLatch(1)
        val canceled = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val owner = NodeOptionsOwner(BASE, bases, backgroundScope) { base ->
            NodeOptionsModel(base, { url, _, abort ->
                if (url.startsWith(BASE)) {
                    abort.register { canceled.countDown() }
                    started.countDown()
                    try {
                        release.await(5, TimeUnit.SECONDS)
                    } catch (_: InterruptedException) {
                        release.await(5, TimeUnit.SECONDS)
                    } finally {
                        finished.countDown()
                    }
                    episodeOptions()
                } else EMPTY_OPTIONS
            }, { testScheduler.currentTime }, backgroundScope, dispatcher,
                if (base == BASE) Dispatchers.IO else dispatcher, LANGUAGE)
        }
        try {
            val old = owner.model.value
            runCurrent()
            assertTrue(RULE, started.await(5, TimeUnit.SECONDS))
            bases.value = "https://other.example"
            runCurrent()
            assertTrue(RULE, canceled.await(5, TimeUnit.SECONDS))
            val new = owner.model.value
            assertEquals(RULE, bases.value, new.base)
            assertEquals(RULE, NodeOptionsState.Known, new.views.value.state)
            release.countDown()
            assertTrue(RULE, finished.await(5, TimeUnit.SECONDS))
            runCurrent()
            assertEquals(RULE, NodeOptionsState.Loading, old.views.value.state)
            assertEquals(RULE, false, new.options.value?.trackBatch)
        } finally {
            release.countDown()
            owner.model.value.close()
        }
    }

    @Test fun anOptionsErrorDoesNotMeanArtistNewestIsUnsupported() = runTest {
        var requests = 0
        val dispatcher = StandardTestDispatcher(testScheduler)
        val options = model { _, _, _ -> if (++requests == 1) HttpResult(500, byteArrayOf()) else EMPTY_OPTIONS }
        val page = ArtistNamePageModel("artist", { _, _, _ -> error(RULE) }, options.options, MutableStateFlow(""),
            NodeOptions::artistNewest, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher,
            index = BASE, language = LANGUAGE, nodeOptions = options)
        try {
            options.open()
            runCurrent()
            assertNull(RULE, page.supported.value)
            assertTrue(RULE, page.optionsView?.value?.state is NodeOptionsState.Failed)
            page.retry()
            runCurrent()
            assertEquals(RULE, false, page.supported.value)
        } finally {
            page.close()
        }
    }

    @Test fun searchFeedPageAndEpisodeShareOneOptionsRead() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val lifecycleOwner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
        lifecycleOwner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val requests = mutableListOf<String>()
        var good = false
        val http: ListHttp = { url, _, _ ->
            requests += url
            when {
                url == nodeOptionsUrl(BASE) -> if (good) episodeOptions() else HttpResult(500, byteArrayOf())
                url.contains("track-batch") -> episodeBatch()
                else -> HttpResult(200, """{"data":[],"pagination":{"has_more":false}}""".toByteArray())
            }
        }
        val owner = NodeOptionsOwner(BASE, MutableStateFlow(BASE), backgroundScope) { base ->
            NodeOptionsModel(base, http, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, LANGUAGE)
        }
        owner.resume()
        val options = owner.model.value
        val search = SearchModel(http, { testScheduler.currentTime }, dispatcher, dispatcher, lifecycleOwner.lifecycle,
            base = BASE, language = LANGUAGE, optionsModel = options)
        store.put("search", search)
        val page = FeedPageModel(FeedPageEvent.Open(FeedPageKind.RELEASE, "F", null, MediumGroup.MUSIC),
            http, options.options, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, index = BASE, language = LANGUAGE)
        val songs = requireNotNull(EpisodePlaySongs.create<Unit>(BASE, episodeValue(), "play", backgroundScope,
            dispatcher, LANGUAGE, http, dispatcher, { testScheduler.currentTime }, owner.viewsFor(BASE), owner.processStarted))
        try {
            search.submit("rain")
            songs.start {}
            runCurrent()
            assertEquals(RULE, 1, requests.count { it == nodeOptionsUrl(BASE) })
            assertEquals(RULE, ReadFailure.ANSWER, (search.optionsView.value.state as? NodeOptionsState.Failed)?.failure)
            assertTrue(RULE, requests.none { it.contains("/search?") || it.contains("/feeds/recent") })
            assertTrue(RULE, requests.any { it.contains("/feeds/F") })
            good = true
            search.retryOptions()
            runCurrent()
            assertEquals(RULE, 2, requests.count { it == nodeOptionsUrl(BASE) })
            assertTrue(RULE, requests.any { it.contains("/search?") && it.contains("q=rain") })
        } finally {
            options.close()
            songs.close()
            page.close()
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
