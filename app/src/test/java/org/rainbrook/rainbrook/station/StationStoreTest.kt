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
    @Test fun migrationWritesBothEarlierStationsOnceAndReadsThemWithoutLoss() {
        val values = MemoryStationValues()
        StationStore(values).load("https://node.example").use { list ->
            assertEquals(1, values.writes)
            assertEquals("heycitizen", list.view().selected)
            assertEquals(listOf("heycitizen", "heycitizens-test-radio"), list.view().rows.map { it.id })
            assertEquals(listOf("HeyCitizen", "HeyCitizen Test Radio"), list.view().rows.map { it.name })
            assertEquals(listOf("https://bastone.heycitizen.xyz/stream",
                "https://radio.heycitizen.xyz/hls/heycitizens_test_radio/live.m3u8"), list.view().rows.map { it.candidates.flatMap { c -> c.sources }.single() })
            assertEquals(listOf("https://api.musicindex.org/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w",
                "https://api.musicindex.org/v1/liveitems/Nx7Pcae5FVqzwZtMDZiXFw"), list.view().rows.map { it.trackInfo })
            assertTrue(list.view().rows.all { it.kind == StationKind.Typed })
            StationStore(values).load("https://node.example").use { again ->
                assertEquals(list.view(), again.view())
                assertEquals(list.toJson(), again.toJson())
                assertEquals(1, values.writes)
            }
        }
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

    @Test fun storedEmptyListDoesNotMigrateAgain() {
        val values = MemoryStationValues()
        values.values[StationStore.STATIONS] = "[]"
        StationStore(values).load("https://node.example").use { assertTrue(it.view().rows.isEmpty()) }
        assertEquals(0, values.writes)
    }
}
