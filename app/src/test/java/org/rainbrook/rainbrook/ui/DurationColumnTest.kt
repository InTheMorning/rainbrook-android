package org.rainbrook.rainbrook.ui

import org.junit.Assert.*
import org.junit.Test

class DurationColumnTest {
    @Test fun durationColumnUsesLongestTimeAndMinimumWidth() {
        assertEquals("00:00", durationColumnText(listOf(185, 760, null)))
        assertEquals("00:00", durationColumnText(listOf(185)))
        assertEquals("0:00:00", durationColumnText(listOf(3700)))
        assertNull(durationColumnText(listOf(null, null)))
        assertNull(durationColumnText(emptyList()))
    }
}
