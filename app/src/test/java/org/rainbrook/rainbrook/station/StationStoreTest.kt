package org.rainbrook.rainbrook.station

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

internal class MemoryStationValues : StationValues {
    val values = mutableMapOf<String, String>()
    var writes = 0
    override fun read(key: String) = values[key]
    override fun write(json: String, selected: String?) {
        writes++
        values[StationStore.STATIONS] = json
        if (selected == null) values.remove(StationStore.SELECTED) else values[StationStore.SELECTED] = selected
    }
}

class StationStoreTest {
    @Test fun newInstallGetsEmptyListAndWritesNothing() {
        val values = MemoryStationValues()
        StationStore(values).load("https://node.example").use { list ->
            assertTrue(list.view().rows.isEmpty())
            assertNull(list.view().selected)
        }
        assertEquals(0, values.writes)
    }

    @Test fun unreadableTextGivesEmptyListAndKeepsStoredText() {
        val values = MemoryStationValues()
        values.values[StationStore.STATIONS] = "invalid"
        var reported = false
        StationStore(values) { reported = true }.load("https://node.example").use {
            assertTrue(it.view().rows.isEmpty())
            assertTrue(reported)
            assertEquals("invalid", values.values[StationStore.STATIONS])
            assertEquals(0, values.writes)
        }
    }
}
