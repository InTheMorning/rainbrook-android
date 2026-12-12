package org.rainbrook.rainbrook.ui

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class LinkMarkerTest {
    @Test fun eachStateUsesLibMarkerAndWords() {
        for (state in LinkState.entries) {
            val expected = linkStateView(state)
            val marker = linkMarkerPresentation(state, false, false)
            assertEquals(expected.marker, marker.marker)
            assertEquals(expected.helpText, marker.helpText)
            assertEquals(expected.label, marker.label)
            assertEquals(if (state == LinkState.CONFIRMED || state == LinkState.NAME) null else linkRowText(state, ""), marker.word)
            assertNull(linkMarkerPresentation(state, true, true).word)
        }
        assertEquals(LinkMarker.NONE, linkMarkerPresentation(LinkState.NAME, false, false).marker)
    }

    @Test fun absentStateKeepsDotAndRing() {
        assertEquals(LinkMarker.FILLED, linkMarkerPresentation(null, false, false).marker)
        assertEquals(LinkMarker.HOLLOW, linkMarkerPresentation(null, true, false).marker)
        assertEquals(LinkMarker.NONE, linkMarkerPresentation(null, null, false).marker)
        assertNull(linkMarkerPresentation(null, true, false).helpText)
    }

    @Test fun subtitleShowsOnlyUnconfirmedStateWords() {
        for (state in listOf(null) + LinkState.entries) {
            val subtitle = PageSubtitle("Artist", false, state, null)
            assertEquals(when (state) {
                LinkState.CLAIM, LinkState.ROLE_FROM_RELEASE -> linkRowText(state, "")
                else -> null
            }, creditStateLabel(subtitle.state))
        }
        assertEquals("role from the release", creditStateLabel(LinkState.ROLE_FROM_RELEASE))
    }
}
