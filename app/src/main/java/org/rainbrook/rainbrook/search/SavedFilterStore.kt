package org.rainbrook.rainbrook.search

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uniffi.musicindex_ffi.savedFilterCheck

interface SavedFilterValues {
    fun readText(): String?
    fun writeText(value: String)
    fun readPublicPlaylists(): Boolean
    fun writePublicPlaylists(value: Boolean)
    fun readShowExplicit(): Boolean = false
    fun writeShowExplicit(value: Boolean) = Unit
}

/**
 * Keeps the saved filter text and the value of the public playlists switch (ADR 0005), and the value of **Show explicit
 * content** (musicindex ADR 0164 R-EXPLICIT-2).
 */
class SavedFilterStore(private val values: SavedFilterValues) {
    private val textState = MutableStateFlow(values.readText() ?: "")
    val text: StateFlow<String> = textState.asStateFlow()

    private val publicPlaylistsState = MutableStateFlow(values.readPublicPlaylists())
    val publicPlaylists: StateFlow<Boolean> = publicPlaylistsState.asStateFlow()

    private val explicitState = MutableStateFlow(values.readShowExplicit())
    val showExplicit: StateFlow<Boolean> = explicitState.asStateFlow()

    fun setShowExplicit(on: Boolean) {
        values.writeShowExplicit(on)
        explicitState.value = on
    }

    fun setPublicPlaylists(on: Boolean) {
        values.writePublicPlaylists(on)
        publicPlaylistsState.value = on
    }

    /** Saves the text when the check gives no error. */
    fun save(value: String): Boolean {
        if (savedFilterCheck(value, "en").errors.isNotEmpty()) return false
        values.writeText(value)
        textState.value = value
        return true
    }

    companion object {
        fun create(context: Context): SavedFilterStore {
            val preferences = context.applicationContext.getSharedPreferences("saved_filter", Context.MODE_PRIVATE)
            return SavedFilterStore(object : SavedFilterValues {
                override fun readText(): String? = preferences.getString("text", null)
                override fun writeText(value: String) {
                    preferences.edit { putString("text", value) }
                }
                override fun readShowExplicit(): Boolean = preferences.getBoolean("show_explicit", false)
                override fun writeShowExplicit(value: Boolean) {
                    preferences.edit { putBoolean("show_explicit", value) }
                }
                override fun readPublicPlaylists(): Boolean = preferences.getBoolean("public_playlists", true)
                override fun writePublicPlaylists(value: Boolean) {
                    preferences.edit { putBoolean("public_playlists", value) }
                }
            })
        }
    }
}
