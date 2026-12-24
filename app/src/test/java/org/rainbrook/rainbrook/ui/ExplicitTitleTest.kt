package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en")
class ExplicitTitleTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aLongMarkedTitleUsesItsPermittedLines() {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.width(120.dp)) {
                    ExplicitTitle("Short", true)
                    ExplicitTitle("A long title that needs some lines", true)
                    ExplicitTitle("One line for a long title in a row", true, maxLines = 1)
                    ExplicitTitle("Two lines of words for a long title", true, maxLines = 2) { titleModifier, onEnd ->
                        WordWrapText("Two lines of words for a long title", titleModifier, maxLines = 2, onLastLineEnd = onEnd)
                    }
                }
            }
        }
        fun height(title: String) = compose.onNodeWithText("$title, Explicit").getUnclippedBoundsInRoot().height
        val line = height("Short")
        assertTrue(height("A long title that needs some lines") > line * 1.8f)
        assertTrue(height("One line for a long title in a row") < line * 1.2f)
        assertTrue(height("Two lines of words for a long title") > line * 1.5f)
    }
}
