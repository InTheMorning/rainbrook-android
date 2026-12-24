package org.rainbrook.rainbrook.library

import androidx.lifecycle.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class PrivateFeedLibraryTest {
    @get:Rule val temporary = TemporaryFolder()
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private suspend fun TestScope.withLibrary(http: suspend (PrivateFeedRequest) -> PrivateFeedResponse,
        fixture: Boolean = false, block: suspend TestScope.(LibraryContent) -> Unit) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val files = LibraryFiles(temporary.root)
        if (fixture) files.saveLibrary(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes())
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val store = ViewModelStore()
        val library = LibraryContent(files, { _, _, _ -> error("No index request was expected.") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher,
            owner.lifecycle, MutableStateFlow(""), MutableStateFlow(null), privateHttp = http, language = MutableStateFlow("en"))
        store.put("library", library)
        try { runCurrent(); block(library) } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    @Test fun successfulAddBuildsAndSavesPrivateReleaseWithNewIdentifiers() = runTest {
        withLibrary({ request ->
            assertEquals("https://example.org/private.xml", request.url)
            assertTrue(request.headers.isEmpty())
            PrivateFeedResponse.Http(200u, "tag", "date", PRIVATE_FEED_XML.toByteArray())
        }) { library ->
            assertNull(library.addPrivateFeed("  https://example.org/private.xml  "))
            val release = library.views.value.releases.single()
            assertTrue(privateReleaseRow(release, "en").isPrivate)
            assertNotNull(privateReleaseRow(release, "en").mark)
            assertEquals("Example show", release.title)
            assertEquals("Episode one", release.tracks.single().title)
            assertNotEquals(release.feedGuid, release.tracks.single().trackGuid)
            assertTrue(privateTrackRow(release.tracks.single(), "en").isPrivate)
            LibraryModel().use { restored ->
                restored.update(LibraryEvent.Load(LibraryFiles(temporary.root).readLibrary(), null))
                assertEquals(release, restored.view("en").releases.single())
            }
        }
    }

    @Test fun failedAddKeepsLibraryEmpty() = runTest {
        withLibrary({ PrivateFeedResponse.NetworkFailed }) { library ->
            assertEquals(PrivateFeedFetchError.NETWORK, library.addPrivateFeed("https://example.org/private.xml"))
            assertTrue(library.views.value.releases.isEmpty())
        }
    }

    @Test fun canceledAddCannotApplyItsResult() = runTest {
        val answer = CompletableDeferred<PrivateFeedResponse>()
        withLibrary({ answer.await() }) { library ->
            val adding = launch { library.addPrivateFeed("https://example.org/private.xml") }
            runCurrent()
            adding.cancelAndJoin()
            answer.complete(PrivateFeedResponse.Http(200u, null, null, PRIVATE_FEED_XML.toByteArray()))
            runCurrent()
            assertTrue(library.views.value.privateFeeds.isEmpty())
        }
    }

    @Test fun refreshRunsOneLoopAndDropsResultAfterRemoval() = runTest {
        val answer = CompletableDeferred<PrivateFeedResponse>()
        var requests = 0
        withLibrary({ requests++; answer.await() }, fixture = true) { library ->
            val refreshing = launch { library.refreshPrivateFeeds() }
            runCurrent()
            library.refreshPrivateFeeds()
            assertEquals(1, requests)
            library.removeRelease(library.views.value.releases.single().feedGuid)
            runCurrent()
            answer.complete(PrivateFeedResponse.Http(200u, null, null, PRIVATE_FEED_XML.toByteArray()))
            refreshing.join()
            assertTrue(library.views.value.privateFeeds.isEmpty())
            assertTrue(library.views.value.releases.isEmpty())
        }
    }

    @Test fun refreshAppliesNewTracksAndValidators() = runTest {
        withLibrary({ PrivateFeedResponse.Http(200u, "fresh-tag", null, PRIVATE_FEED_XML.toByteArray()) }, fixture = true) { library ->
            val key = library.views.value.releases.single().feedGuid
            library.refreshPrivateFeeds()
            assertEquals(key, library.views.value.releases.single().feedGuid)
            assertEquals("Episode one", library.views.value.releases.single().tracks.single().title)
            assertEquals("fresh-tag", library.views.value.privateFeeds.single().source.etag)
        }
    }
}
