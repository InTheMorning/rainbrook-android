package org.rainbrook.rainbrook.page

import androidx.lifecycle.*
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

    @Test fun holdsOpenPagesAndDefersNewBackgroundPages() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        val urls = mutableListOf<String>()
        val holder = PageModels({ url, _ -> urls.add(url); HttpResult(500, byteArrayOf()) },
            { testScheduler.currentTime }, dispatcher, dispatcher, owner.lifecycle)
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
}
