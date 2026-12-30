package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import org.junit.Assert.assertEquals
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

    @Test fun theMarkOfABlockedRowHasTheGrayOfItsTitle() {
        val gray = Color(0xFF808080)
        compose.setContent {
            MaterialTheme(lightColorScheme(onSurface = Color.Red, outline = Color.Red)) {
                Column(Modifier.background(Color.White)) {
                    ExplicitTitle("Open", true, color = gray)
                    ExplicitTitle("Blocked", true, color = gray, markColor = gray)
                }
            }
        }
        fun redPixels(title: String): Int {
            val pixels = compose.onNodeWithText("$title, Explicit").captureToImage().toPixelMap()
            return (0 until pixels.height).sumOf { y ->
                (0 until pixels.width).count { x -> pixels[x, y].let { it.red > 0.9f && it.green < 0.5f && it.blue < 0.5f } }
            }
        }
        assertTrue(redPixels("Open") > 0)
        assertEquals(0, redPixels("Blocked"))
    }
}
