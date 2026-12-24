package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.CoverSource
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class PageScreenStateTest {
    @Test fun pendingRowsShowLoadingOnlyBeforeFailure() {
        val row = FeedPageRow(0u, "Track", false, null, false, null, null, true, null, null)
        val loading = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Loading, null, null, null, listOf(row), false).screenState(CoverSource.Index)
        assertTrue(loading.showsLoading(row))
        assertFalse(loading.copy(state = ListState.Failed("Failed")).showsLoading(row))
        assertFalse(loading.showsLoading(row.copy(pending = false)))
    }

    @Test fun releaseAddFollowsTheBindingAndNotPlay() {
        val item = FeedPageItem(MediumGroup.MUSIC, "feed", "one", "One", null, null, "https://audio.example/one.mp3", emptyList(), null)
        val loaded = FeedPageRow(0u, "One", false, null, false, null, null, false, item, 0u)
        val partial = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Idle, null, null, null, listOf(loaded), true)
        for (state in listOf(ListState.Loading, ListState.Paused(1uL), ListState.Failed("Failed"), ListState.Idle)) {
            val screen = partial.copy(state = state).screenState(CoverSource.Index)
            assertTrue(screen.canPlay)
            assertFalse(state.toString(), screen.canAddRelease)
        }
        assertTrue(partial.copy(canAddRelease = true).screenState(CoverSource.Index).canAddRelease)
    }

    @Test fun trackAddIsNotAvailableOnAFailedPage() {
        val view = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Loading, null, null, null, emptyList(), false)
        assertTrue(view.screenState(CoverSource.Index).canAddTrack)
        assertTrue(view.copy(state = ListState.Paused(1uL)).screenState(CoverSource.Index).canAddTrack)
        assertTrue(view.copy(state = ListState.Idle).screenState(CoverSource.Index).canAddTrack)
        assertFalse(view.copy(state = ListState.Failed("Failed")).screenState(CoverSource.Index).canAddTrack)
    }

    @Test fun copiesBindingTextAndFallbacksWithoutPageRules() {
        val subtitle = PageSubtitle("An unusual fallback", true,
            link = SearchListRowTarget.Curator("curator", "Source name"))
        val header = FeedPageHeader(PageKind.RELEASE, "Bound title", "Unexpected type", null, null, subtitle,
            "https://image.example", listOf(RelaySupportLink("https://support.example", "Support", "Support")),
            pageActions(PageKind.RELEASE, false, true, 0u, language = "en"))
        val rows = listOf(FeedPageRow(9u, "Bound row", true, "An unusual artist fallback", true, 89,
            "https://image.example/row", false, null, null))
        val view = FeedPageView(MediumGroup.MUSIC, FeedPageKind.RELEASE, ListState.Failed("Bound failure"), header, null, null, rows, false)
        val screen = view.screenState(CoverSource.Index)
        assertEquals(header, screen.header)
        assertEquals(subtitle, screen.header!!.subtitle)
        assertEquals("Unexpected type", screen.header.typeWord)
        assertEquals(rows, screen.rows)
        assertTrue(screen.rows.first().titleIsFallback)
        assertTrue(screen.rows.first().artistIsFallback)
        assertEquals("An unusual artist fallback", screen.rows.first().artist)
        assertEquals(view.state, screen.state)
        assertEquals(view.canPlay, screen.canPlay)
        // musicindex ADR 0142 R-PAGEHEADER-1 item 3: the app shows only the items of ⋯ that it has.
        assertEquals(listOf(PageMenuItem.FOLLOW, PageMenuItem.AUTO_BOOST, PageMenuItem.SUPPORT_LINKS), screen.menu)
    }
}
