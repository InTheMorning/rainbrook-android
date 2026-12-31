package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.stillCoverWebp
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.PageButtonState
import uniffi.musicindex_ffi.PageLibrary

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HeaderPlateTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()

    private val rule = "musicindex ADR 0131 R-ACT-14 item 1"

    @Test
    @Config(qualifiers = "notnight")
    fun lightHeaderButtons() = checkButtonFills(dark = false)

    @Test
    @Config(qualifiers = "night")
    fun darkHeaderButtons() = checkButtonFills(dark = true)

    @Test
    fun glowNeedsCoverAndApi31() {
        val cover = testCover()
        assertFalse("$rule. Use the tint plate only with a cover.", hasHeaderGlow(null, sdk = 31))
        assertFalse("$rule. Use the tint plate only at API 31 or higher.", hasHeaderGlow(cover, sdk = 30))
        assertTrue("$rule. Use the tint plate with a cover at API 31.", hasHeaderGlow(cover, sdk = 31))
    }

    private fun checkButtonFills(dark: Boolean) {
        val cover = testCover()
        val currentCover = mutableStateOf<Cover?>(null)
        compose.setContent {
            RainbrookTheme {
                PageScaffold(title = null, cover = currentCover.value, onBack = {}, menu = null, header = {
                    Row(Modifier.background(Color.Red)) {
                        Box(Modifier.testTag("Shuffle")) {
                            CircleButton(R.drawable.shuffle_default, "Shuffle", onClick = {})
                        }
                        Box(Modifier.testTag("Library")) {
                            ReleaseStateControl(PageButtonState.Release(LibraryItemState.NotInLibrary, PageLibrary(false, true), null, 1u),
                                {}, {}, {})
                        }
                    }
                }) {}
            }
        }

        val tint = SuiteColors.value("accent-tint", dark)
        val theme = if (dark) "dark" else "light"
        checkPixels(tint.compositeOver(Color.Red), theme, "Keep the tint translucent without a glow.")
        compose.runOnIdle { currentCover.value = cover }
        checkPixels(
            tint.compositeOver(SuiteColors.value("background", dark)),
            theme,
            "Use the background token below the tint when the header has a glow.",
        )
    }

    private fun testCover(): Cover {
        val image = temporary.newFile("cover.webp").apply { writeBytes(stillCoverWebp) }
        return Cover(image.toURI().toString(), CoverSource.PrivateFeed)
    }

    private fun checkPixels(expected: Color, theme: String, fix: String) {
        val inset = with(compose.density) { 9.dp.roundToPx() }
        for (button in listOf("Shuffle", "Library")) {
            val pixels = compose.onNodeWithTag(button).captureToImage().toPixelMap()
            for (x in listOf(inset, pixels.width - 1 - inset)) {
                val actual = pixels[x, pixels.height / 2]
                val matches = listOf(
                    abs(actual.red - expected.red),
                    abs(actual.green - expected.green),
                    abs(actual.blue - expected.blue),
                    abs(actual.alpha - expected.alpha),
                ).all { it <= 2f / 255 }
                assertTrue(
                    "$rule. $button in the $theme theme has ${actual.toArgb()}, expected ${expected.toArgb()}. $fix",
                    matches,
                )
            }
        }
    }
}
