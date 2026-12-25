package org.rainbrook.rainbrook.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerSourceLineTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val audio = MediaCandidate(
        kind = MediaCandidateKind.ENCLOSURE, mimeType = "audio/mpeg", sources = listOf("https://example.com/a.mp3"),
        title = null, bitrate = null, height = null, lang = null, codecs = null, rel = null,
    )
    private val version = audio.copy(title = "Instrumental", rel = "instrumental", sources = listOf("https://example.com/b.mp3"))
    private fun selection(versions: List<MediaCandidate>, current: String? = audio.sources.first()) =
        sourceSelection(SelectionItem.TRACK, listOf(audio), versions, null, current, "en")

    @Test fun oneEntryHasNoControl() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            activity.get().setContent { MaterialTheme { PlayerSourceLine(selection(emptyList())) {} } }
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).assertDoesNotExist()
        } finally {
            activity.close()
        }
    }

    @Test fun theMenuShowsItsGroupsAndSelectionInBindingOrder() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            val selection = selection(listOf(version))
            var chosen: SourceEntry? = null
            activity.get().setContent { MaterialTheme { PlayerSourceLine(selection) { chosen = it } } }
            val line = compose.onNodeWithText(requireNotNull(selection.currentLabel))
            line.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            assertEquals("Choose source", line.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
            line.performClick()

            val formats = compose.onNodeWithText(selection.formatsTitle).fetchSemanticsNode()
            val versions = compose.onNodeWithText(selection.versionsTitle).fetchSemanticsNode()
            val current = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
            current.assertIsSelected()
            val alternate = compose.onNodeWithText(selection.entries.last().label)
            assertTrue(formats.positionInWindow.y < current.fetchSemanticsNode().positionInWindow.y)
            assertTrue(current.fetchSemanticsNode().positionInWindow.y < versions.positionInWindow.y)
            assertTrue(versions.positionInWindow.y < alternate.fetchSemanticsNode().positionInWindow.y)
            alternate.performClick()
            assertEquals(selection.entries.last(), chosen)
        } finally {
            activity.close()
        }
    }

    @Test fun downloadedFileShowsTheFirstGroup() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            val selection = selection(listOf(version), current = null)
            activity.get().setContent { MaterialTheme { PlayerSourceLine(selection) {} } }
            compose.onNodeWithText(selection.formatsTitle)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        } finally {
            activity.close()
        }
    }

    @Test fun theQualityGroupCanOpenWithoutFormatsOrVersions() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        try {
            val usual = QualityEntry("Usual quality", true, null)
            val high = QualityEntry("720p", false,
                HlsVariant(140_800, "https://example.com/high.m3u8", null, 720, null, false))
            val selection = selection(emptyList()).copy(entries = emptyList(), showsControl = true,
                qualityEntries = listOf(usual, high))
            var chosen: QualityEntry? = null
            activity.get().setContent {
                MaterialTheme { PlayerSourceLine(selection, onSelectQuality = { chosen = it }) {} }
            }
            compose.onNodeWithText(selection.qualityTitle).performClick()
            compose.onNodeWithText(usual.label).assertIsSelected()
            compose.onNodeWithText(high.label).performClick()
            assertEquals(high, chosen)
        } finally {
            activity.close()
        }
    }
}
