package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReleaseStateControlTest {
    @get:Rule val compose = createComposeRule()

    private val states = listOf(LibraryItemState.NotInLibrary, LibraryItemState.InLibrary, LibraryItemState.Queued,
        LibraryItemState.Downloading(0.5), LibraryItemState.Partly(1u, 20u), LibraryItemState.Downloaded,
        LibraryItemState.Failed)

    private fun facts(state: LibraryItemState, inLibrary: Boolean = true, canAdd: Boolean = true,
        reason: String? = null, count: UInt = 20u) =
        PageButtonState.Release(state, PageLibrary(inLibrary, canAdd), reason, count)

    @Test fun aTapUsesTheBindingActionAndHintForEachState() {
        var input by mutableStateOf(facts(states.first()))
        val taps = mutableListOf<PageButtonAction>()
        compose.setContent {
            MaterialTheme {
                ReleaseStateControl(input, { taps += PageButtonAction.ADD_TO_LIBRARY },
                    { taps += PageButtonAction.REMOVE_FROM_LIBRARY }, { taps += PageButtonAction.REMOVE_DOWNLOADS })
            }
        }
        for (member in listOf(true, false)) for (state in states) for (count in listOf(1u, 20u)) {
            input = facts(state, inLibrary = member, canAdd = !member, count = count)
            val expected = pageButton(input, "en")
            val button = compose.onNodeWithTag("release-state-button")
            button.assertContentDescriptionEquals(libraryItemWord(state, "en"))
                .assert(SemanticsMatcher("Click label is ${expected.hint}") {
                    it.config[SemanticsActions.OnClick].label == expected.hint
                })
            val previousSize = taps.size
            if (expected.action == PageButtonAction.NOT_AVAILABLE) {
                button.assertIsNotEnabled().performTouchInput { click() }
                assertEquals(previousSize, taps.size)
            } else {
                button.performClick()
                assertEquals(listOf(expected.action), taps.drop(previousSize))
            }
        }
    }

    /** musicindex ADR 0166 R-PAGEHEADER-3 item 4. */
    @Test fun theActionRowHasOneHeightInEachState() {
        var state by mutableStateOf(states.first())
        var scale by mutableStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                MaterialTheme {
                    Box(Modifier.testTag("row")) {
                        PageActionRow(PagePlay.AVAILABLE, null, {}, onShuffle = {}, right = {
                            ReleaseStateControl(facts(state), {}, {}, {})
                        })
                    }
                }
            }
        }
        for (large in listOf(1f, 2f)) {
            scale = large
            val heights = states.map {
                state = it
                compose.waitForIdle()
                compose.onNodeWithTag("row").fetchSemanticsNode().size.height
            }
            assertEquals("musicindex ADR 0166 R-PAGEHEADER-3 item 4: the action row has one height in each state. Keep " +
                "the count inside the button (scale $large).", List(states.size) { heights.first() }, heights)
        }
    }

    @Test
    @Config(qualifiers = "en-rUS-notnight")
    fun releaseButtonGlyphsInLightAppearance() = checkGlyphs()

    @Test
    @Config(qualifiers = "en-rUS-night")
    fun releaseButtonGlyphsInDarkAppearance() = checkGlyphs()

    private fun checkGlyphs() {
        compose.setContent {
            RainbrookTheme {
                Column {
                    Box(Modifier.testTag("saved")) {
                        ReleaseStateControl(facts(LibraryItemState.InLibrary), {}, {}, {})
                    }
                    FilledTonalIconButton({}, Modifier.size(48.dp).testTag("library-sign")) {
                        Icon(painterResource(R.drawable.library_music_fill1), null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Box(Modifier.testTag("active")) {
                        ReleaseStateControl(facts(LibraryItemState.NotInLibrary, inLibrary = false), {}, {}, {})
                    }
                    Box(Modifier.testTag("unavailable")) {
                        ReleaseStateControl(facts(LibraryItemState.NotInLibrary, inLibrary = false, canAdd = false), {}, {}, {})
                    }
                }
            }
        }
        fun pixels(tag: String) = compose.onNodeWithTag(tag).captureToImage().toPixelMap()
        val saved = pixels("saved")
        val reference = pixels("library-sign")
        val mid = saved.width / 2
        val inset = with(compose.density) { 12.dp.roundToPx() }
        val center = (mid - inset) until (mid + inset)
        assertTrue(center.any { x -> center.any { y -> reference[x, y] != reference[mid - inset, y] } })
        for (x in center) for (y in center) assertEquals(reference[x, y], saved[x, y])

        val active = pixels("active")
        val unavailable = pixels("unavailable")
        fun contrast(pixels: androidx.compose.ui.graphics.PixelMap): Float {
            val glyph = pixels[mid, mid].luminance()
            val fill = pixels[mid - inset, mid].luminance()
            return (maxOf(glyph, fill) + .05f) / (minOf(glyph, fill) + .05f)
        }
        assertTrue(contrast(active) > contrast(unavailable))
    }

    /** musicindex ADR 0179 R-LIBRARY-7 item 5. */
    @Test fun theDownloadRingHasASquareOnlyWhenATapStopsTheDownload() {
        val downloading = LibraryItemState.Downloading(0.5)
        compose.setContent {
            MaterialTheme {
                Column {
                    Box(Modifier.background(Color.White).testTag("page")) { ReleaseStateControl(facts(downloading), {}, {}, {}) }
                    Box(Modifier.background(Color.White).testTag("list")) { LibraryStateIcon(downloading, {}) }
                }
            }
        }
        fun center(tag: String) = compose.onNodeWithTag(tag).captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2] }
        val page = compose.onNodeWithTag("page").captureToImage().toPixelMap()
        assertEquals(page[page.width / 2, page.height / 2 - 4], center("page"))
        assertNotEquals(Color.White, center("list"))
    }
}
