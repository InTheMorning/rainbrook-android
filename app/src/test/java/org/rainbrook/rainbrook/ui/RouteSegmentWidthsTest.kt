package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// musicindex ADR 0082 R-ROUTES-1 item 6: a segment is at least 3 wide, and the gaps are 2 wide.
class RouteSegmentWidthsTest {
    @Test fun smallSegmentGetsTheMinimumAndTheRestSharesByFraction() {
        val widths = routeSegmentWidths(listOf(0.5, 0.49, 0.01), 160f, 2f, 3f)
        assertEquals(3f, widths[2], 0.001f)
        assertEquals(156f, widths.sum(), 0.001f)
        assertEquals(153f * 0.5f / 0.99f, widths[0], 0.001f)
        assertEquals(153f * 0.49f / 0.99f, widths[1], 0.001f)
    }

    @Test fun narrowBarSharesTheMinimumEqually() {
        val widths = routeSegmentWidths(listOf(0.98, 0.01, 0.01), 10f, 2f, 3f)
        assertEquals(6f, widths.sum(), 0.001f)
        widths.forEach { assertEquals(2f, it, 0.001f) }
    }

    @Test fun noSegmentGivesNoWidth() {
        assertEquals(emptyList<Float>(), routeSegmentWidths(emptyList(), 160f, 2f, 3f))
    }
}
