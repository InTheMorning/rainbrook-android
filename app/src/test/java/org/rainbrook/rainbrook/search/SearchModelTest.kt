package org.rainbrook.rainbrook.search

import androidx.lifecycle.*
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class SearchModelTest {
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private val empty = """{"data":[],"pagination":{"has_more":false}}""".toByteArray()
    private val base = "https://api.musicindex.org"

    private fun TestScope.withModel(
        started: Boolean = true,
        library: () -> List<SearchLibraryItem> = { emptyList() },
        savedFilter: StateFlow<String> = MutableStateFlow(""),
        get: (String) -> HttpResult = { HttpResult(200, empty) },
        check: TestScope.(SearchModel, Owner) -> Unit,
    ) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(if (started) Lifecycle.Event.ON_START else Lifecycle.Event.ON_CREATE)
        val store = ViewModelStore()
        val model = SearchModel({ url, _ -> get(url) }, { testScheduler.currentTime }, dispatcher, dispatcher,
            owner.lifecycle, library, savedFilter)
        store.put("search", model)
        try { check(model, owner) } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun libraryMatchesKeepSourceOrderAndClearWithTheQuery() = runTest {
        val rows = listOf(
            SearchLibraryItem("release:second", "Snow", "Beyoncé", ""),
            SearchLibraryItem("track:other", "Rain", "Other Artist", "Storm"),
            SearchLibraryItem("releaseTrack:first:one", "Wind", "Beyoncé", "First"),
        )
        withModel(library = { rows }) { model, _ ->
            assertTrue(model.libraryRows.value.isEmpty())
            model.onText("  artist:Beyonce  ")
            assertEquals(listOf(rows[0], rows[2]), model.libraryRows.value)
            model.onText("")
            assertTrue(model.libraryRows.value.isEmpty())
            model.submit("Beyonce")
            assertEquals(listOf(rows[0], rows[2]), model.libraryRows.value)
            model.onText("   ")
            assertTrue(model.libraryRows.value.isEmpty())
        }
    }

    @Test fun absentLibrarySourceHasNoMatches() = runTest {
        withModel { model, _ ->
            model.onText("artist:Beyonce")
            assertTrue(model.libraryRows.value.isEmpty())
        }
    }

    @Test fun typingSubmitAndClearFollowTheOpenLifecycle() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { urls.add(it); HttpResult(200, empty) }) { model, _ ->
            model.onText("")
            runCurrent()
            assertEquals(2, urls.size)
            assertEquals(nodeOptionsUrl(base), urls.first())
            model.onText("rain")
            advanceTimeBy(499)
            runCurrent()
            assertEquals(2, urls.size)
            assertTrue(model.typingDelay.value)
            model.onText("snow")
            advanceTimeBy(499)
            assertEquals(2, urls.size)
            advanceTimeBy(1)
            runCurrent()
            assertEquals(5, urls.size)
            assertTrue(urls.drop(2).all { it.contains("q=snow") })
            assertEquals("snow", model.openedText.value)
            assertFalse(model.typingDelay.value)
            model.onText(" snow ")
            advanceTimeBy(500)
            runCurrent()
            assertEquals(5, urls.size)
            model.submit("rain")
            runCurrent()
            assertEquals(8, urls.size)
            model.onText("")
            runCurrent()
            assertNull(model.openedText.value)
            assertTrue(model.views.value.scopes.all { it.rows.isEmpty() && it.state == ListState.Idle })
            model.onText("pending")
            model.onText("")
            advanceTimeBy(500)
            runCurrent()
            assertEquals(8, urls.size)
        }
    }

    @Test fun processLifecyclePausesAllListsAndRecentOpensOnlyOnce() = runTest {
        val urls = mutableListOf<String>()
        withModel(started = false, get = { urls.add(it); HttpResult(200, empty) }) { model, owner ->
            model.submit("rain")
            model.onText("artist:ab")
            advanceTimeBy(500)
            runCurrent()
            assertEquals(listOf(nodeOptionsUrl(base)), urls)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/feeds/recent") })
            assertEquals(1, urls.count { it.contains("/artist-names") })
            val count = urls.size
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            model.submit("snow")
            runCurrent()
            assertEquals(count, urls.size)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(count + 3, urls.size)
            assertEquals(1, urls.count { it.contains("/feeds/recent") })
        }
    }

    @Test fun nodeOptionsSetTheSearchPlan() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { url ->
            urls.add(url)
            HttpResult(200, if (url == nodeOptionsUrl(base)) """{"capabilities":["search_medium"]}""".toByteArray() else empty)
        }) { model, _ ->
            assertNull(model.options.value)
            model.submit("content:music")
            runCurrent()
            assertEquals(nodeOptionsUrl(base), urls.first())
            assertTrue(model.options.value!!.list.plan.searchMedium)
            assertTrue(urls.any { it.contains("/search?") })
        }
    }

    @Test fun savedFilterAppliesBeforeSearchAndReopensAllListsWhenCleared() = runTest {
        val urls = mutableListOf<String>()
        val saved = MutableStateFlow("-host:wavlake.com")
        val capabilities = """{"search_filters":{"feed":["not_host"],"track":["not_host"],"publisher":["not_host"]}}""".toByteArray()
        withModel(savedFilter = saved, get = { url ->
            urls.add(url)
            HttpResult(200, if (url == nodeOptionsUrl(base)) capabilities else empty)
        }) { model, _ ->
            model.submit("rain")
            runCurrent()
            val searches = urls.filter { it.contains("/search?") }
            assertEquals(3, searches.size)
            assertTrue(searches.all { it.contains("not_host=wavlake.com") })
            assertEquals(1, urls.count { it.contains("/feeds/recent") })
            assertTrue(model.recent.value.filter is FilterState.Partial)
            assertTrue(model.views.value.all.filter == FilterState.Full)
            model.onText("artist:ab")
            advanceTimeBy(500)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/artist-names") })
            assertTrue(model.names.value.filter is FilterState.Partial)
            val count = urls.size
            saved.value = ""
            runCurrent()
            val reopened = urls.drop(count)
            assertEquals(3, reopened.count { it.contains("/search?") })
            assertEquals(1, reopened.count { it.contains("/feeds/recent") })
            assertEquals(1, reopened.count { it.contains("/artist-names") })
            assertTrue(reopened.none { it.contains("not_host") })
            assertEquals(FilterState.Off, model.recent.value.filter)
            assertEquals(FilterState.Off, model.names.value.filter)
            assertEquals(FilterState.Off, model.views.value.all.filter)
            val clearedCount = urls.size
            saved.value = ""
            runCurrent()
            assertEquals(clearedCount, urls.size)
        }
    }

    @Test fun failedNodeOptionsKeepTheDefaultAndSearchOpens() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { url ->
            urls.add(url)
            if (url == nodeOptionsUrl(base)) throw IOException("offline")
            HttpResult(200, empty)
        }) { model, _ ->
            model.submit("rain")
            runCurrent()
            assertEquals(nodeOptions(0u, ByteArray(0)), model.options.value)
            assertEquals(3, urls.count { it.contains("/search?") })
        }
    }

    @Test fun queuedOpensKeepTheirOrderUntilOptionsArrive() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        var first = true
        var held: Runnable? = null
        val io = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
                if (first) {
                    first = false
                    held = block
                } else dispatcher.dispatch(context, block)
            }
        }
        val urls = mutableListOf<String>()
        val store = ViewModelStore()
        val model = SearchModel({ url, _ -> urls.add(url); HttpResult(200, empty) },
            { testScheduler.currentTime }, dispatcher, io, owner.lifecycle)
        store.put("search", model)
        try {
            runCurrent()
            assertNotNull(held)
            model.onText("rain")
            advanceTimeBy(500)
            runCurrent()
            model.submit("snow")
            runCurrent()
            assertNull(model.options.value)
            assertTrue(urls.isEmpty())
            dispatcher.dispatch(kotlin.coroutines.EmptyCoroutineContext, held!!)
            runCurrent()
            assertEquals(nodeOptionsUrl(base), urls.first())
            val searches = urls.filter { it.contains("/search?") }
            assertEquals(6, searches.size)
            assertTrue(searches.take(3).all { it.contains("q=rain") })
            assertTrue(searches.drop(3).all { it.contains("q=snow") })
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun fieldEditsUseTheCursorAndAnInvalidChoiceChangesNothing() = runTest {
        withModel { model, _ ->
            runCurrent()
            model.onText("rain ar kind:album", 7)
            val row = model.fields.value.rows.first { it is SearchFieldListRow.Field && it.field.token == "artist:" }
            val edit = model.applyRow(SearchFieldChoice.Row(row))!!
            assertEquals("rain artist: kind:album", edit.text)
            assertEquals(12u, edit.cursor)
            assertEquals(fieldListRows(edit.text, 12u, SearchLibrary.ABSENT, model.options.value!!.list.plan), model.fields.value)
            model.onText("\"rain storm\"", 5)
            val before = model.fields.value
            assertNull(before.edit)
            assertNull(model.applyRow(SearchFieldChoice.Name("No range")))
            assertEquals("\"rain storm\"", model.text.value)
            assertEquals(before, model.fields.value)
        }
    }

    @Test fun namesWaitForTheLastChangeAndCloseOutsideArtist() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { urls.add(it); HttpResult(200, empty) }) { model, _ ->
            runCurrent()
            model.onText("artist:a")
            advanceTimeBy(499)
            runCurrent()
            assertFalse(urls.any { it.contains("/artist-names") })
            model.onText("artist:ab")
            advanceTimeBy(499)
            runCurrent()
            assertFalse(urls.any { it.contains("/artist-names") })
            advanceTimeBy(1)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/artist-names") })
            assertEquals("ab", model.namesPrefix.value)
            // A selection or composition change gives the same text and cursor. The names list stays open.
            model.onText("artist:ab", 9)
            advanceTimeBy(600)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/artist-names") })
            assertEquals("ab", model.namesPrefix.value)
            model.onText("release:ab")
            runCurrent()
            assertNull(model.namesPrefix.value)
            assertEquals(ListState.Idle, model.names.value.state)
        }
    }
}
