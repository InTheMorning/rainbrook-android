package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.library.LibraryItem
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.LibraryArtistKind
import uniffi.musicindex_ffi.LibraryArtistRow
import uniffi.musicindex_ffi.LinkState
import uniffi.musicindex_ffi.RowDotColor

/** Musicindex ADR 0032 R-DOT-1 item 5: a type word follows the dot, or the heading of the list gives the type. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TypeDotTest {
    @get:Rule val compose = createComposeRule()

    private fun dots(content: @Composable () -> Unit): (Int) -> Unit {
        compose.setContent { MaterialTheme { Column { content() } } }
        return { count ->
            compose.waitForIdle()
            compose.onAllNodes(hasTestTag("type-dot"), useUnmergedTree = true).assertCountEquals(count)
        }
    }

    @Test fun aReleaseTileShowsItsDotOnlyWithAWord() {
        var word by mutableStateOf<String?>("Album")
        val expect = dots {
            LibraryTile("Title", "Ada", null, RowDotColor.FEED, false, word, {}, item = LibraryItem.Release("a"))
        }
        expect(1)
        word = null
        expect(0)
        word = ""
        expect(0)
    }

    @Test fun aReleaseRowShowsItsDotOnlyWithAWord() {
        var word by mutableStateOf<String?>("Album")
        // A large text uses the second layout of the row.
        var scale by mutableStateOf(1f)
        val expect = dots {
            CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                EntityRow("Title", "Ada", false, null, RowDotColor.FEED to false, word, null) {}
            }
        }
        for (size in listOf(1f, 2f)) {
            scale = size
            word = "Album"
            expect(1)
            word = null
            expect(0)
            word = ""
            expect(0)
        }
    }

    @Test fun anArtistTileOfTheArtistsListKeepsItsDotWithNoWord() {
        var hollow by mutableStateOf(false)
        val expect = dots { LibraryArtistTile(artist(hollow), EntityCoverArt.Placeholder) {} }
        expect(1)
        hollow = true
        expect(1)
    }

    @Test fun aRowKeepsItsDotWhenTheHeadingOrTheSubtitleGivesTheType() {
        val expect = dots {
            EntityRow("Ada", null, false, null, RowDotColor.ARTIST to true, null, null,
                linkState = LinkState.CONFIRMED, typeFromHeading = true) {}
            EntityRow("Ada", "Artist · 2 releases", false, null, RowDotColor.ARTIST to false, null, null,
                linkState = LinkState.CONFIRMED, hasStateWord = true) {}
        }
        expect(2)
    }

    private fun artist(hollow: Boolean) = LibraryArtistRow(id = "name:ada", title = "Ada", artworkUrl = null,
        kind = LibraryArtistKind.NAMES, route = null, sortDate = null, feedGuids = emptyList(), releaseIds = emptyList(),
        singleTrackIds = emptyList(), isExplicit = false, typeWord = null, hollow = hollow, linkState = LinkState.CONFIRMED)
}
