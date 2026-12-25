package org.rainbrook.rainbrook.library

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryViewStoreTest {
    private val context = RuntimeEnvironment.getApplication()
    private val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
    private val rows = mapOf(LibrarySegment.Releases to LibraryLayout.Rows, LibrarySegment.Artists to LibraryLayout.Rows,
        LibrarySegment.Tracks to LibraryLayout.Rows, LibrarySegment.Playlists to LibraryLayout.Rows)

    @Test fun aNewStoreGivesTheKeptLayoutOfEachList() {
        preferences.edit().clear().commit()
        assertEquals(rows, LibraryViewStore(context).read())
        for ((segment, key) in listOf(LibrarySegment.Releases to "releases", LibrarySegment.Artists to "artists",
            LibrarySegment.Tracks to "tracks", LibrarySegment.Playlists to "playlists")) {
            val layouts = rows + (segment to LibraryLayout.Tiles)
            LibraryViewStore(context).set(layouts)
            assertEquals("tiles", preferences.getString("rainbrook.library.view.$key", null))
            assertEquals(layouts, LibraryViewStore(context).read())
        }
    }

    @Test fun anUnknownValueGivesRows() {
        preferences.edit().clear().putString("rainbrook.library.view.playlists", "unknown")
            .putInt("rainbrook.library.view.tracks", 1).commit()
        assertEquals(rows, LibraryViewStore(context).read())
    }
}
