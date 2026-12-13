package org.rainbrook.rainbrook.boost

import java.io.File
import java.util.concurrent.Executor
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uniffi.musicindex_ffi.*

class DailySongRecordStoreTest {
    @get:Rule val folder = TemporaryFolder(File("build").apply { mkdirs() })
    @Test fun missingFileGivesEmptyRecord() {
        val store = DailySongRecordStore(folder.root, Executor { it.run() })
        assertNull(store.read().day())
        assertEquals(0, JSONObject(store.read().write().toString(Charsets.UTF_8)).getJSONArray("identities").length())
    }

    @Test fun replaysSongRecordCasesThroughFileStore() {
        val store = DailySongRecordStore(folder.root, Executor { it.run() })
        var record = store.read()
        var reads = 0
        var roundtrips = 0
        caseSteps("song-record").forEach { step ->
            val event = step.getJSONObject("event")
            when (event.getString("op")) {
                "record_insert" -> record.insert(event.getString("identity"), event.getString("day"))
                "record_read" -> {
                    File(folder.root, DailySongRecordStore.FILE).writeText(event.getString("body"))
                    record = store.read()
                    reads++
                }
                "record_roundtrip" -> { store.write(record); record = store.read(); roundtrips++ }
                "record_contains" -> Unit
                else -> return@forEach
            }
            val expected = step.getJSONObject("expected")
            assertEquals(expected.optString("day").takeUnless { it == "null" || it.isEmpty() }, record.day())
            assertEquals(expected.getBoolean("contains"), record.contains(event.getString("identity"), event.getString("day")))
            val json = JSONObject(record.write().toString(Charsets.UTF_8))
            assertEquals(expected.getJSONObject("json").getJSONArray("identities").toString(), json.getJSONArray("identities").toString())
        }
        assertEquals(3, reads)
        assertEquals(1, roundtrips)
    }

    @Test fun fileWriteRunsOnTheGivenExecutor() {
        val pending = mutableListOf<Runnable>()
        val store = DailySongRecordStore(folder.root, Executor { pending.add(it) })
        val record = DailySongRecord()
        record.insert("feed item", "2026-12-13")
        store.write(record)
        assertFalse(File(folder.root, DailySongRecordStore.FILE).exists())
        assertEquals(1, pending.size)
        pending.single().run()
        assertTrue(store.read().contains("feed item", "2026-12-13"))
    }

}
