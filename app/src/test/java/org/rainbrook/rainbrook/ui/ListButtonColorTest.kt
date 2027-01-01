package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.*

/**
 * ADR 0012 R-LOOK-8 item 1: the icon buttons of the lists and the pages have the accent color. On 2026-12-27 they had
 * the default content color of `IconButton`. The screens **Live**, **Library** and **Playback log** need a store, so
 * the review of their code replaces a test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ListButtonColorTest {
    @get:Rule val compose = createComposeRule()

    @Test fun lightTheme() = check(dark = false)

    @Test @Config(qualifiers = "+night") fun darkTheme() = check(dark = true)

    @Composable
    private fun Buttons() {
        val actions = trackRowActions(
            TrackRowInput(null, TrackRowPlace.LIST, LibraryItemState.NotInLibrary, false, true, false, true), "en")
        Surface {
            Column {
                Row {
                    LibraryTrackMenu("Song", actions, false, {})
                    ListMenuButton(libraryListMenu(LibraryList.RELEASES,
                        LibraryMenuState(ListSort.NEWEST, ListShow.ALL_RELEASES, ListLayout.ROWS, 2u, 2u, false), "en")) {}
                }
                LibrarySelectionBar("1 track", canDownload = true, canRemoveDownload = true, canRemove = true,
                    onDone = {}, onDownload = {}, onRemoveDownload = {}, onRemove = {}, canAdd = true)
                StationsHeader {}
                PageScaffold(title = null, cover = null, onBack = {}, menu = {}, header = {},
                    information = InformationSheet("Information", "Release", null, null, null)) {}
            }
        }
    }

    private fun check(dark: Boolean) {
        compose.setContent { RainbrookTheme { Buttons() } }
        compose.waitForIdle()
        val colors = mapOf("accent" to SuiteColors.value("accent", dark), "danger" to SuiteColors.value("danger", dark),
            "default" to if (dark) Color.White else Color.Black)
        val buttons = compose.onAllNodes(hasClickAction())
        val found = buttons.fetchSemanticsNodes().indices.associate { index ->
            val pixels = buttons[index].colors()
            buttons[index].name() to colors.filterValues { color -> pixels.any { it.near(color) } }.keys.joinToString()
        }
        assertEquals("ADR 0012 R-LOOK-8 item 1 and R-LOOK-2 item 3: the color of each icon button and of the Add Station button. " +
            "Use AccentIconButton in place of IconButton. Only the menu of a track row has the text color.",
            mapOf("More, Song" to "default", "List Options, now Newest, Rows" to "accent", "Done" to "accent", "Add to Library" to "accent",
                "Download" to "accent", "Remove Download" to "accent", "Remove from Library" to "danger",
                "Back" to "default", "Add Station" to "accent", "Information" to "accent", "More" to "accent").toSortedMap(), found.toSortedMap())
    }
}
