package org.rainbrook.rainbrook.library

import android.content.Context
import androidx.core.content.edit
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import uniffi.musicindex_ffi.ListLayout
import uniffi.musicindex_ffi.ListSelections
import uniffi.musicindex_ffi.ListSort
import uniffi.musicindex_ffi.PhoneList
import uniffi.musicindex_ffi.readListSelections

/** Keeps the layout of each Library list through a cold start (ADR 0013 R-NAV-13 item 4). */
class LibraryViewStore(context: Context) {
    private val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)

    /** A missing value or an unknown value gives Rows (ADR 0013 R-NAV-13 item 5). */
    fun read(): Map<LibrarySegment, LibraryLayout> = LibrarySegment.entries.filter { it.list != null }.associateWith {
        if (preferences.all[key(it)] == TILES) LibraryLayout.Tiles else LibraryLayout.Rows
    }

    fun set(layouts: Map<LibrarySegment, LibraryLayout>) = preferences.edit {
        layouts.forEach { (segment, layout) ->
            putString(key(segment), if (layout == LibraryLayout.Tiles) TILES else ROWS)
        }
    }

    private fun key(segment: LibrarySegment) = "rainbrook.library.view.${segment.name.lowercase()}"

    private companion object {
        const val TILES = "tiles"
        const val ROWS = "rows"
    }
}

class ListSelectionsStore(context: Context) {
    private val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(readListSelections(
        (preferences.all[KEY] as? String)?.let { value ->
            runCatching { Base64.decode(value, Base64.NO_WRAP) }.getOrNull()
        }, ListLayout.ROWS))
    val selections = state.asStateFlow()

    fun sort(list: PhoneList, sort: ListSort) = update { it.selectSort(list, sort) }
    fun layout(list: PhoneList, layout: ListLayout) = update { it.selectLayout(list, layout) }

    @Synchronized
    private fun update(select: (ListSelections) -> ListSelections) {
        val current = state.value
        val next = select(current)
        val bytes = next.write()
        if (bytes.contentEquals(current.write())) return
        preferences.edit { putString(KEY, Base64.encodeToString(bytes, Base64.NO_WRAP)) }
        state.value = next
    }

    private companion object {
        const val KEY = "rainbrook.listSelections"
    }
}

internal fun defaultListSelections() = MutableStateFlow(readListSelections(null, ListLayout.ROWS))
