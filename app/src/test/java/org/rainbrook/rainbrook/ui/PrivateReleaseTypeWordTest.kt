package org.rainbrook.rainbrook.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

/**
 * Podcast search task 003 step 1: the second line of a private release row has no type word (musicindex-lib
 * `4c7f1af`). The row and the tile show the type word from `row.typeWord`, one time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrivateReleaseTypeWordTest {
    private fun release(): LibraryRelease = LibraryModel().use { library ->
        library.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes(), null))
        library.view("en").releases.single()
    }

    @Test fun privateReleaseCreditHasNoTypeWord() {
        val release = release()
        assertTrue(release.typeWord.isNotEmpty())
        val parts = release.lines(RowList.LibraryReleases, "en").flatMap { it.parts }
        assertEquals(listOf(RowPart.Type(release.typeWord)), parts.filterIsInstance<RowPart.Type>())
        assertTrue(parts.filterIsInstance<RowPart.Credit>().none { release.typeWord in it.text })
    }

    @Test fun privateReleaseRowAndTileShowTheTypeWordOnce() {
        val release = release()
        for (content in listOf<@androidx.compose.runtime.Composable () -> Unit>(
            { LibraryReleaseRow(release) {} }, { LibraryReleaseTile(release) {} })) {
            withContent(content) { nodes ->
                val texts = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
                assertEquals(texts.toString(), 1, texts.sumOf { text -> Regex(Regex.escape(release.typeWord)).findAll(text).count() })
                // The fixture has an empty credit. The row shows no separator with no text after it.
                assertFalse(texts.toString(), texts.any { it.trim().endsWith("·") })
            }
        }
    }

    // Musicindex ADR 0164 R-EXPLICIT-5 item 1: a tile has the mark of its row.
    @Test fun anExplicitReleaseRowAndTileHaveTheMark() {
        val release = release().copy(isExplicit = true)
        for (content in listOf<@androidx.compose.runtime.Composable () -> Unit>(
            { LibraryReleaseRow(release) {} }, { LibraryReleaseTile(release) {} })) {
            withContent(content) { nodes ->
                val texts = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
                assertTrue(texts.toString(), texts.any { it.endsWith(", Explicit") })
            }
        }
    }
}
