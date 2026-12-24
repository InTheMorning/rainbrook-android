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

    private fun refused(row: FeedPageRow): FeedPageRow {
        val item = requireNotNull(row.item)
        return row.copy(item = item.copy(candidates =
            listOf(MediaCandidate(MediaCandidateKind.ENCLOSURE, "video/webm", listOf(item.audioUrl)))))
    }

    @Test fun queueUsesBindingOrderAndRejectsUnresolvedRows() {
        val second = row(7u, 1u)
        val first = row(8u, 0u)
        val unresolved = second.copy(id = 9u, item = null, queueIndex = null)
        val view = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Idle, null, null, null,
            listOf(second, unresolved, first), true)
        assertEquals(listOf(second.item, first.item), view.queue())
        val state = view.screenState(CoverSource.Index)
        assertEquals(PageQueue(view.queue(), 1, CoverSource.Index, null), state.queueFrom(first))
        assertNull(state.queueFrom(unresolved))
    }

    @Test fun eachPageQueueCarriesThePageTitle() {
        val header = FeedPageHeader(PageKind.RELEASE, "Release title", null, null, null, null, null, emptyList(),
            pageActions(PageKind.RELEASE, true, false, 0u, language = "en"))
        val second = row(7u, 1u)
        val view = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Idle, header, null, null, listOf(row(8u, 0u), second), true)
        val state = view.screenState(CoverSource.Index)
        assertEquals(PageQueue(view.queue(), 0, CoverSource.Index, "Release title"), state.queueFromStart())
        assertEquals(PageQueue(view.queue(), 1, CoverSource.Index, "Release title"), state.queueFrom(second))
    }

    @Test fun shuffleKeepsEachTrackAndThePageTitle() {
        val view = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Idle, null, null, null,
            (0uL until 10uL).map { row(it, it) }, true)
        val shuffled = requireNotNull(view.screenState(CoverSource.Index).shuffledQueue(7))
        assertEquals(view.queue().toSet(), shuffled.items.toSet())
        assertEquals(10, shuffled.items.size)
        assertEquals(0, shuffled.start)
        assertEquals(shuffled, view.screenState(CoverSource.Index).shuffledQueue(7))
    }

    @Test fun selectedStartFollowsThePlayableItems() {
        val supported = row(0u, 0u)
        val refused = refused(row(1u, 1u))
        val selected = row(2u, 2u)
        val view = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Idle, null, null, null,
            listOf(supported, refused, selected), true)
        val state = view.screenState(CoverSource.Index)
        val selectedQueue = requireNotNull(state.queueFrom(selected))
        assertEquals(listOf(supported.item, selected.item), selectedQueue.items)
        assertEquals(1, selectedQueue.start)
        val refusedQueue = requireNotNull(state.queueFrom(refused))
        assertEquals(listOf(supported.item, refused.item, selected.item), refusedQueue.items)
        assertEquals(refused.item, refusedQueue.items[refusedQueue.start])
        assertEquals(selectedQueue.items, state.queueFromStart()?.items)
        assertEquals(selectedQueue.items.toSet(), state.shuffledQueue(7)?.items?.toSet())
    }

    @Test fun aPageWithOnlyRefusedItemsKeepsThemForPlaylistsAndDownloads() {
        val refused = refused(row(0u, 0u))
        val header = FeedPageHeader(PageKind.RELEASE, "Release", null, null, null, null, null, emptyList(),
            pageActions(PageKind.RELEASE, true, false, 1u, language = "en"))
        val view = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Idle, header, null, null,
            listOf(refused), true)
        val state = view.screenState(CoverSource.Index)
        assertFalse(state.canPlay)
        assertNull(state.queueFromStart())
        assertNull(state.shuffledQueue(7))
        assertEquals(listOf(refused.item), state.queue())
        assertEquals(refused.item, state.queueFrom(refused)?.items?.single())
        val actions = requireNotNull(state.actions(PageDownloads(true, listOf(LibraryItemState.InLibrary)), "en"))
        assertEquals(PagePlay.NOT_AVAILABLE, actions.play)
        assertFalse(PageMenuItem.PLAY_NEXT in actions.menu)
        assertFalse(PageMenuItem.ADD_TO_QUEUE in actions.menu)
        assertTrue(PageMenuItem.ADD_TO_PLAYLIST in actions.menu)
        assertTrue(PageMenuItem.DOWNLOAD in actions.menu)
    }
}
