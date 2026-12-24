package org.rainbrook.rainbrook.search

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uniffi.musicindex_ffi.SavedFilterCheck
import uniffi.musicindex_ffi.savedFilterCheck

/** The state of the saved filter page (ADR 0005 R-FILTER-2). */
data class SavedFilterEditorState(
    val text: String,
    val check: FilterCheckDisplay = FilterCheckDisplay.NONE,
) {
    fun feedback(language: String): SavedFilterCheck? = when (check) {
        FilterCheckDisplay.NONE -> null
        FilterCheckDisplay.ERRORS -> savedFilterCheck(text, language).copy(warnings = emptyList())
        FilterCheckDisplay.ALL -> savedFilterCheck(text, language)
    }
}

enum class FilterCheckDisplay { NONE, ERRORS, ALL }

/** Edits the saved filter text. The page saves on Done and when it closes. */
class SavedFilterEditor(private val store: SavedFilterStore) {
    private val stateFlow = MutableStateFlow(SavedFilterEditorState(store.text.value, FilterCheckDisplay.ERRORS))
    val state: StateFlow<SavedFilterEditorState> = stateFlow.asStateFlow()
    val savedText = store.text
    val publicPlaylists = store.publicPlaylists

    fun setPublicPlaylists(on: Boolean) = store.setPublicPlaylists(on)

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
        val saved = store.save(text)
        stateFlow.value = SavedFilterEditorState(text, FilterCheckDisplay.ALL)
        return saved
    }
}

/** The value at the end of the Settings row, or null for no saved text (R-FILTER-1 item 2). */
fun savedFilterRowValue(text: String): String? = text.trim().ifEmpty { null }
