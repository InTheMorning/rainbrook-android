package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.LibraryTrack
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.TrackRowInput
import uniffi.musicindex_ffi.TrackRowPlace
import uniffi.musicindex_ffi.trackRowActions

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryTrackTileTest {
    @get:Rule val compose = createComposeRule()

    @Test fun trackTileShowsTextWithoutVisibleControls() {
        show()

        compose.onNodeWithContentDescription("More, First Track", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("library-state-frame", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("library-state-symbol", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Artist · 1:05", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Artist, 1 minute 5 seconds").assertExists()
        compose.onNodeWithText("Track").assertDoesNotExist()
        compose.onNodeWithText("Release").assertDoesNotExist()
        compose.onNodeWithText("1:05").assertDoesNotExist()
    }

    @Test fun trackWithNoArtistShowsUnknownArtist() {
        show(track.copy(artist = "", durationSeconds = null))

        compose.onNodeWithText("Unknown artist").assertExists()
        compose.onNodeWithText("Track").assertDoesNotExist()
        compose.onNodeWithText("Release").assertDoesNotExist()
    }

    @Test fun privateTrackUsesThePrivateMarkAsTheLockDescription() {
        show(track.copy(
            feedGuid = "private:00000000-0000-0000-0000-000000000003",
            source = """{"privateFeed":{}}""",
        ))

        compose.onNodeWithContentDescription("Private", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Private", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Artist · 1:05", useUnmergedTree = true).assertExists()
    }

    // Musicindex ADR 0164 R-EXPLICIT-5 item 1: a tile has the mark of its row.
    @Test fun anExplicitTrackTileHasTheMarkAfterItsTitle() {
        show(track.copy(isExplicit = true))

        compose.onNodeWithText("First Track, Explicit", useUnmergedTree = true).assertExists()
    }

    @Test fun aTrackTileWithNoFlagHasNoMark() {
        show()

        compose.onNodeWithText("First Track", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("First Track, Explicit", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun aTapOpensTheTrackAndALongPressOpensTheTrackMenu() {
        var clicks = 0
        show { clicks++ }

        tile().performClick()
        assertEquals(1, clicks)
        tile().performTouchInput { longClick() }

        menuLabels().forEach { compose.onNodeWithText(it).assertExists() }
        assertEquals(1, clicks)
    }

    @Test fun customActionsHaveTheTrackMenuLabels() {
        show()

        assertEquals(menuLabels(), tile().fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label })
    }

    @Test fun selectionDisablesTheTrackMenu() {
        show(selecting = true)

        val config = tile().fetchSemanticsNode().config
        assertNull(config.getOrNull(SemanticsActions.OnLongClick))
        assertNull(config.getOrNull(SemanticsActions.CustomActions))
        tile().performTouchInput { longClick() }
        menuLabels().forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }

    private fun show(row: LibraryTrack = track, selecting: Boolean = false, onClick: () -> Unit = {}) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalSelecting provides selecting) {
                    LibraryTileRow(listOf({ LibraryTrackTile(row, onClick) }))
                }
            }
        }
    }

    private fun tile() = compose.onNodeWithTag("library-tile")

    private fun menuLabels() = trackRowActions(
        TrackRowInput(null, TrackRowPlace.LIST, LibraryItemState.NotInLibrary, false, true, false, true), "en"
    ).menu.map { it.label }

    private val track = LibraryTrack(
        group = MediumGroup.MUSIC,
        feedGuid = "00000000-0000-0000-0000-000000000001",
        trackGuid = "00000000-0000-0000-0000-000000000002",
        title = "First Track",
        artist = "Artist",
        artistInputs = null,
        releaseTitle = "Release",
        typeWord = "Album",
        releaseKind = null,
        trackCount = null,
        source = null,
        medium = "music",
        podcastGuid = null,
        valueBlocks = null,
        releaseDate = 1_700_000_000,
        artworkUrl = null,
        durationSeconds = 65,
        audioUrl = "https://example.com/track.mp3",
        candidates = emptyList(),
        match = null,
        itemGuid = null,
        channelValueBlocks = null,
        pubDate = null,
        isExplicit = false,
        versions = emptyList(),
    )
}
