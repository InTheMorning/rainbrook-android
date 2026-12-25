package org.rainbrook.rainbrook.page

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.search.ListRunner
import org.rainbrook.rainbrook.search.TrackInformationBinding
import uniffi.musicindex_ffi.ListState
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.TrackInformation
import uniffi.musicindex_ffi.TrackInformationEvent

@OptIn(ExperimentalCoroutinesApi::class)
class TrackInformationModelTest {
    @Test fun bindingSendsNoRequestBeforeOpen() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var requests = 0
        val runner = ListRunner(TrackInformationBinding(TrackInformation("https://node.example")),
            { _, _, _ ->
                requests++
                HttpResult(500, byteArrayOf())
            },
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, MutableStateFlow("en"))
        runCurrent()
        assertEquals(0, requests)
        runner.close()
        runCurrent()
    }

    @Test fun pausedOpenWaitsAndRetryRepeatsTheRequest() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val urls = mutableListOf<String>()
        val open = TrackInformationEvent.Open("feed", "track", MediumGroup.PODCAST)
        val model = TrackInformationModel(open, { url, _, _ ->
            urls.add(url)
            HttpResult(500, byteArrayOf())
        }, MutableStateFlow(null), { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher,
            initiallyPaused = true, index = "https://node.example", language = MutableStateFlow("en"))

        runCurrent()
        assertTrue(urls.isEmpty())
        model.resume()
        runCurrent()
        val first = urls.single()
        assertTrue(model.views.value.state is ListState.Failed)
        assertEquals("Try Again", model.views.value.retryText)

        model.retry()
        runCurrent()
        assertEquals(listOf(first, first), urls)
        model.close()
        model.retry()
        runCurrent()
        assertEquals(2, urls.size)
    }
}
