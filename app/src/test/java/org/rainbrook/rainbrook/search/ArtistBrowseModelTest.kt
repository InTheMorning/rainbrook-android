package org.rainbrook.rainbrook.search

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class ArtistBrowseModelTest {
    @Test fun openWaitsForOptionsAndEachJumpNumberIsTakenOnce() = runTest {
        val urls = mutableListOf<String>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val model = ArtistBrowseModel("https://node.example", { url, _, _ ->
            urls.add(url)
            HttpResult(200, """{"data":[],"pagination":{"has_more":false}}""".toByteArray())
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"),
            list = PhoneList.BROWSE_ARTISTS)
        try {
            model.open()
            runCurrent()
            assertNull(model.views.value)
            assertTrue(urls.isEmpty())
            model.configure(nodeOptions(0u, byteArrayOf()))
            runCurrent()
            assertEquals(1, urls.size)
            model.open()
            model.configure(nodeOptions(0u, byteArrayOf()))
            runCurrent()
            assertEquals(1, urls.size)
            assertTrue(model.takeJump(ArtistBrowseJump(1u, "a")))
            assertFalse(model.takeJump(ArtistBrowseJump(1u, "a")))
            assertTrue(model.takeJump(ArtistBrowseJump(2u, "b")))
            assertFalse(model.takeJump(ArtistBrowseJump(1u, "a")))
        } finally { model.close(); runCurrent() }
    }
}
