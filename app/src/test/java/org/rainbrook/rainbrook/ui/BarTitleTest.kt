package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.navigation.Destination
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/** ADR 0012 R-LOOK-2 items 4 and 5. On 2026-12-27 each bar had the title of Material 3, at the start and 22 sp. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class BarTitleTest {
    @get:Rule val compose = createComposeRule()

    @Test fun rootTitles() {
        compose.setContent { RainbrookTheme { Column { Destination.entries.forEach { RootBar(it) } } } }
        val large = Style(34, FontWeight.Bold, centered = false)
        assertEquals("ADR 0012 R-LOOK-2 item 4: the title style of each root. Use RootBar.",
            mapOf("Live" to large, "Library" to SMALL, "Settings" to SMALL, "Search" to large),
            listOf("Live", "Library", "Settings", "Search").associateWith(::style))
    }

    @Test fun scrolledRootTitle() {
        compose.setContent { RainbrookTheme { RootBar(Destination.Live, scrolled = true) } }
        assertEquals("ADR 0012 R-LOOK-2 item 8: a scrolled root has the small title.", SMALL, style("Live"))
    }

    @Test fun pageTitle() {
        compose.setContent { RainbrookTheme { PageBar("Playback log", onBack = {}) } }
        assertEquals("ADR 0012 R-LOOK-2 item 5: the title style of an opened page. Use PageBar.",
            SMALL, style("Playback log"))
    }

    private data class Style(val size: Int, val weight: FontWeight?, val centered: Boolean)

    private fun style(title: String): Style {
        val node = compose.onNodeWithText(title).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!(results)
        val text = results.single().layoutInput.style
        val center = compose.onRoot().fetchSemanticsNode().boundsInRoot.center.x
        return Style(text.fontSize.value.toInt(), text.fontWeight, abs(node.boundsInRoot.center.x - center) < 4)
    }

    private companion object {
        val SMALL = Style(17, FontWeight.SemiBold, centered = true)
    }
}
