package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.Pill

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UndoPillTest {
    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    /** At 360 dp, the pill shows its full text, and **Undo** stays in view (ADR 0174 R-NOTICE-2 item 9). */
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun theAdditionPillDoesNotCutAPlaylistName() {
        val texts = mapOf(
            "Added 12 tracks to \"Homegrown Hits\"" to 2,
            "Added 12 tracks to \"The Long Saturday Night Homegrown Hits Playlist\"" to 3,
        )
        texts.forEach { (text, lines) ->
            withContent({ Box(Modifier.width(328.dp)) { UndoPill(Pill(1u, text, 1u, "Undo", null)) {} } }) { nodes ->
                val layouts = mutableListOf<TextLayoutResult>()
                nodes().single { text in it.texts() }.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                val layout = layouts.single()
                assertEquals(lines, layout.lineCount)
                assertFalse(layout.hasVisualOverflow)
                assertFalse(layout.isLineEllipsized(lines - 1))
                val undo = nodes().single { "Undo" in it.texts() && SemanticsActions.OnClick in it.config }
                val density = undo.layoutInfo.density.density
                val bounds = undo.boundsInRoot
                assertTrue("$bounds", bounds.width >= 48 * density && bounds.height >= 48 * density)
                assertTrue("$bounds", bounds.left >= 0 && bounds.right <= 328 * density)
                // The bounds are cut at the parent, so the full size proves that no part is out of view.
                assertEquals(undo.size.width.toFloat(), bounds.width, 1f)
            }
        }
    }
}
