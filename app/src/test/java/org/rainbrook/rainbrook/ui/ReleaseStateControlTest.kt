package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.PagePlay

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReleaseStateControlTest {
    @get:Rule val compose = createComposeRule()

    private val states = listOf(LibraryItemState.NotInLibrary, LibraryItemState.InLibrary, LibraryItemState.Queued,
        LibraryItemState.Downloading(0.5), LibraryItemState.Partly(1u, 20u), LibraryItemState.Downloaded,
        LibraryItemState.Failed)

    /** musicindex ADR 0166 mechanical check 8, on the public and on the private release page. */
    @Test fun theActionRowHasOneHeightInEachState() {
        var state by mutableStateOf(states.first())
        var private by mutableStateOf(false)
        var scale by mutableStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                MaterialTheme {
                    Box(Modifier.testTag("row")) {
                        PageActionRow(PagePlay.AVAILABLE, null, {}, onShuffle = {}, right = {
                            if (private) ReleaseStateControl(state, enabled = true, onClick = {})
                            else ReleaseStatusIcon(state, 20u, emptyList())
                        })
                    }
                }
            }
        }
        for (large in listOf(1f, 2f)) for (page in listOf(false, true)) {
            scale = large
            private = page
            val heights = states.map {
                state = it
                compose.waitForIdle()
                compose.onNodeWithTag("row").fetchSemanticsNode().size.height
            }
            assertEquals("musicindex ADR 0166 R-PAGEHEADER-3 item 4: the action row has one height in each state. Keep " +
                "the count inside the button (scale $large, private $page).", List(states.size) { heights.first() }, heights)
        }
    }

    /** musicindex ADR 0126 R-LIBRARY-7 item 1: only an icon that stops the download has the square. */
    @Test fun theDownloadRingHasASquareOnlyWhenATapStopsTheDownload() {
        val downloading = LibraryItemState.Downloading(0.5)
        compose.setContent {
            MaterialTheme {
                Column {
                    Box(Modifier.background(Color.White).testTag("page")) { ReleaseStatusIcon(downloading, 3u, emptyList()) }
                    Box(Modifier.background(Color.White).testTag("list")) { LibraryStateIcon(downloading, {}) }
                }
            }
        }
        fun center(tag: String) = compose.onNodeWithTag(tag).captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2] }
        assertEquals(Color.White, center("page"))
        assertNotEquals(Color.White, center("list"))
    }
}
