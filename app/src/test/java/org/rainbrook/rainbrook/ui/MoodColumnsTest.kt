package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Test
import uniffi.musicindex_ffi.MoodbarPart

class MoodColumnsTest {
    @Test fun oneColumnAveragesTwoSteps() {
        val part = MoodbarPart(0u, byteArrayOf(20, 40, 60, 40, 60, 80))
        assertArrayEquals(intArrayOf(0xFF1E3246.toInt()), moodColumns(listOf(part), 2u, 0.0, 1.0, 1))
    }

    @Test fun manyColumnsUseTheStepAtTheirCenter() {
        assertArrayEquals(intArrayOf(red, red, blue, blue), moodColumns(parts, 2u, 0.0, 1.0, 4))
        assertArrayEquals(intArrayOf(blue, blue), moodColumns(parts, 2u, 0.4, 0.8, 2))
    }

    @Test fun aGapStaysClear() {
        val split = listOf(parts.first(), MoodbarPart(2u, parts.last().rgb))
        assertArrayEquals(intArrayOf(red, 0, blue), moodColumns(split, 2u, 0.0, 1.5, 3))
    }

    @Test fun aPartStartsAtItsOwnTimeInsideTheWindow() {
        assertArrayEquals(intArrayOf(0, blue, 0), moodColumns(listOf(parts.last()), 2u, 0.0, 1.5, 3))
    }

    @Test fun theWindowExtendsBeforeAndAfterTheColors() {
        assertArrayEquals(intArrayOf(0, red, blue, 0), moodColumns(parts, 2u, -0.5, 1.5, 4))
    }

    @Test fun anEmptyListGivesClearColumns() {
        assertArrayEquals(IntArray(3), moodColumns(emptyList(), 2u, 0.0, 1.0, 3))
    }

    private val red = 0xFFFF0000.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val parts = listOf(
        MoodbarPart(0u, byteArrayOf(-1, 0, 0)),
        MoodbarPart(1u, byteArrayOf(0, 0, -1)),
    )
}
