package org.rainbrook.rainbrook.page

import kotlinx.coroutines.ExperimentalCoroutinesApi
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
            options, filter, { false }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher)
        runCurrent()
        assertNull(model.supported.value)
        assertEquals(0, requests)
        options.value = options()
        runCurrent()
        assertEquals(false, model.supported.value)
        model.retry()
        filter.value = "-host:example.com"
        model.needRows(0)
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
            backgroundScope, dispatcher, dispatcher)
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
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher)
        val need = model.needRows(0)
        runCurrent()
        assertEquals(3, urls.size)
        assertTrue(model.views.value.state is ListState.Failed)
        assertNull(nextRecentPage(model.views.value, 0))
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
