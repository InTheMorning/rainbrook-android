package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// The playlist drag in the Material form: the rows move aside during the drag, the lifted row stays under the finger,
// and the drop gives one move to the lib playlist model (operator defect of 2026-12-20).
class ListReorderTest {
    // A header row, then four rows of 100 px.
    private val slots = listOf(ReorderSlot("header", -50, 50)) + listOf("a", "b", "c", "d").mapIndexed { index, key ->
        ReorderSlot(key, index * 100, 100)
    }

    @Test fun aDragDownMovesTheOtherRowsAsideAndGivesOneMove() {
        val reorder = ListReorder(listOf("a", "b", "c", "d"))
        reorder.start("a", slots[1])
        reorder.dragBy(40f, slots)
        assertEquals(listOf("a", "b", "c", "d"), reorder.keys)
        assertEquals(40f, reorder.translation)
        reorder.dragBy(120f, slots)
        assertEquals(listOf("b", "a", "c", "d"), reorder.keys)
        assertEquals(60f, reorder.translation)
        reorder.dragBy(100f, slots)
        assertEquals(listOf("b", "c", "a", "d"), reorder.keys)
        assertEquals(60f, reorder.translation)
        // The lib move takes the index before the move and the insert index, as Move Down gives index + 2.
        assertEquals(0 to 3, reorder.end())
        assertNull(reorder.dragged)
        assertEquals(listOf("b", "c", "a", "d"), reorder.keys)
    }

    @Test fun aDragUpPastTwoRowsInOneStepGivesOneMove() {
        val reorder = ListReorder(listOf("a", "b", "c", "d"))
        reorder.start("d", slots[4])
        reorder.dragBy(-220f, slots)
        assertEquals(listOf("a", "d", "b", "c"), reorder.keys)
        assertEquals(-20f, reorder.translation)
        assertEquals(3 to 1, reorder.end())
    }

    @Test fun aDragBackToItsPlaceOrACancelGivesNoMove() {
        val reorder = ListReorder(listOf("a", "b", "c", "d"))
        reorder.start("b", slots[2])
        reorder.dragBy(160f, slots)
        reorder.dragBy(-160f, slots)
        assertEquals(listOf("a", "b", "c", "d"), reorder.keys)
        assertNull(reorder.end())
        reorder.start("b", slots[2])
        reorder.dragBy(160f, slots)
        reorder.reset(listOf("x"))
        assertEquals(listOf("a", "c", "b", "d"), reorder.keys)
        reorder.cancel()
        assertEquals(listOf("a", "b", "c", "d"), reorder.keys)
    }
}
