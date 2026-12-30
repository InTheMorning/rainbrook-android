package org.rainbrook.rainbrook.page

import androidx.lifecycle.*
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import uniffi.musicindex_ffi.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.relay.HttpResult

@OptIn(ExperimentalCoroutinesApi::class)
class PageModelsTest {
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @Test fun twoPagesUseOneOptionsFlowWithoutOptionsRequests() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val options = MutableStateFlow<NodeOptions?>(nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray()))
        val cases = org.json.JSONObject(java.io.File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText())
            .getJSONArray("cases")
        val steps = (0 until cases.length()).map { cases.getJSONObject(it) }
            .single { it.getString("name") == "batch-release" }.getJSONArray("steps")
        val requests = mutableListOf<Pair<String, String?>>()
        val holder = PageModels({ url, body, _ ->
            requests.add(url to body)
            val response = steps.getJSONObject(if (body == null) 2 else 3).getJSONObject("event").getJSONObject("body")
            val guid = if (body == null) url.substringAfter("/feeds/").substringBefore("?")
                else org.json.JSONObject(body).getJSONArray("tracks").getJSONObject(0).getString("feed_guid")
            HttpResult(200, response.toString().replace("\"feed_guid\":\"f\"", "\"feed_guid\":\"$guid\"").toByteArray())
        }, options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val store = ViewModelStore()
        store.put("pages", holder)
        try {
            val release = holder.model(Page.Release("f", "Release"))
            val second = holder.model(Page.Release("g", "Second release"))
            runCurrent()
            assertTrue(release.views.value.canPlay)
            assertTrue(second.views.value.canPlay)
            assertEquals(4, requests.size)
            assertEquals(2, requests.count { it.second == null })
            assertEquals(2, requests.count { it.first.endsWith("/v1/track-batch?include=source_enclosures") && it.second != null })
            assertTrue(requests.none { it.first == nodeOptionsUrl(defaultNode()) })
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    /** musicindex ADR 0164 R-EXPLICIT-3 item 5: each open page shows its explicit tracks after a save. */
    @Test fun eachOpenPageUsesTheSavedItemsAfterALibraryChange() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val cases = org.json.JSONObject(java.io.File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText())
            .getJSONArray("cases")
        val steps = (0 until cases.length()).map { cases.getJSONObject(it) }
            .single { it.getString("name") == "Saving a release reads its hidden track and keeps its other track" }.getJSONArray("steps")
        val urls = mutableListOf<String>()
        var saved = SavedItems(emptyList(), emptyMap())
        val changes = MutableStateFlow(0)
        val holder = PageModels({ url, _, _ ->
            urls.add(url)
            val step = if (url.contains("/tracks/a")) 4 else if (url.contains("/tracks/b")) 2 else 1
            val guid = url.substringAfter("/feeds/").substringBefore("/").substringBefore("?")
            HttpResult(200, steps.getJSONObject(step).getJSONObject("event").getJSONObject("body").toString()
                .replace("\"feed_guid\":\"f\"", "\"feed_guid\":\"$guid\"").toByteArray())
        }, MutableStateFlow(nodeOptions(200u, "{}".toByteArray())), MutableStateFlow(""), { false },
            { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"),
            savedItems = { saved }, libraryChanges = changes)
        val store = ViewModelStore().apply { put("pages", holder) }
        try {
            val pages = listOf(holder.model(Page.Release("f", "Album")), holder.model(Page.Release("g", "Album")))
            runCurrent()
            assertEquals(listOf(1, 1), pages.map { it.views.value.rows.size })
            assertEquals(4, urls.size)

            saved = SavedItems(listOf("f", "g"), emptyMap())
            changes.value++
            runCurrent()
            pages.forEach { page ->
                assertEquals(listOf(PlayBlock.EXPLICIT_SETTING, null), page.views.value.rows.map { it.playBlock })
            }
            assertEquals(6, urls.size)
            assertTrue(urls.takeLast(2).all { it.contains("/tracks/a") })

            changes.value++
            runCurrent()
            assertEquals(6, urls.size)

            saved = SavedItems(listOf("g"), emptyMap())
            changes.value++
            runCurrent()
            assertEquals(listOf(1, 2), pages.map { it.views.value.rows.size })
            assertEquals(6, urls.size)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    /** musicindex ADR 0149 R-PODSEARCH-1 item 5: a show page and an episode page read the group podcast. */
    @Test fun podcastPagesReadThePodcastGroup() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val cases = org.json.JSONObject(java.io.File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText())
            .getJSONArray("cases")
        val steps = (0 until cases.length()).map { cases.getJSONObject(it) }
            .single { it.getString("name") == "episode-page-reads-the-podcast-group" }.getJSONArray("steps")
        val urls = mutableListOf<String>()
        val holder = PageModels({ url, _, _ ->
            urls.add(url)
            val step = if (url.contains("/tracks/")) 2 else 1
            HttpResult(200, steps.getJSONObject(step).getJSONObject("event").getJSONObject("body").toString().toByteArray())
        }, MutableStateFlow(nodeOptions(200u, "{}".toByteArray())), MutableStateFlow(""), { false },
            { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val store = ViewModelStore()
        store.put("pages", holder)
        try {
            val show = holder.model(Page.Podcast("s", null, "Show title"))
            runCurrent()
            assertTrue(urls.isNotEmpty())
            assertTrue(urls.toString(), urls.all { it.startsWith("${defaultNode()}/podcast/v1/feeds/s") })
            assertTrue(show.views.value.canPlay)
            urls.clear()
            val episode = holder.model(Page.Podcast("s", "e", "Episode one"))
            runCurrent()
            assertTrue(urls.toString(), urls.isNotEmpty() && urls.all { it.startsWith("${defaultNode()}/podcast/v1/feeds/s") })
            assertEquals(listOf("Episode one"), episode.views.value.rows.map { it.title })
            // The crate counts episodes on a page of the group podcast.
            assertEquals("1 episode, 10 min", episode.views.value.footer?.total)
            assertEquals("1 episode, 10 min", show.views.value.footer?.total)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun notificationRefreshesAnOpenPageWithoutALiveNowRow() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val cases = org.json.JSONObject(java.io.File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText())
            .getJSONArray("cases")
        val steps = (0 until cases.length()).map { cases.getJSONObject(it) }
            .single { it.getString("name") == "A live item gives a row with a stream." }.getJSONArray("steps")
        val liveResponse = (0 until steps.length()).firstNotNullOf {
            steps.getJSONObject(it).getJSONObject("event").optJSONObject("body")
        }.toString()
        val urls = mutableListOf<String>()
        val holder = PageModels({ url, _, _ ->
            urls.add(url)
            val response = org.json.JSONObject(liveResponse)
            if (url.contains("/feeds/plain?")) response.getJSONObject("data").apply {
                put("feed_guid", "plain")
                remove("live_items")
            }
            HttpResult(200, response.toString().toByteArray())
        }, MutableStateFlow(nodeOptions(200u, "{}".toByteArray())), MutableStateFlow(""), { false },
            { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("pages", holder) }
        try {
            val plainPage = Page.Release("plain", "Plain")
            val livePage = Page.Release("f", "Live")
            val plain = holder.model(plainPage)
            val live = holder.model(livePage)
            runCurrent()
            assertNotNull(plain.views.value.header)
            assertNull(plain.views.value.liveRow)
            assertEquals(StationRowState.LiveNow, live.views.value.liveRow?.state)
            urls.clear()
            holder.refreshForLiveNotification(plainPage)
            holder.refreshForLiveNotification(livePage)
            holder.refreshForLiveNotification(Page.Release("missing", "Missing"))
            runCurrent()
            assertEquals(1, urls.size)
            assertTrue(urls.single().contains("/feeds/plain?"))
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun holdsOpenPagesAndDefersNewBackgroundPages() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        val urls = mutableListOf<String>()
        val holder = PageModels({ url, _, _ -> urls.add(url); HttpResult(500, byteArrayOf()) },
            MutableStateFlow<NodeOptions?>(nodeOptions(200u, "{\"capabilities\":[\"track_batch\"]}".toByteArray())),
            MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val store = ViewModelStore()
        store.put("pages", holder)
        try {
            val page = Page.Release("release", "Title")
            val release = holder.model(page)
            assertSame(release, holder.model(page))
            runCurrent()
            assertTrue(urls.isEmpty())
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(1, urls.size)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            val playlist = Page.Playlist("playlist", "Playlist")
            holder.model(playlist)
            runCurrent()
            assertEquals(1, urls.size)
            holder.close(listOf(page))
            runCurrent()
            release.retry()
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(2, urls.size)
            assertTrue(urls.none { it == nodeOptionsUrl(defaultNode()) })
            assertNotSame(release, holder.model(page))
            runCurrent()
            assertEquals(3, urls.size)
        } finally {
            store.clear()
            runCurrent()
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(3, urls.size)
            Dispatchers.resetMain()
        }
    }

    @Test fun artistPagesKeepModelsPauseAndCloseBothCollectors() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        val options = MutableStateFlow<NodeOptions?>(null)
        val filter = MutableStateFlow("")
        val urls = mutableListOf<String>()
        val holder = PageModels({ url, _, _ -> urls.add(url); HttpResult(500, byteArrayOf()) },
            options, filter, { true }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val store = ViewModelStore()
        store.put("pages", holder)
        try {
            val page = Page.ArtistName("name:a", "A")
            val model = holder.artistName(page)
            assertSame(model, holder.artistName(page))
            options.value = nodeOptions(0u, byteArrayOf())
            runCurrent()
            assertTrue(urls.isEmpty())
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(1, urls.size)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            filter.value = "-host:example.com"
            runCurrent()
            assertEquals(1, urls.size)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(2, urls.size)
            holder.close(listOf(page))
            runCurrent()
            filter.value = ""
            model.retry()
            runCurrent()
            assertEquals(2, urls.size)
            options.value = null
            val waitingPage = Page.ArtistName("name:b", "B")
            val waiting = holder.artistName(waitingPage)
            runCurrent()
            assertNull(waiting.supported.value)
            holder.close(listOf(waitingPage))
            runCurrent()
            options.value = nodeOptions(0u, byteArrayOf())
            filter.value = "-host:second.example"
            runCurrent()
            assertEquals(2, urls.size)
            assertNull(waiting.supported.value)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun temporaryReadClosesAfterSuccessAndCancellation() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        val options = MutableStateFlow<NodeOptions?>(null)
        val requests = mutableListOf<String>()
        val holder = PageModels({ url, _, _ -> requests.add(url); HttpResult(404, byteArrayOf()) },
            options, MutableStateFlow(""), { false }, { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle, language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("pages", holder) }
        try {
            val cancelled = backgroundScope.launch { holder.readRelease("cancelled", MediumGroup.MUSIC) { it.state is ListState.Failed } }
            runCurrent()
            assertEquals(1, options.subscriptionCount.value)
            cancelled.cancel()
            runCurrent()
            assertEquals(0, options.subscriptionCount.value)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertTrue(requests.isEmpty())
            val result = backgroundScope.async { holder.readRelease("missing", MediumGroup.MUSIC) { it.state is ListState.Failed } }
            runCurrent()
            assertTrue(result.await().state is ListState.Failed)
            runCurrent()
            assertEquals(0, options.subscriptionCount.value)
            assertEquals(1, requests.size)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            options.value = nodeOptions(200u, "{}".toByteArray())
            runCurrent()
            assertEquals(1, requests.size)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

}
