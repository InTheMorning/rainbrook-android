package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.savedFilterCheck

class SavedFilterEditorTest {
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

    @Test fun startStateHasSavedText() {
        val editor = SavedFilterEditor(SavedFilterStore(MemoryStore("-host:wavlake.com")))
        assertEquals(SavedFilterEditorState("-host:wavlake.com", FilterCheckDisplay.ERRORS), editor.state.value)
    }

    @Test fun invalidSavedTextShowsTheBindingErrorsAndKeepsTheRowValue() {
        val invalid = "foo:bar -kind:nonsense"
        val memory = MemoryStore(invalid)
        val editor = SavedFilterEditor(SavedFilterStore(memory))
        val errors = savedFilterCheck(invalid, "en").errors
        assertTrue(errors.isNotEmpty())
        assertEquals(SavedFilterEditorState(invalid, FilterCheckDisplay.ERRORS), editor.state.value)
        assertEquals(errors, editor.state.value.feedback("en")?.errors)
        assertEquals(invalid, savedFilterRowValue(invalid))
        assertFalse(editor.save())
        assertEquals(invalid, memory.read())
        assertEquals(0, memory.writes)
    }

    @Test fun validTextSavesWithoutErrorsOrWarnings() {
        val memory = MemoryStore()
        val store = SavedFilterStore(memory)
        val editor = SavedFilterEditor(store)
        editor.edit("-host:wavlake.com")
        assertTrue(editor.save())
        assertEquals("-host:wavlake.com", memory.read())
        assertEquals("-host:wavlake.com", store.text.value)
        assertEquals(SavedFilterEditorState("-host:wavlake.com", FilterCheckDisplay.ALL), editor.state.value)
        val check = requireNotNull(editor.state.value.feedback("en"))
        assertTrue(check.errors.isEmpty())
        assertTrue(check.warnings.isEmpty())
        editor.save()
        assertEquals(2, memory.writes)
    }

    @Test fun errorsKeepPreviousStoreTextAndTypedFieldText() {
        val memory = MemoryStore("-host:wavlake.com")
        val store = SavedFilterStore(memory)
        val editor = SavedFilterEditor(store)
        editor.edit("rain")
        assertFalse(editor.save())
        assertEquals(FilterCheckDisplay.ALL, editor.state.value.check)
        assertFalse(requireNotNull(editor.state.value.feedback("en")).errors.isEmpty())
        assertEquals("rain", editor.state.value.text)
        assertEquals("-host:wavlake.com", memory.read())
        assertEquals("-host:wavlake.com", store.text.value)
        assertEquals(0, memory.writes)
    }

    @Test fun warningsPermitSaveAndRemainVisible() {
        val memory = MemoryStore()
        val store = SavedFilterStore(memory)
        val editor = SavedFilterEditor(store)
        editor.edit("-host:wavlake")
        assertTrue(editor.save())
        assertEquals(FilterCheckDisplay.ALL, editor.state.value.check)
        assertTrue(requireNotNull(editor.state.value.feedback("en")).errors.isEmpty())
        assertFalse(requireNotNull(editor.state.value.feedback("en")).warnings.isEmpty())
        assertEquals("-host:wavlake", editor.state.value.text)
        assertEquals("-host:wavlake", memory.read())
        assertEquals("-host:wavlake", store.text.value)
    }

    @Test fun saveTrimsFieldAndStoredText() {
        val memory = MemoryStore()
        val editor = SavedFilterEditor(SavedFilterStore(memory))
        editor.edit("  -host:wavlake.com  ")
        editor.save()
        assertEquals(SavedFilterEditorState("-host:wavlake.com", FilterCheckDisplay.ALL), editor.state.value)
        assertEquals("-host:wavlake.com", memory.read())
    }

    @Test fun editRemovesShownErrorsAndWarnings() {
        val editor = SavedFilterEditor(SavedFilterStore(MemoryStore()))
        editor.edit("rain")
        editor.save()
        assertEquals(FilterCheckDisplay.ALL, editor.state.value.check)
        assertFalse(requireNotNull(editor.state.value.feedback("en")).errors.isEmpty())
        editor.edit("-host:wavlake")
        assertEquals(SavedFilterEditorState("-host:wavlake"), editor.state.value)
        editor.save()
        assertFalse(requireNotNull(editor.state.value.feedback("en")).warnings.isEmpty())
        editor.edit("-host:wavlake.com")
        assertEquals(SavedFilterEditorState("-host:wavlake.com"), editor.state.value)
    }

    @Test fun emptyTextClearsStoredFilter() {
        val memory = MemoryStore("-host:wavlake.com")
        val store = SavedFilterStore(memory)
        val editor = SavedFilterEditor(store)
        editor.edit("")
        editor.save()
        assertEquals(SavedFilterEditorState("", FilterCheckDisplay.ALL), editor.state.value)
        assertEquals("", memory.read())
        assertEquals("", store.text.value)
    }

    @Test fun rowValueIsNullForBlankTextAndTrimmedOtherwise() {
        assertNull(savedFilterRowValue(""))
        assertNull(savedFilterRowValue("  "))
        assertEquals("-host:wavlake.com", savedFilterRowValue("-host:wavlake.com"))
        assertEquals("-host:wavlake.com", savedFilterRowValue("  -host:wavlake.com  "))
    }
}
