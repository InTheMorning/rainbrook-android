package org.rainbrook.rainbrook.page

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class ArtistNamePageModelTest {
    private fun options() = nodeOptions(200u, """{"list_filters":{"feeds/recent":{"feed":["not_host"]}}}""".toByteArray())
    private fun page(more: Boolean, cursor: String = "") = """{
        "meta":{"api_version":"v1","node_pubkey":"node"},"data":[],
        "pagination":{"has_more":$more,"cursor":"$cursor"}}
        """.toByteArray()

    @Test fun waitsForOptionsAndUnsupportedNeverRequests() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val options = MutableStateFlow<NodeOptions?>(null)
        val filter = MutableStateFlow("")
        var requests = 0
        val model = ArtistNamePageModel("name:a", { _, _, _ -> requests++; HttpResult(500, byteArrayOf()) },
            options, filter, { false }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runCurrent()
        assertNull(model.supported.value)
        assertEquals(0, requests)
        options.value = options()
        runCurrent()
        assertEquals(false, model.supported.value)
        model.retry()
        filter.value = "-host:example.com"
        model.needRows(null)
        runCurrent()
        assertEquals(0, requests)
        model.close()
        runCurrent()
    }

    @Test fun firstRequestUsesArtistMediumAndFilterAndOnlyNewTextReopens() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val urls = mutableListOf<String>()
        val filter = MutableStateFlow("-host:example.com")
        val model = ArtistNamePageModel("name:a", { url, _, _ -> urls.add(url); HttpResult(200, page(false)) },
            MutableStateFlow<NodeOptions?>(options()), filter, { true }, { testScheduler.currentTime },
            backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runCurrent()
        assertEquals(true, model.supported.value)
        assertEquals(1, urls.size)
        assertTrue(urls.single().contains("/v1/feeds/recent?"))
        assertTrue(urls.single().contains("artist_key=name%3Aa"))
        assertTrue(urls.single().contains("medium=music"))
        assertTrue(urls.single().contains("not_host=example.com"))
        filter.value = "-host:second.example"
        runCurrent()
        assertEquals(2, urls.size)
        assertTrue(urls.last().contains("not_host=second.example"))
        filter.value = filter.value
        runCurrent()
        assertEquals(2, urls.size)
        model.close()
        runCurrent()
        filter.value = ""
        model.retry()
        runCurrent()
        assertEquals(2, urls.size)
    }

    private fun rows(more: Boolean, cursor: String, vararg guids: String) = """{
        "meta":{"api_version":"v1","node_pubkey":"node"},
        "data":[${guids.joinToString(",") { """{"feed_guid":"$it","title":"Release $it","feed_url":"https://feed.example/$it","copy_count":0,
            "created_at":0,"updated_at":0,"explicit":false}""" }}],
        "pagination":{"has_more":$more,"cursor":"$cursor"}}
        """.toByteArray()

    // Play and Shuffle of the artist page use each release, not only the loaded rows (ADR 0142 Open Point 2).
    @Test fun allRowsLoadsEachPageOfTheList() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val urls = mutableListOf<String>()
        val model = ArtistNamePageModel("name:a", { url, _, _ ->
            urls.add(url)
            when (urls.size) {
                1 -> HttpResult(200, rows(true, "one", "a", "b"))
                2 -> HttpResult(200, rows(true, "two", "c"))
                else -> HttpResult(200, rows(false, "", "d"))
            }
        }, MutableStateFlow<NodeOptions?>(options()), MutableStateFlow(""), { true },
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runCurrent()
        assertEquals(1, urls.size)
        assertEquals(listOf("a", "b"), model.views.value.rows.map { it.feedGuid })
        val all = backgroundScope.async(dispatcher) { model.allRows() }
        runCurrent()
        assertTrue(all.isCompleted)
        assertEquals(listOf("a", "b", "c", "d"), all.await().map { it.feedGuid })
        assertEquals(3, urls.size)
        assertTrue(urls[1].contains("cursor=one"))
        assertTrue(urls[2].contains("cursor=two"))
        model.close()
        runCurrent()
    }

    @Test fun visibleEmptyEndContinuesUntilFailureAndRetryRepeatsFailedPage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val urls = mutableListOf<String>()
        val model = ArtistNamePageModel("name:a", { url, _, _ ->
            urls.add(url)
            when (urls.size) {
                1 -> HttpResult(200, page(true, "one"))
                2 -> HttpResult(200, page(true, "two"))
                3 -> HttpResult(500, byteArrayOf())
                else -> HttpResult(200, page(false))
            }
        }, MutableStateFlow<NodeOptions?>(options()), MutableStateFlow(""), { true },
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        val need = model.needRows(null)
        runCurrent()
        assertEquals(3, urls.size)
        assertTrue(model.views.value.state is ListState.Failed)
        model.retry()
        runCurrent()
        assertEquals(4, urls.size)
        assertEquals(urls[2], urls[3])
        assertEquals(ListState.Idle, model.views.value.state)
        assertFalse(model.views.value.canLoadMore)
        model.releaseRows(need)
        model.close()
        runCurrent()
    }
}
