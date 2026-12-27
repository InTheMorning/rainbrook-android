package org.rainbrook.rainbrook.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** musicindex ADR 0165 R-VIDEO-4 items 3 and 4. The heights are without the system bars and the top bar. */
class PlayerLayoutTest {
    private fun layout(width: Dp, height: Dp, text: Float = 1f) =
        playerLayout(width, height, 28.dp * text, 24.dp * text, 20.dp * text, 48.dp + 24.dp * text, 48.dp + 16.dp * text)

    @Test fun theCoverUsesTheContentWidth() {
        assertEquals(PlayerLayout(379.dp, 2, false), layout(411.dp, 799.dp))
        assertEquals("The second line of the title goes before the cover.", PlayerLayout(328.dp, 1, false), layout(360.dp, 712.dp))
    }

    @Test fun onlyTheHeightMakesTheCoverSmaller() {
        assertEquals(PlayerLayout(140.dp, 1, false), layout(360.dp, 524.dp))
        assertEquals("The screen scrolls below the smallest cover.", 120.dp, layout(360.dp, 504.dp, 2f).cover)
    }

    @Test fun aLowLandscapeWindowHasTheControlsAtTheEnd() {
        assertEquals(PlayerLayout(232.dp, 1, true), layout(800.dp, 248.dp))
        val small = layout(568.dp, 248.dp)
        assertEquals("The line of the controls keeps its width.", 344.dp, 568.dp - 3 * PLAYER_MARGIN - small.cover)
        assertTrue(!layout(1280.dp, 700.dp).sideBySide)
    }
}
