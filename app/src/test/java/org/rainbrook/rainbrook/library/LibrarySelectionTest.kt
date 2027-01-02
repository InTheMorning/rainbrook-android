package org.rainbrook.rainbrook.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySelectionTest {
    private val selectable = setOf("a", "b")

    @Test
    fun toggleChangesOnlySelectableIdsWhileActive() {
        assertEquals(emptySet<String>(), LibrarySelection().toggle("a", selectable).selected)
        val active = LibrarySelection().start()
        assertEquals(setOf("a"), active.toggle("a", selectable).selected)
        assertEquals(emptySet<String>(), active.toggle("a", selectable).toggle("a", selectable).selected)
        assertEquals(emptySet<String>(), active.toggle("empty", selectable).selected)
    }

    @Test
    fun toggleAllSelectsThenClears() {
        val active = LibrarySelection().start().toggle("a", selectable)
        assertFalse(active.allSelected(selectable))
        val all = active.toggleAll(selectable)
        assertEquals(selectable, all.selected)
        assertTrue(all.allSelected(selectable))
        assertEquals(emptySet<String>(), all.toggleAll(selectable).selected)
        assertFalse(LibrarySelection().start().allSelected(emptySet()))
    }

    @Test
    fun endClearsTheSelection() {
        val ended = LibrarySelection().start().toggle("a", selectable).end()
        assertFalse(ended.isActive)
        assertEquals(emptySet<String>(), ended.selected)
    }

    @Test
    fun keepRemovesMissingIdsAndKeepsSelectionActive() {
        val active = LibrarySelection().start().toggleAll(selectable)
        val remaining = active.keep(setOf("a", "c"))
        assertEquals(setOf("a"), remaining.selected)
        assertTrue(remaining.isActive)
        assertSame(remaining, remaining.keep(setOf("a")))
    }
}
