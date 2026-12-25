package org.rainbrook.rainbrook.cover

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BlurredCoverTest {
    @Test fun oneColorStaysTheSame() {
        val pixels = IntArray(60) { 0xFF2D7BFF.toInt() }
        blurLines(pixels, count = 3, length = 20, line = 20, step = 1)
        assertArrayEquals(IntArray(60) { 0xFF2D7BFF.toInt() }, pixels)
    }

    @Test fun anEdgeBecomesARampAndEachLineIsApart() {
        val black = 0xFF000000.toInt()
        val pixels = IntArray(40) { if (it in 10 until 20) -1 else black }
        blurLines(pixels, count = 2, length = 20, line = 20, step = 1)
        val red = pixels.map { it shr 16 and 0xFF }
        assertEquals(listOf(0, 28, 56, 85), red.subList(5, 9))
        assertEquals(255, red[19])
        assertEquals(List(20) { 0 }, red.subList(20, 40))
        assertEquals(List(40) { 0xFF }, pixels.map { it ushr 24 })
    }
}
