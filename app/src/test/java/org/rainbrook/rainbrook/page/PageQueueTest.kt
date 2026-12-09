package org.rainbrook.rainbrook.page

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class PageQueueTest {
    private fun row(id: ULong, index: ULong?): FeedPageRow {
        val item = FeedPageItem("feed", "track$id", "Title$id", null, null, "https://audio.example/$id", 10)
        return FeedPageRow(id, item.title, false, null, false, 10, null, false, item, index)
    }

    @Test fun queueUsesBindingIndicesAndRejectsUnplayableRows() {
        val second = row(7u, 1u)
        val first = row(8u, 0u)
        val unresolved = second.copy(id = 9u, item = null, queueIndex = null)
        val noIndex = second.copy(id = 10u, queueIndex = null)
        val view = FeedPageView(FeedPageKind.RELEASE, ListState.Idle, null, null,
            listOf(second, unresolved, first), true)
        assertEquals(listOf(first.item, second.item), view.queue())
        assertEquals(PageQueue(view.queue(), 1), view.queueFrom(second))
        assertNull(view.queueFrom(unresolved))
        assertNull(view.queueFrom(noIndex))
        assertEquals(view.queueFrom(second), view.screenState().queueFrom(second))
    }
}
