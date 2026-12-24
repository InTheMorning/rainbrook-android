package org.rainbrook.rainbrook.search

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uniffi.musicindex_ffi.savedFilterCheck

/** Keeps one text value. The app uses SharedPreferences, and the tests use a map. */
interface TextStore {
    fun read(): String?
    fun write(value: String)
}

/** Keeps the saved filter text (musicindex ADR 0128 R-QUERY-24). */
class SavedFilterStore(private val store: TextStore) {
    private val textState = MutableStateFlow(store.read() ?: "")
    val text: StateFlow<String> = textState.asStateFlow()

    /** Saves the text when the check gives no error. */
    fun save(value: String): Boolean {
        if (savedFilterCheck(value, "en").errors.isNotEmpty()) return false
        store.write(value)
        textState.value = value
        return true
    }

    companion object {
        /** The preferences file is saved_filter.xml with the string key text. */
        fun create(context: Context): SavedFilterStore {
            val preferences = context.applicationContext.getSharedPreferences("saved_filter", Context.MODE_PRIVATE)
            return SavedFilterStore(object : TextStore {
                override fun read(): String? = preferences.getString("text", null)
                override fun write(value: String) {
                    preferences.edit { putString("text", value) }
                }
            })
        }
    }
}
