package org.rainbrook.rainbrook.page

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class PageScreenStateTest {
    @Test fun copiesBindingTextAndFallbacksWithoutPageRules() {
        val subtitle = PageSubtitle("An unusual fallback", true,
            SearchListRowTarget.Curator("curator", "Source name"))
        val header = FeedPageHeader(PageKind.RELEASE, "Bound title", "Unexpected type", subtitle,
            "https://image.example", listOf(RelaySupportLink("https://support.example", "Support", "Support")),
            listOf(PageAction.LIBRARY, PageAction.SUPPORT_LINKS, PageAction.PLAY))
        val rows = listOf(FeedPageRow(9u, "Bound row", true, "An unusual artist fallback", true, 89,
            "https://image.example/row", false, null, null))
        val view = FeedPageView(FeedPageKind.RELEASE, ListState.Failed("Bound failure"), header, null, rows, false)
        val screen = view.screenState()
        assertEquals(header, screen.header)
        assertEquals(subtitle, screen.header!!.subtitle)
        assertEquals("Unexpected type", screen.header.typeWord)
        assertEquals(rows, screen.rows)
        assertTrue(screen.rows.first().titleIsFallback)
        assertTrue(screen.rows.first().artistIsFallback)
        assertEquals("An unusual artist fallback", screen.rows.first().artist)
        assertEquals(view.state, screen.state)
        assertEquals(view.canPlay, screen.canPlay)
        assertEquals(listOf(PageAction.LIBRARY, PageAction.SUPPORT_LINKS, PageAction.PLAY), screen.actions)
    }
}
