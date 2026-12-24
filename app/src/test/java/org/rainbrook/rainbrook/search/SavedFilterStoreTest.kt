package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.savedFilterCheck

internal class MemorySavedFilterValues(initial: String? = null) : SavedFilterValues {
    private var text = initial
    private var publicPlaylists = true
    var writes = 0
        private set

    override fun readText() = text
    override fun writeText(value: String) {
        text = value
        writes++
    }
    override fun readPublicPlaylists() = publicPlaylists
    override fun writePublicPlaylists(value: Boolean) {
        publicPlaylists = value
    }
}

class SavedFilterStoreTest {
    @Test fun absentTextStartsEmptyAndSavedTextLoadsAtStart() {
        assertEquals("", SavedFilterStore(MemorySavedFilterValues()).text.value)
        assertEquals("-host:wavlake.com", SavedFilterStore(MemorySavedFilterValues("-host:wavlake.com")).text.value)
    }

    @Test fun errorsKeepThePreviousTextWithoutWriting() {
        val memory = MemorySavedFilterValues("-host:wavlake.com")
        val store = SavedFilterStore(memory)
        assertFalse(store.save("rain"))
        assertFalse(savedFilterCheck("rain", "en").errors.isEmpty())
        assertEquals(0, memory.writes)
        assertEquals("-host:wavlake.com", memory.readText())
        assertEquals("-host:wavlake.com", store.text.value)
    }

    @Test fun validTextIsWrittenWithoutChangesAndCanBeCleared() {
        val memory = MemorySavedFilterValues()
        val store = SavedFilterStore(memory)
        val text = "  -host:wavlake.com  "
        assertTrue(store.save(text))
        val check = savedFilterCheck(text, "en")
        assertTrue(check.errors.isEmpty())
        assertTrue(check.warnings.isEmpty())
        assertEquals(text, memory.readText())
        assertEquals(text, store.text.value)
        assertTrue(store.save(""))
        assertEquals("", memory.readText())
        assertEquals("", store.text.value)
        assertEquals(2, memory.writes)
    }

    @Test fun warningsPermitTheSave() {
        val memory = MemorySavedFilterValues()
        val store = SavedFilterStore(memory)
        assertTrue(store.save("-host:wavlake"))
        val check = savedFilterCheck("-host:wavlake", "en")
        assertTrue(check.errors.isEmpty())
        assertFalse(check.warnings.isEmpty())
        assertEquals("-host:wavlake", memory.readText())
        assertEquals("-host:wavlake", store.text.value)
    }
}
