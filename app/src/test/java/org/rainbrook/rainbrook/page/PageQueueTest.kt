package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.navigation.contextPage
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class PageQueueTest {
    private fun row(id: ULong, index: ULong?): FeedPageRow {
        val item = FeedPageItem(group = MediumGroup.MUSIC, feedGuid = "feed", trackGuid = "track$id", title = "Title$id",
            artist = null, imageUrl = null, audioUrl = "https://audio.example/$id", candidates = emptyList(), durationSecs = 10,
            isExplicit = false, versions = emptyList())
        return FeedPageRow(playBlock = null, feedGuid = null, trackGuid = null, id = id, title = item.title, titleIsFallback = false, artist = null, artistIsFallback = false,
            durationSecs = 10, imageUrl = null, pending = false, item = item, queueIndex = index, isExplicit = item.isExplicit)
    }

    private fun refused(row: FeedPageRow): FeedPageRow {
        val item = requireNotNull(row.item)
        return row.copy(item = item.copy(candidates =
            listOf(MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = "video/webm", sources = listOf(item.audioUrl),
                title = null, bitrate = null, height = null, lang = null, codecs = null, rel = null))))
    }

    @Test fun playingThePageClearsQueueAndUndoKeepsTheNewContext() = PlaybackQueue().use { queue ->
        val queued = listOf(queueItem(row(1u, 0u).item!!, "one"), queueItem(row(2u, 1u).item!!, "two"))
        queue.update(QueueEvent.AddToQueue(queued))
        val tracks = listOf(row(3u, 0u).item!!, row(4u, 1u).item!!)
        val contextPage = Page.Release("feed", "Release").contextPage("Release")
        val page = PageQueue(tracks, 0, CoverSource.Index, "Release", PageQueueAction.PLAY, contextPage)
        val context = tracks.map { queueItem(it, it.trackGuid) }

        val removed = queue.update(page.startContext(context)) as QueueResult.Removed
        assertTrue(queue.view().upNext.isEmpty())
        assertEquals(queued, removed.items.map { it.item })
        assertEquals(context.first(), queue.view().current)

        queue.update(QueueEvent.RestoreUpNext(removed.items))
        assertEquals(queued, queue.view().upNext)
        assertEquals(context.first(), queue.view().current)
        assertEquals(context, queue.view().context)
        assertEquals(0u, queue.view().contextPosition)
        assertEquals("Release", queue.view().contextTitle)
        assertEquals(QueuePage.Target(SearchListRowTarget.Release("feed", "Release")), queue.view().contextPage)
    }

    @Test fun theSinglesQueueKeepsTheAllSinglesTarget() = PlaybackQueue().use { queue ->
        val track = row(1u, 0u).item!!
        val target = QueuePage.Target(SearchListRowTarget.Search("Artist"))
        val page = PageQueue(listOf(track), 0, CoverSource.Index, "Artist", PageQueueAction.PLAY, target)
        queue.update(page.startContext(listOf(queueItem(track, "single"))))
        assertEquals(target, queue.view().contextPage)
    }

    @Test fun aRowTapKeepsQueue() = PlaybackQueue().use { queue ->
        val queued = queueItem(row(1u, 0u).item!!, "queued")
        queue.update(QueueEvent.AddToQueue(listOf(queued)))
        val tracks = listOf(row(2u, 0u).item!!, row(3u, 1u).item!!)
        val page = PageQueue(tracks, 1, CoverSource.Index, "Release")
        val context = tracks.map { queueItem(it, it.trackGuid) }

        assertEquals(QueueResult.None, queue.update(page.startContext(context)))
        assertEquals(listOf(queued), queue.view().upNext)
        assertEquals(context[1], queue.view().current)
    }

    @Test fun queueUsesBindingOrderAndRejectsUnresolvedRows() {
        val second = row(7u, 1u)
        val first = row(8u, 0u)
        val unresolved = second.copy(id = 9u, item = null, queueIndex = null)
        val view = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Idle, header = null, footer = null, release = null,
            rows = listOf(second, unresolved, first), canPlay = true, isWithheld = false, explicitNote = null, hiddenCount = 0u, explicitUnknown = false)
        assertEquals(listOf(second.item, first.item), view.queue())
        val state = view.screenState(CoverSource.Index)
        assertEquals(PageQueue(view.queue(), 1, CoverSource.Index, null), state.queueFrom(first))
        assertNull(state.queueFrom(unresolved))
    }

    @Test fun eachPageQueueCarriesThePageTitle() {
        val header = FeedPageHeader(information = null, kind = PageKind.RELEASE, title = "Release title", typeWord = null, metadataLine = null,
            description = null, subtitle = null, imageUrl = null, fundingLinks = emptyList(),
            actions = pageActions(kind = PageKind.RELEASE, group = MediumGroup.MUSIC, canPlay = true, hasFunding = false, hasInformation = false, trackCount = 0u, completeTracks = true,
                downloads = null, library = null, language = "en", privateFeed = false), isExplicit = false)
        val second = row(7u, 1u)
        val view = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Idle, header = header,
            footer = null, release = null, rows = listOf(row(8u, 0u), second), canPlay = true, isWithheld = false,
            explicitNote = null, hiddenCount = 0u, explicitUnknown = false)
        val state = view.screenState(CoverSource.Index)
        assertEquals(PageQueue(view.queue(), 0, CoverSource.Index, "Release title"), state.queueFromStart())
        assertEquals(PageQueue(view.queue(), 1, CoverSource.Index, "Release title"), state.queueFrom(second))
    }

    @Test fun shuffleKeepsEachTrackAndThePageTitle() {
        val view = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Idle, header = null, footer = null, release = null,
            rows = (0uL until 10uL).map { row(it, it) }, canPlay = true, isWithheld = false, explicitNote = null, hiddenCount = 0u, explicitUnknown = false)
        val shuffled = requireNotNull(view.screenState(CoverSource.Index).shuffledQueue(7))
        assertEquals(view.queue().toSet(), shuffled.items.toSet())
        assertEquals(10, shuffled.items.size)
        assertEquals(0, shuffled.start)
        assertEquals(PageQueueAction.PLAY, shuffled.action)
        assertEquals(shuffled, view.screenState(CoverSource.Index).shuffledQueue(7))
    }

    @Test fun selectedStartFollowsThePlayableItems() {
        val supported = row(0u, 0u)
        val refused = refused(row(1u, 1u))
        val selected = row(2u, 2u)
        val view = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Idle, header = null, footer = null, release = null,
            rows = listOf(supported, refused, selected), canPlay = true, isWithheld = false, explicitNote = null, hiddenCount = 0u, explicitUnknown = false)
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
        val header = FeedPageHeader(information = null, kind = PageKind.RELEASE, title = "Release", typeWord = null, metadataLine = null,
            description = null, subtitle = null, imageUrl = null, fundingLinks = emptyList(),
            actions = pageActions(kind = PageKind.RELEASE, group = MediumGroup.MUSIC, canPlay = true, hasFunding = false, hasInformation = false, trackCount = 1u, completeTracks = true,
                downloads = null, library = null, language = "en", privateFeed = false), isExplicit = false)
        val view = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Idle, header = header, footer = null, release = null,
            rows = listOf(refused), canPlay = true, isWithheld = false, explicitNote = null, hiddenCount = 0u, explicitUnknown = false)
        val state = view.screenState(CoverSource.Index)
        assertFalse(state.canPlay)
        assertNull(state.queueFromStart())
        assertNull(state.shuffledQueue(7))
        assertEquals(listOf(refused.item), state.queue())
        assertEquals(refused.item, state.queueFrom(refused)?.items?.single())
        val actions = requireNotNull(state.actions(PageDownloads(true, listOf(PageTrackDownload(LibraryItemState.InLibrary, null))), "en"))
        assertEquals(PagePlay.NOT_AVAILABLE, actions.play)
        assertFalse(PageMenuItem.PLAY_NEXT in actions.menu)
        assertFalse(PageMenuItem.ADD_TO_QUEUE in actions.menu)
        assertTrue(PageMenuItem.ADD_TO_PLAYLIST in actions.menu)
        assertTrue(PageMenuItem.DOWNLOAD in actions.menu)
    }
}
