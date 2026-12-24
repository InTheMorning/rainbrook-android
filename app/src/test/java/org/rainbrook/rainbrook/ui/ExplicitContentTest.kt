package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.search.SavedFilterStore
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.PagePlay

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class ExplicitContentTest {
    @Test fun switchValueStaysAfterTheStoreOpensAgain() {
        val context = RuntimeEnvironment.getApplication()
        val store = SavedFilterStore.create(context)
        assertFalse(store.showExplicit.value)
        assertEquals("", store.text.value)
        store.setShowExplicit(true)
        val reopened = SavedFilterStore.create(context)
        assertTrue(reopened.showExplicit.value)
        assertEquals("", reopened.text.value)
    }

    @Test fun theRowAndHeaderReadTheExplicitLabel() {
        withContent({
            Column {
                EntityRow("Marked row", null, false, null, null, null, null, isExplicit = true, onClick = {})
                EntityRow("Other row", null, false, null, null, null, null, onClick = {})
                PageHeaderContent({}, null, "Marked page", play = PagePlay.NONE,
                    onPlay = {}, onShuffle = {}, isExplicit = true)
            }
        }) { nodes ->
            val texts = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
            assertTrue("Marked row, Explicit" in texts)
            assertTrue("Marked page, Explicit" in texts)
            assertTrue("Other row" in texts)
            assertFalse("Other row, Explicit" in texts)
            assertFalse("E" in texts)
        }
    }
}
