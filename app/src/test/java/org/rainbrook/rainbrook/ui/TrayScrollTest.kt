package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The selected segment of a row that scrolls (musicindex ADR 0149 R-PODSEARCH-1 items 7 and 8). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrayScrollTest {
    @get:Rule val compose = createComposeRule()

    private val segments = listOf("Nouveautés", "Artistes", "Sorties", "Pistes", "Listes de lecture", "Balados")
    private var selected by mutableStateOf(segments.first())

    @Test fun aRowOfEqualWidthsMovesTheSelectedSegmentIntoView() {
        show(fitLabels = false)
        select("Balados")
        assertTrue(bounds().right <= 300.dp)
        compose.onNodeWithTag("tray-fade-end").assertDoesNotExist()
        select("Nouveautés")
        assertTrue(bounds().left >= 0.dp)
        compose.onNodeWithTag("tray-fade-start").assertDoesNotExist()
    }

    @Test fun theFadeDoesNotCoverTheSelectedSegment() {
        show(fitLabels = true)
        for (name in segments + segments.reversed()) {
            select(name)
            val left = if (name == segments.first()) 0.dp else 31.dp
            val right = if (name == segments.last()) 300.dp else 269.dp
            assertTrue("$name ${bounds()}", bounds().left >= left && bounds().right <= right)
        }
    }

    private fun show(fitLabels: Boolean) = compose.setContent {
        MaterialTheme {
            Box(Modifier.width(300.dp)) { Tray(segments, selected, { it }, { selected = it }, fitLabels = fitLabels) }
        }
    }

    private fun select(name: String) {
        selected = name
        compose.waitForIdle()
    }

    private fun bounds() = compose.onNodeWithContentDescription(selected).getUnclippedBoundsInRoot()
}
