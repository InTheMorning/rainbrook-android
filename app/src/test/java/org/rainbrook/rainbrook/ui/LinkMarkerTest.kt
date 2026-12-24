package org.rainbrook.rainbrook.ui

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class LinkMarkerTest {
    @Test fun eachStateUsesLibMarkerAndWords() {
        for (state in LinkState.entries) {
            val expected = linkStateView(state, "en")
            val marker = linkMarkerPresentation(state, false, false, "en")
            assertEquals(expected.marker, marker.marker)
            assertEquals(expected.helpText, marker.helpText)
            assertEquals(expected.label, marker.label)
            assertEquals(if (state == LinkState.CONFIRMED || state == LinkState.NAME) null else linkRowText(state, "", "en"), marker.word)
            assertNull(linkMarkerPresentation(state, true, true, "en").word)
        }
        assertEquals(LinkMarker.NONE, linkMarkerPresentation(LinkState.NAME, false, false, "en").marker)
    }

    @Test fun absentStateKeepsDotAndRing() {
        assertEquals(LinkMarker.FILLED, linkMarkerPresentation(null, false, false, "en").marker)
        assertEquals(LinkMarker.HOLLOW, linkMarkerPresentation(null, true, false, "en").marker)
        assertEquals(LinkMarker.NONE, linkMarkerPresentation(null, null, false, "en").marker)
        assertNull(linkMarkerPresentation(null, true, false, "en").helpText)
    }

    @Test fun subtitleShowsOnlyUnconfirmedStateWords() {
        for (state in listOf(null) + LinkState.entries) {
            val subtitle = PageSubtitle("Artist", false, state, null)
            assertEquals(when (state) {
                LinkState.CLAIM, LinkState.ROLE_FROM_RELEASE -> linkRowText(state, "", "en")
                else -> null
            }, creditStateLabel(subtitle.state, "en"))
        }
        assertEquals("role from the release", creditStateLabel(LinkState.ROLE_FROM_RELEASE, "en"))
    }
}
