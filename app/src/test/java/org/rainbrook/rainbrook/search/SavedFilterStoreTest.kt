package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test

class SavedFilterStoreTest {
    private class MemoryStore(initial: String? = null) : TextStore {
        val values = mutableMapOf<String, String>()
        var writes = 0
        init { if (initial != null) values["text"] = initial }
        override fun read(): String? = values["text"]
        override fun write(value: String) {
            values["text"] = value
            writes++
        }
    }

    @Test fun absentTextStartsEmptyAndSavedTextLoadsAtStart() {
        assertEquals("", SavedFilterStore(MemoryStore()).text.value)
        assertEquals("-host:wavlake.com", SavedFilterStore(MemoryStore("-host:wavlake.com")).text.value)
    }

    @Test fun errorsKeepThePreviousTextWithoutWriting() {
        val memory = MemoryStore("-host:wavlake.com")
        val store = SavedFilterStore(memory)
        val check = store.save("rain")
        assertFalse(check.errors.isEmpty())
        assertEquals(0, memory.writes)
        assertEquals("-host:wavlake.com", memory.read())
        assertEquals("-host:wavlake.com", store.text.value)
    }

    @Test fun validTextIsWrittenWithoutChangesAndCanBeCleared() {
        val memory = MemoryStore()
        val store = SavedFilterStore(memory)
        val text = "  -host:wavlake.com  "
        val check = store.save(text)
        assertTrue(check.errors.isEmpty())
        assertTrue(check.warnings.isEmpty())
        assertEquals(text, memory.read())
        assertEquals(text, store.text.value)
        assertTrue(store.save("").errors.isEmpty())
        assertEquals("", memory.read())
        assertEquals("", store.text.value)
        assertEquals(2, memory.writes)
    }

    @Test fun warningsPermitTheSave() {
        val memory = MemoryStore()
        val store = SavedFilterStore(memory)
        val check = store.save("-host:wavlake")
        assertTrue(check.errors.isEmpty())
        assertFalse(check.warnings.isEmpty())
        assertEquals("-host:wavlake", memory.read())
        assertEquals("-host:wavlake", store.text.value)
    }
}
