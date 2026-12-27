package org.rainbrook.rainbrook.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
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
                        station = "Station", state = PlayerScreenView("Status", MainControl.PAUSE, true, true,
                            null, SeekRow("0:10", "-0:50", "10 seconds", 0.17)),
                        track = ShownTrack("Artist", "Song", null, CoverSource.Index), stationSource = false,
                        onClose = {}, onMainAction = {}, source = TransportSource.TRACK, duration = 60.0,
                        mediaId = "track", onSeek = {}, onPrevious = {}, onNext = {}, hasCurrent = true, onUpNext = {},
                        infoMenu = InfoMenuState(emptyList(), true),
                        statusIsError = intent.getBooleanExtra(STATUS_IS_ERROR, false),
                    )
                }
            }
        }
    }

    @Test fun lightTheme() = check(dark = false)

    @Test @Config(qualifiers = "+night") fun darkTheme() = check(dark = true)

    @Test fun lightErrorStatus() = checkError(dark = false)

    @Test @Config(qualifiers = "+night") fun darkErrorStatus() = checkError(dark = true)

    private fun checkError(dark: Boolean) {
        val controller = Robolectric.buildActivity(ColorsActivity::class.java,
            Intent().putExtra(STATUS_IS_ERROR, true)).setup()
        try {
            compose.waitForIdle()
            assertTrue("ADR 0012 R-LOOK-5 item 13: the status of an error has the danger color, colorScheme.error.",
                compose.onNodeWithText("Status").colors().any { it.near(SuiteColors.value("danger", dark)) })
        } finally {
            controller.closeComposeActivity()
        }
    }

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
            val root = compose.onRoot().captureToImage().toPixelMap()
            val card = if (dark) Color(0xFF1C1C1E) else Color.White
            assertTrue("ADR 0012 R-LOOK-5 item 2: the player layer has the card color, surfaceContainer.",
                root[root.width / 2, 4].near(card))
            assertTrue("ADR 0012 R-LOOK-5 item 2: the top corners of the player layer are rounded and show the page color.",
                listOf(0, root.width - 1).all { root[it, 0].near(if (dark) Color.Black else Color(0xFFF2F2F7)) })
            for (text in listOf("Artist", "Status", "0:10", "-0:50")) {
                assertTrue("ADR 0012 R-LOOK-5 items 5, 7 and 13: $text has the secondary text color, onSurfaceVariant.",
                    compose.onNodeWithText(text).colors().none { it.near(default) })
            }
            assertEquals("ADR 0012 R-LOOK-5 item 9: the player buttons with the accent color. Use AccentIconButton.",
                setOf("Close player", "Queue", "Previous", "Next", "Audio output", "Info", MAIN), accentButtons)
        } finally {
            controller.closeComposeActivity()
        }
    }

    private companion object {
        const val STATUS_IS_ERROR = "statusIsError"

        /** The main control is a filled circle, and its glyph can have the label color. */
        const val MAIN = "Pause"
    }
}
