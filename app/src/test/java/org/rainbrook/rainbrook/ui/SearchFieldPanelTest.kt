package org.rainbrook.rainbrook.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.search.FieldPanelRow
import org.rainbrook.rainbrook.search.fieldPanelRows
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.SearchFieldChoice
import uniffi.musicindex_ffi.SearchLibrary
import uniffi.musicindex_ffi.fieldListRows
import uniffi.musicindex_ffi.nodeOptions

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchFieldPanelTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun anEmptyPanelHasZeroHeight() = showPanel {
        compose.onNodeWithTag("panel-bounds").assertHeightIsEqualTo(0.dp)
    }

    @Test fun rowsUseOneLineAndKeepTheNameSourceAtDoubleFontScale() {
        val longText = "A long text that cannot fit on one line at this width and font scale"
        val name = FieldPanelRow("name", longText, "Music Index", "$longText, Music Index", SearchFieldChoice.Name(longText))
        val plan = nodeOptions(0u, ByteArray(0)).list.plan
        val field = fieldPanelRows(fieldListRows("art", 3u, SearchLibrary.ABSENT, plan, "en"), null, "Music Index").single()
            .copy(detail = "Artist names. $longText")
        val value = fieldPanelRows(fieldListRows("kind:", 5u, SearchLibrary.ABSENT, plan, "en"), null, "Music Index").first()
            .copy(detail = "A release. $longText")
        val rows = listOf(name, field, value)

        showPanel(rows, fontScale = 2f) {
            for (row in rows) {
                compose.onNodeWithContentDescription(row.spoken).assertHeightIsAtLeast(48.dp)
                assertSingleLine(row.title, ellipsized = row == name)
                assertSingleLine(row.detail, ellipsized = row != name)
            }
        }
    }

    @Test fun aLongErrorWrapsWithoutOverflow() {
        val error = "Enter a date with a year, a month and a day to search for a release after that date."
        showPanel(error = error, fontScale = 2f) {
            compose.onNodeWithText(error).assert(
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
            )
            val layout = textLayout(error)
            assertTrue(layout.lineCount > 1)
            assertFalse(layout.hasVisualOverflow)
        }
    }

    @Test fun aNameFailureAloneHasHeightAndWrapsWithoutOverflow() {
        val message = RuntimeEnvironment.getApplication().getString(R.string.names_failed)
        showPanel(namesError = message, fontScale = 2f) {
            assertTrue(compose.onNodeWithTag("panel-bounds").fetchSemanticsNode().boundsInRoot.height > 0)
            compose.onNodeWithText(message).assertHasNoClickAction().assert(
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite),
            )
            val layout = textLayout(message)
            assertTrue(layout.lineCount > 1)
            assertFalse(layout.hasVisualOverflow)
        }
    }

    @Test fun aLibraryNameShowsAboveTheNameFailure() {
        val message = RuntimeEnvironment.getApplication().getString(R.string.names_failed)
        val row = FieldPanelRow("library:alpha", "Alpha", "Library", "Alpha, Library", SearchFieldChoice.Name("Alpha"))
        showPanel(listOf(row), namesError = message) {
            val name = compose.onNodeWithContentDescription(row.spoken).fetchSemanticsNode().boundsInRoot
            val failure = compose.onNodeWithText(message).fetchSemanticsNode().boundsInRoot
            assertTrue(name.bottom <= failure.top)
        }
    }

    @Test fun aTapOnAButtonReturnsItsChoice() {
        val choice = SearchFieldChoice.Name("Ab Artist")
        val row = FieldPanelRow("name:ab", "Ab Artist", "Music Index", "Ab Artist, Music Index", choice)
        val choices = mutableListOf<SearchFieldChoice>()
        showPanel(listOf(row), onChoice = { choices.add(it) }) {
            compose.onNodeWithContentDescription(row.spoken)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .performClick()
            compose.runOnIdle { assertEquals(listOf(choice), choices) }
        }
    }

    private fun assertSingleLine(text: String, ellipsized: Boolean) {
        val layout = textLayout(text)
        assertEquals(1, layout.lineCount)
        assertEquals(ellipsized, layout.isLineEllipsized(0))
        if (!ellipsized) {
            assertEquals(text.length, layout.getLineEnd(0, visibleEnd = true))
            assertTrue(layout.getLineRight(0) <= layout.size.width)
        }
    }

    private fun textLayout(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        return layouts.single()
    }

    private fun showPanel(
        rows: List<FieldPanelRow> = emptyList(),
        error: String? = null,
        namesError: String? = null,
        fontScale: Float = 1f,
        onChoice: (SearchFieldChoice) -> Unit = {},
        check: () -> Unit,
    ) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            controller.get().setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    MaterialTheme {
                        Column {
                            Box(Modifier.testTag("panel-bounds")) {
                                SearchFieldPanel(rows, note = null, error = error, namesError = namesError, onChoice = onChoice)
                            }
                        }
                    }
                }
            }
            check()
        } finally {
            controller.closeComposeActivity()
        }
    }
}
