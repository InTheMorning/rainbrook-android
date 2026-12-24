package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.navigation.Destination
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TabLabelTest {
    @get:Rule val compose = createComposeRule()

    @Test @Config(qualifiers = "en-w360dp-h780dp-xhdpi")
    fun englishLabels() = checkLabels()

    @Test @Config(qualifiers = "fr-rFR-w360dp-h780dp-xhdpi")
    fun frenchLabels() = checkLabels()

    @Test @Config(qualifiers = "fr-rCA-w360dp-h780dp-xhdpi")
    fun quebecLabels() = checkLabels()

    private fun show(label: @Composable (String) -> Unit) = compose.setContent {
        MaterialTheme {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                NavigationSuiteScaffold(navigationSuiteItems = {
                    Destination.entries.forEach { destination ->
                        item(selected = destination == Destination.Live, onClick = {}, icon = {},
                            label = { label(stringResource(destination.title)) }, alwaysShowLabel = true)
                    }
                }) {}
            }
        }
    }

    private fun layout(destination: Destination): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(destination.title), useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    private fun checkLabels() {
        show { TabLabel(it) }
        Destination.entries.forEach { destination ->
            val result = layout(destination)
            // hasVisualOverflow is always true here, because it compares the text with the full width of the constraints.
            assertFalse("${result.layoutInput.text}: tab-label-001. Decrease TAB_LABEL_MAX_FONT_SCALE.",
                result.multiParagraph.didExceedMaxLines)
        }
    }
}
