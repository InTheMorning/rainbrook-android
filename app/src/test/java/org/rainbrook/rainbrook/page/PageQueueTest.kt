package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.CoverSource
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class PageQueueTest {
    private fun row(id: ULong, index: ULong?): FeedPageRow {
        val item = FeedPageItem(MediumGroup.MUSIC, "feed", "track$id", "Title$id", null, null, "https://audio.example/$id", emptyList(), 10)
        return FeedPageRow(id, item.title, false, null, false, 10, null, false, item, index)
    }

    @Test fun queueUsesBindingIndicesAndRejectsUnplayableRows() {
        val second = row(7u, 1u)
        val first = row(8u, 0u)
        val unresolved = second.copy(id = 9u, item = null, queueIndex = null)
        val noIndex = second.copy(id = 10u, queueIndex = null)
        val view = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Idle, null, null, null,
            listOf(second, unresolved, first), true)
        assertEquals(listOf(first.item, second.item), view.queue())
        assertEquals(PageQueue(view.queue(), 1, CoverSource.Index, null), view.queueFrom(second, CoverSource.Index))
        assertNull(view.queueFrom(unresolved, CoverSource.Index))
        assertNull(view.queueFrom(noIndex, CoverSource.Index))
        assertEquals(view.queueFrom(second, CoverSource.Index), view.screenState(CoverSource.Index).queueFrom(second))
    }

    @Test fun eachPageQueueCarriesThePageTitle() {
        val header = FeedPageHeader(PageKind.RELEASE, "Release title", null, null, null, null, null, emptyList(),
            pageActions(PageKind.RELEASE, true, false, 0u))
        val second = row(7u, 1u)
        val view = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Idle, header, null, null, listOf(row(8u, 0u), second), true)
        val state = view.screenState(CoverSource.Index)
        assertEquals(PageQueue(view.queue(), 0, CoverSource.Index, "Release title"), state.queueFromStart())
        assertEquals(PageQueue(view.queue(), 1, CoverSource.Index, "Release title"), state.queueFrom(second))
    }

    @Test fun shuffleKeepsEachTrackAndThePageTitle() {
        val view = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Idle, null, null, null,
            (0uL until 10uL).map { row(it, it) }, true)
        val shuffled = view.screenState(CoverSource.Index).shuffledQueue(7)
        assertEquals(view.queue().toSet(), shuffled.items.toSet())
        assertEquals(10, shuffled.items.size)
        assertEquals(0, shuffled.start)
        assertEquals(shuffled, view.screenState(CoverSource.Index).shuffledQueue(7))
    }
}
