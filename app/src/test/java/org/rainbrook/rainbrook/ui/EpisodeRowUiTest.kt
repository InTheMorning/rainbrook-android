package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EpisodeRowUiTest {
    @get:Rule val compose = createComposeRule()

    private val title = "The evening interview"
    private val accent = Color(0xFFE80078)
    private val normal = Color(0xFF204030)
    private val secondary = Color(0xFF605040)
    private val colors = lightColorScheme(primary = accent, onSurface = normal, onSurfaceVariant = secondary)

    @Test fun listeningStatesChangeTheCoverTextAndTalkBack() {
        val facts = mutableStateOf(RowItem(RowItemKind.EPISODE, feedTitle = "Evening Show", durationSecs = 120))
        val playing = mutableStateOf(false)
        compose.setContent {
            MaterialTheme(colorScheme = colors) {
                EpisodeRow(title, false, rowLines(RowList.LibraryEpisodes, facts.value, "en"),
                    rowListeningLook(facts.value), null, Color.Transparent, null, playing = playing.value,
                    more = {}, onClick = {})
            }
        }

        fun row() = compose.onNodeWithTag("episode-row")
        fun progress() = compose.onNodeWithTag("episode-progress", useUnmergedTree = true)
        fun spoken() = row().fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }

        row().assert(hasText("2 minutes"))
        assertEquals(listOf(title, "Evening Show", "2 minutes"), spoken())
        assertEquals(normal, layout(title).layoutInput.style.color)
        assertEquals(secondary, layout("2:00").layoutInput.style.color)
        progress().assertDoesNotExist()

        compose.runOnIdle { facts.value = facts.value.copy(listening = RowListening.Started(30)) }
        assertEquals(listOf(title, "Evening Show", "2 min left"), spoken())
        assertEquals(normal, layout(title).layoutInput.style.color)
        assertEquals(accent, layout("2 min left").layoutInput.text.spanStyles.single().item.color)
        val progressNode = progress().assertHeightIsEqualTo(4.dp).assertWidthIsEqualTo(54.dp).fetchSemanticsNode()
        assertFalse(progressNode.config.contains(SemanticsProperties.ProgressBarRangeInfo))
        assertFalse(progressNode.config.contains(SemanticsProperties.ContentDescription))
        val pixels = progress().captureToImage().toPixelMap()
        val midY = pixels.height / 2
        val accentWidth = (0 until pixels.width).count { pixels[it, midY] == accent }
        assertEquals(pixels.width / 4f, accentWidth.toFloat(), 2f)
        assertTrue(pixels[pixels.width / 2, midY].red < .4f)

        compose.runOnIdle { facts.value = facts.value.copy(durationSecs = null) }
        assertEquals(listOf(title, "Evening Show"), spoken())
        assertEquals(normal, layout(title).layoutInput.style.color)
        progress().assertDoesNotExist()

        compose.runOnIdle { facts.value = facts.value.copy(listening = RowListening.Played) }
        assertEquals(listOf(title, "Evening Show", "Played"), spoken())
        assertEquals(secondary, layout(title).layoutInput.style.color)
        val played = layout("Played", substring = true)
        assertEquals(accent, played.layoutInput.text.spanStyles.single().item.color)
        assertEquals(1, played.placeholderRects.size)
        progress().assertDoesNotExist()

        compose.runOnIdle { playing.value = true }
        assertEquals(accent, layout(title).layoutInput.style.color)
        assertEquals(listOf(title, "Evening Show", "Played"), spoken())
        compose.onNode(hasContentDescription("Now playing") and hasAnyAncestor(hasTestTag("episode-cover")),
            useUnmergedTree = true).assertExists()
    }

    @Test fun theTitleAndShowWrapAtLargeFontScale() {
        val longTitle = "The evening interview about community radio and the people who keep it on the air"
        val show = "The community radio program for listeners in the city and all the nearby towns"
        val facts = RowItem(RowItemKind.EPISODE, feedTitle = show, durationSecs = 120)
        val fontScale = mutableStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale.value)) {
                MaterialTheme {
                    Box(Modifier.width(300.dp)) {
                        EpisodeRow(longTitle, false, rowLines(RowList.LibraryEpisodes, facts, "en"),
                            rowListeningLook(facts), null, Color.Gray, null, more = {}, onClick = {})
                    }
                }
            }
        }
        val first = layout(longTitle)
        assertEquals(2, first.lineCount)
        assertTrue(first.isLineEllipsized(1))
        val showLine = layout(show)
        assertEquals(1, showLine.lineCount)
        assertTrue(showLine.isLineEllipsized(0))

        compose.runOnIdle { fontScale.value = 2f }
        val titleLayout = layout(longTitle)
        assertTrue(titleLayout.lineCount > 2)
        assertEquals(longTitle.length, titleLayout.getLineEnd(titleLayout.lineCount - 1, visibleEnd = true))
        val showTop = compose.onNodeWithText(show, useUnmergedTree = true).getUnclippedBoundsInRoot().top
        val timeTop = compose.onNodeWithText("2:00", useUnmergedTree = true).getUnclippedBoundsInRoot().top
        assertTrue(timeTop - showTop > 40.dp)
    }

    @Test fun aPlaylistNameHasNoLineLimitAtLargeFontScale() {
        val name = "The community radio social hour music playlist of the city and all the nearby towns"
        val fontScale = mutableStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale.value)) {
                MaterialTheme {
                    Box(Modifier.width(300.dp)) {
                        EntityRow(name, emptyList(), null, RowDotColor.PLAYLIST, titleMaxLines = 2, onClick = {})
                    }
                }
            }
        }
        assertEquals(2, layout(name).lineCount)

        compose.runOnIdle { fontScale.value = 2f }
        val large = layout(name)
        assertTrue(large.lineCount > 2)
        assertEquals(name.length, large.getLineEnd(large.lineCount - 1, visibleEnd = true))
    }

    @Test fun theWaitReasonHasItsOwnLine() {
        val facts = RowItem(RowItemKind.EPISODE, feedTitle = "Evening Show", durationSecs = 120)
        compose.setContent {
            MaterialTheme {
                EpisodeRow(title, false, rowLines(RowList.LibraryEpisodes, facts, "en"), rowListeningLook(facts),
                    null, Color.Gray, null, waitReason = "Waits for Wi-Fi", more = {}, onClick = {})
            }
        }
        val time = compose.onNodeWithText("2:00", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val wait = compose.onNodeWithText("Waits for Wi-Fi", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(wait.top >= time.bottom)
        assertEquals(time.left, wait.left)
    }

    private fun layout(text: String, substring: Boolean = false): TextLayoutResult {
        val nodes = compose.onAllNodes(hasText(text, substring = substring) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true)
        val layouts = mutableListOf<TextLayoutResult>()
        nodes[0].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        return layouts.single()
    }
}
