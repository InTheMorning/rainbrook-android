package org.rainbrook.rainbrook.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.media3.common.VideoSize
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.EpisodeSongList
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.PlayerVideoState
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.*

/** Rainbrook ADR 0035 §The songs of an episode items 7 and 11 to 14. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EpisodeSongUiTest {
    @get:Rule val compose = createEmptyComposeRule()

    class SongActivity : ComponentActivity() {
        var songs by mutableStateOf(EpisodeSongList())
        var video by mutableStateOf<PlayerVideoState?>(null)
        var fontScale by mutableStateOf(1f)
        val seeks = mutableListOf<Double>()

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            PlaybackCenter.initialize(application)
            setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    MaterialTheme {
                        PlayerScreen(
                            station = "Station",
                            state = screen(),
                            track = null,
                            onClose = {},
                            onMainAction = {},
                            source = TransportSource.EPISODE,
                            duration = 100.0,
                            mediaId = "queue:one",
                            onSeek = { seeks += it },
                            onPrevious = {},
                            onNext = {},
                            hasCurrent = false,
                            onUpNext = {},
                            video = video,
                            songs = songs,
                        )
                    }
                }
            }
        }
    }

    private fun player(check: (SongActivity) -> Unit) {
        val controller = Robolectric.buildActivity(SongActivity::class.java).setup()
        try {
            check(controller.get())
        } finally {
            controller.closeComposeActivity()
        }
    }

    private fun button(text: String) = compose.onNodeWithText(text)

    @Test fun theButtonShowsOnlyWithSongsAndOpensTheSheetAtARow() = player { activity ->
        button("Songs").assertDoesNotExist()
        compose.runOnIdle { activity.songs = list(current = 1, button = "Song 2 of 2") }
        button("Song 2 of 2").assertHasClickAction().assertTouchHeightIsEqualTo(48.dp)
        button("Song 2 of 2").performClick()
        button("Songs").assertExists()
        button("First").assertIsNotSelected()
        button("Second").assertIsSelected()

        button("First").performClick()
        compose.runOnIdle { assertEquals(listOf(10.0), activity.seeks) }
        button("First").assertExists()

        compose.runOnIdle { activity.songs = EpisodeSongList() }
        button("First").assertDoesNotExist()
        button("Song 2 of 2").assertDoesNotExist()
        // The sheet does not open again with the songs of a subsequent episode.
        compose.runOnIdle { activity.songs = list(current = null, button = "Songs") }
        button("Songs").assertHasClickAction()
        button("First").assertDoesNotExist()
    }

    @Test fun theButtonIsBetweenTheTimesAndBelowThemForALargeText() = player { activity ->
        compose.runOnIdle { activity.songs = list(current = 1, button = "Song 2 of 2") }
        fun bounds(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
        val start = bounds("0:35")
        val middle = bounds("Song 2 of 2")
        val end = bounds("-1:05")
        assertEquals(start.center.y, middle.center.y, 1f)
        assertTrue(start.right <= middle.left && middle.right <= end.left)

        // At the largest font scale a long text has no room between the times.
        compose.runOnIdle {
            activity.fontScale = 2f
            activity.songs = list(current = 1, button = "Song 12 of 19")
        }
        assertTrue(bounds("Song 12 of 19").top >= bounds("0:35").bottom)
    }

    @Test fun theFullScreenVideoHasNoButton() = player { activity ->
        compose.runOnIdle {
            activity.songs = list(current = 1, button = "Song 2 of 2")
            activity.video = PlayerVideoState().source(true, VideoSize(1280, 720), true).firstFrame()
        }
        val label = activity.getString(R.string.full_screen)
        compose.onNode(SemanticsMatcher("Click action with label \"$label\"") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == label
        }).performClick()
        compose.onNodeWithContentDescription(activity.getString(R.string.close)).assertExists()
        // Only the player screen below the full screen has the button.
        assertEquals(1, compose.onAllNodesWithText("Song 2 of 2").fetchSemanticsNodes().size)
    }

    @Test fun eachRowIsOneButtonWithTheTextsOfTheBinding() {
        var clicks = 0
        withContent({
            MaterialTheme {
                androidx.compose.foundation.layout.Column {
                    EpisodeSongItem(row(0u, "First"), true) { clicks++ }
                    EpisodeSongItem(row(1u, "Unknown song", unknown = true, artist = null), false) {}
                    EpisodeSongItem(row(2u, null, artist = null, state = EpisodeSongState.READING), false) {}
                }
            }
        }) { nodes ->
            val rows = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
            assertEquals(3, rows.size)
            fun texts(index: Int) = rows[index].config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            fun spoken(index: Int) = rows[index].config.getOrNull(SemanticsProperties.ContentDescription)
            val time = playTimeSpoken(10.0, "en")
            assertEquals(listOf("First", "Band", "0:10"), texts(0))
            assertEquals(listOf(time), spoken(0))
            assertEquals(listOf("Unknown song", "0:10"), texts(1))
            assertEquals(listOf("0:10"), texts(2))
            assertEquals(listOf(true, false, false), rows.map { it.config.getOrNull(SemanticsProperties.Selected) })
        }
    }

    @Test fun anUnknownTitleHasTheMutedColor() {
        withContent({
            MaterialTheme {
                androidx.compose.foundation.layout.Column {
                    EpisodeSongItem(row(0u, "First"), false) {}
                    EpisodeSongItem(row(1u, "Unknown song", unknown = true), false) {}
                }
            }
        }, useUnmergedTree = true) { nodes ->
            fun color(text: String): Color {
                val node = nodes().single { it.config.getOrNull(SemanticsProperties.Text)?.joinToString { t -> t.text } == text }
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action!!(results)
                return results.single().layoutInput.style.color
            }
            assertEquals(SuiteColors.value("text-muted", false), color("Unknown song"))
            assertNotEquals(SuiteColors.value("text-muted", false), color("First"))
        }
    }

    class SeekActivity : ComponentActivity() {
        var marks by mutableStateOf(emptyList<Double>())
        var seconds by mutableStateOf(25.0)

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setContent {
                MaterialTheme {
                    Surface(color = Color.White) {
                        PlayerSeekRow(screen(seconds / 100), TransportSource.EPISODE, 100.0, "queue:one", {},
                            colors = SliderDefaults.colors(thumbColor = THUMB, activeTrackColor = Color.Gray,
                                inactiveTrackColor = Color.LightGray, activeTickColor = PLAYED,
                                inactiveTickColor = OTHER),
                            marks = marks)
                    }
                }
            }
        }
    }

    @Test fun eachFractionHasOneMarkAtTheThumbPositionWithNoSemantics() {
        val controller = Robolectric.buildActivity(SeekActivity::class.java).setup()
        try {
            val activity = controller.get()
            fun nodes() = compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true)
                .fetchSemanticsNodes().size
            /** The centers of the pixel columns of one color, from left to right. */
            fun columns(color: Color): List<Float> {
                compose.waitForIdle()
                val root = activity.window.decorView
                val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                root.draw(Canvas(bitmap))
                val found = (0 until bitmap.width).filter { x ->
                    (0 until bitmap.height).any { y -> bitmap.getPixel(x, y) == color.toArgb() }
                }
                val groups = mutableListOf<MutableList<Int>>()
                for (x in found) {
                    if (groups.lastOrNull()?.last() == x - 1) groups.last().add(x) else groups.add(mutableListOf(x))
                }
                return groups.map { (it.first() + it.last() + 1) / 2f }
            }
            val without = nodes()
            assertEquals(emptyList<Float>(), columns(OTHER))

            compose.runOnIdle { activity.marks = listOf(0.1, 0.5, 0.8) }
            assertEquals(1, columns(PLAYED).size)
            assertEquals(2, columns(OTHER).size)
            assertEquals(without, nodes())

            // The thumb is at the song start, and the mark is below it.
            val mark = columns(OTHER).first()
            compose.runOnIdle { activity.seconds = 50.0 }
            assertEquals(mark, columns(THUMB).single(), 1.5f)
        } finally {
            controller.closeComposeActivity()
        }
    }
}

private val PLAYED = Color(0xFF00FF00)
private val OTHER = Color(0xFFFF0000)
private val THUMB = Color(0xFF0000FF)

private fun screen(fraction: Double = 0.35) = PlayerScreenView(null, MainControl.PAUSE, true, true,
    null, SeekRow("0:35", "-1:05", "35 seconds", fraction))

private fun row(split: UInt, title: String?, unknown: Boolean = false, artist: String? = "Band",
    state: EpisodeSongState = EpisodeSongState.KNOWN) =
    EpisodeSongRow(split, 10.0, title, unknown, artist, null, state)

private fun list(current: Int?, button: String) = EpisodeSongList(
    listOf(row(0u, "First"), row(1u, "Second")), current, button, "Songs", listOf(0.1, 0.3))
