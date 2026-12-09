package org.rainbrook.rainbrook.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class TintedButtonContrastTest {
    @Test fun plateKeepsContrastOnRedAtRestAndPressed() {
        listOf(false, true).forEach { dark ->
            listOf(false, true).forEach { pressed ->
                val fill = TintedButtonLook.fill(dark, pressed, plate = true, below = Color.Red)
                val label = SuiteColors.value("accent-on-tint", dark)
                val bright = maxOf(fill.luminance(), label.luminance())
                val dim = minOf(fill.luminance(), label.luminance())
                val ratio = (bright + .05f) / (dim + .05f)
                assertTrue("musicindex ADR 0131 R-ACT-14 items 1 and 2: dark=$dark, pressed=$pressed gives $ratio:1. " +
                        "Keep the background plate below the tint in TintedButtonLook.fill, or report the token values to musicindex.",
                    ratio >= 4.5f)
            }
        }
    }
}
