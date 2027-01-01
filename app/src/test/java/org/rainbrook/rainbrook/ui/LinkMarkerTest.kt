package org.rainbrook.rainbrook.ui

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class LinkMarkerTest {
    @Test fun aRowDotKeepsItsFillAndTheLinkHelpText() {
        for (state in listOf(null) + LinkState.entries) {
            for (hollow in listOf(false, true)) {
                val presentation = RowLineDot(RowDotColor.ARTIST, hollow).presentation(state, "en")
                assertEquals(if (hollow) LinkMarker.HOLLOW else LinkMarker.FILLED, presentation.marker)
                assertEquals(state?.let { linkStateView(it, "en").helpText }, presentation.helpText)
            }
        }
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
