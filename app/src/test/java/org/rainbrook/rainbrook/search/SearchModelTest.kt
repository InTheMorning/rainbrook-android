package org.rainbrook.rainbrook.search

import androidx.lifecycle.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.SearchListScopeState

@OptIn(ExperimentalCoroutinesApi::class)
class SearchModelTest {
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    @Test fun typingSubmitAndClearFollowTheOpenLifecycle() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val urls = mutableListOf<String>()
        val store = ViewModelStore()
        val model = SearchModel({ url, _ -> urls.add(url); HttpResult(200, """{"data":[],"pagination":{"has_more":false}}""".toByteArray()) },
            { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle)
        store.put("search", model)
        try {
            model.onText("")
            runCurrent()
            assertEquals(0, urls.size)
            model.onText("rain")
            runCurrent()
            advanceTimeBy(499)
            assertEquals(0, urls.size)
            assertTrue(model.typingDelay.value)
            model.onText("snow")
            advanceTimeBy(499)
            assertEquals(0, urls.size)
            advanceTimeBy(1)
            runCurrent()
            assertEquals(3, urls.size)
            assertTrue(urls.all { it.contains("q=snow") })
            assertEquals("snow", model.openedText.value)
            assertFalse(model.typingDelay.value)
            model.onText(" snow ")
            advanceTimeBy(500)
            runCurrent()
            assertEquals(3, urls.size)
            model.submit("rain")
            runCurrent()
            assertEquals(6, urls.size)
            model.onText("")
            runCurrent()
            assertNull(model.openedText.value)
            assertTrue(model.views.value.scopes.all { it.rows.isEmpty() && it.state == SearchListScopeState.Idle })
            model.onText("")
            runCurrent()
            assertEquals(6, urls.size)
            model.onText("pending")
            model.onText("")
            advanceTimeBy(500)
            runCurrent()
            assertEquals(6, urls.size)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun processLifecyclePausesAndResumesRequests() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        var calls = 0
        val store = ViewModelStore()
        val model = SearchModel({ _, _ -> calls++; HttpResult(200, """{"data":[],"pagination":{"has_more":false}}""".toByteArray()) },
            { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle)
        store.put("search", model)
        try {
            model.submit("rain")
            runCurrent()
            assertEquals(0, calls)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(3, calls)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            model.submit("snow")
            runCurrent()
            assertEquals(3, calls)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(6, calls)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
