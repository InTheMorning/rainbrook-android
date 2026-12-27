package org.rainbrook.rainbrook.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.relay.ShownTrack
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.*

/**
 * ADR 0012 R-LOOK-5 item 9: the small buttons of the player screen have the accent color. On 2026-12-27 they had the
 * default content color of `IconButton`. The test reads the pixels, so it also finds a new button with that color.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerButtonColorTest {
    @get:Rule val compose = createEmptyComposeRule()

    class ColorsActivity : ComponentActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            PlaybackCenter.initialize(application)
            setContent {
                RainbrookTheme {
                    PlayerScreen(
                        station = "Station", state = PlayerScreenView(null, MainControl.PAUSE, true, true, null, null),
                        track = ShownTrack("Artist", "Song", null, CoverSource.Index), stationSource = false,
                        onClose = {}, onMainAction = {}, source = TransportSource.TRACK, duration = 60.0,
                        mediaId = "track", onSeek = {}, onPrevious = {}, onNext = {}, hasCurrent = true, onUpNext = {},
                        infoMenu = InfoMenuState(emptyList(), true),
                    )
                }
            }
        }
    }

    @Test fun lightTheme() = check(dark = false)

    @Test @Config(qualifiers = "+night") fun darkTheme() = check(dark = true)

    private fun check(dark: Boolean) {
        val controller = Robolectric.buildActivity(ColorsActivity::class.java).setup()
        try {
            compose.waitForIdle()
            val accent = SuiteColors.value("accent", dark)
            val default = if (dark) Color.White else Color.Black
            val buttons = compose.onAllNodes(hasClickAction())
            val accentButtons = buttons.fetchSemanticsNodes().indices.mapNotNull { index ->
                val name = buttons[index].name()
                val pixels = buttons[index].colors()
                assertTrue("ADR 0012 R-LOOK-5 item 9: the player button $name has the default content color. " +
                    "Use AccentIconButton in place of IconButton.", name == MAIN || pixels.none { it.near(default) })
                name.takeIf { pixels.any { it.near(accent) } }
            }.toSet()
            assertEquals("ADR 0012 R-LOOK-5 item 9: the player buttons with the accent color. Use AccentIconButton.",
                setOf("Close player", "Queue", "Previous", "Next", "Audio output", "Info", MAIN), accentButtons)
        } finally {
            controller.closeComposeActivity()
        }
    }

    private fun SemanticsNodeInteraction.name() = fetchSemanticsNode().config.let {
        it.getOrNull(SemanticsProperties.ContentDescription)?.first()
            ?: it.getOrNull(SemanticsProperties.Text)?.first()?.text ?: "with no name"
    }

    private fun SemanticsNodeInteraction.colors(): Set<Color> = captureToImage().toPixelMap().let { pixels ->
        buildSet { for (x in 0 until pixels.width) for (y in 0 until pixels.height) add(pixels[x, y]) }
    }

    private fun Color.near(other: Color) =
        listOf(red - other.red, green - other.green, blue - other.blue).all { abs(it) <= 3f / 255 }

    private companion object {
        /** The main control is a filled circle, and its glyph can have the label color. */
        const val MAIN = "Pause"
    }
}
