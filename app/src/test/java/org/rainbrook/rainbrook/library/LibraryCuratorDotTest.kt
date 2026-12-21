package org.rainbrook.rainbrook.library

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.musicindex_ffi.LibraryCuratorData
import uniffi.musicindex_ffi.RowDotColor

class LibraryCuratorDotTest {
    @Test fun roleTokensGiveFilledDots() {
        assertEquals(RowDotColor.LABEL to false, curator("label").dot())
        assertEquals(RowDotColor.CURATOR to false, curator("curator").dot())
        assertEquals(RowDotColor.NEUTRAL to false, curator("neutral").dot())
    }

    @Test fun nullTokenGivesFeedRing() {
        assertEquals(RowDotColor.FEED to true, curator(null).dot())
    }

    @Test fun unknownTokenGivesFilledFeedDot() {
        assertEquals(RowDotColor.FEED to false, curator("unknown").dot())
    }

    @Test fun lowerCaseNameMatchesEachColor() {
        for (color in RowDotColor.entries) {
            val token = color.name.lowercase()
            assertEquals(token, color to false, curator(token).dot())
        }
    }

    private fun curator(role: String?) = LibraryCuratorData(
        roles = emptyList(),
        feedGuid = "curator-feed",
        title = "Curator",
        label = "Curator",
        role = role,
        count = null,
        countText = null,
        newestPlaylistAt = null,
    )
}
