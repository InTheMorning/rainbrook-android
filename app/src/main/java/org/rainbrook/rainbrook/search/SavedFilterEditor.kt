package org.rainbrook.rainbrook.search

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uniffi.musicindex_ffi.savedFilterCheck

/** The state of the saved filter page (ADR 0005 R-FILTER-2). */
data class SavedFilterEditorState(
    val text: String,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
)

/** Edits the saved filter text. The page saves on Done and when it closes. */
class SavedFilterEditor(private val store: SavedFilterStore) {
    private val stateFlow = MutableStateFlow(store.text.value.let { text ->
        val check = savedFilterCheck(text)
        SavedFilterEditorState(text, errors = check.errors)
    })
    val state: StateFlow<SavedFilterEditorState> = stateFlow.asStateFlow()

    /** Sets the field text and removes the shown errors and warnings (item 6). */
    fun edit(text: String) {
        stateFlow.value = SavedFilterEditorState(text)
    }

    /**
     * Trims and saves the text, then shows the errors and warnings of the check (items 3 to 5). Gives false when an
     * error keeps the previous text, so the page keeps the keyboard open (item 3).
     */
    fun save(): Boolean {
        val text = stateFlow.value.text.trim()
        val check = store.save(text)
        stateFlow.value = SavedFilterEditorState(text, check.errors, check.warnings)
        return check.errors.isEmpty()
    }
}

/** The value at the end of the Settings row, or null for no saved text (R-FILTER-1 item 2). */
fun savedFilterRowValue(text: String): String? = text.trim().ifEmpty { null }
