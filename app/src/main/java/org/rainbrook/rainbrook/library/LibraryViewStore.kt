package org.rainbrook.rainbrook.library

import android.content.Context
import androidx.core.content.edit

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
