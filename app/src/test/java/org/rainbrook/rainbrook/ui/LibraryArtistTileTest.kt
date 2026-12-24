package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.LibraryArtistKind
import uniffi.musicindex_ffi.LibraryArtistRow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryArtistTileTest {
    @get:Rule val compose = createComposeRule()

    // Musicindex ADR 0164 R-EXPLICIT-5 item 1: a tile has the mark of its row.
    @Test fun anExplicitArtistTileHasTheMarkAfterItsTitle() {
        show(isExplicit = true)

        compose.onNodeWithText("Artist, Explicit", useUnmergedTree = true).assertExists()
    }

    @Test fun anArtistTileWithNoFlagHasNoMark() {
        show(isExplicit = false)

        compose.onNodeWithText("Artist", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Artist, Explicit", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun aTapOpensTheArtist() {
        var clicks = 0
        show(isExplicit = false) { clicks++ }

        compose.onNodeWithTag("library-tile").performClick()
        assertEquals(1, clicks)
    }

    private fun show(isExplicit: Boolean, onClick: () -> Unit = {}) {
        val row = LibraryArtistRow(id = "name:artist", title = "Artist", artworkUrl = null, kind = LibraryArtistKind.NAMES,
            route = null, sortDate = null, feedGuids = emptyList(), releaseIds = emptyList(),
            singleTrackIds = emptyList(), isExplicit = isExplicit)
        compose.setContent {
            MaterialTheme { LibraryTileRow(listOf({ LibraryArtistTile(row, EntityCoverArt.Placeholder, onClick) })) }
        }
    }
}
