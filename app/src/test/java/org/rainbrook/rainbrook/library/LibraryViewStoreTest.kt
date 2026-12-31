package org.rainbrook.rainbrook.library

import android.content.Context
import android.util.Base64
import uniffi.musicindex_ffi.ListLayout
import uniffi.musicindex_ffi.ListSort
import uniffi.musicindex_ffi.PhoneList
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

    @Test fun aNewStoreReadsTheSortAndBrowseViewApartFromTheLibraryView() {
        preferences.edit().clear().commit()
        LibraryViewStore(context).set(rows + (LibrarySegment.Releases to LibraryLayout.Tiles))
        val store = ListSelectionsStore(context)
        assertEquals(ListLayout.ROWS, store.selections.value.layout(PhoneList.BROWSE_RELEASES))
        store.layout(PhoneList.BROWSE_RELEASES, ListLayout.TILES)
        store.sort(PhoneList.BROWSE_RELEASES, ListSort.OLDEST)
        LibraryViewStore(context).set(rows)
        val restored = ListSelectionsStore(context).selections.value
        assertEquals(ListLayout.TILES, restored.layout(PhoneList.BROWSE_RELEASES))
        assertEquals(ListSort.OLDEST, restored.sort(PhoneList.BROWSE_RELEASES))
        assertEquals(ListLayout.ROWS, restored.layout(PhoneList.BROWSE_PODCASTS))
        assertEquals(LibraryLayout.Rows, LibraryViewStore(context).read()[LibrarySegment.Releases])
    }

    @Test fun unknownSelectionBytesGiveTheDefaults() {
        preferences.edit().clear().putString("rainbrook.listSelections",
            Base64.encodeToString(byteArrayOf(-1, 0, 9), Base64.NO_WRAP)).commit()
        val restored = ListSelectionsStore(context).selections.value
        assertEquals(ListSort.NEWEST, restored.sort(PhoneList.BROWSE_RELEASES))
        assertEquals(ListLayout.ROWS, restored.layout(PhoneList.BROWSE_RELEASES))
    }

    @Test fun anUnknownValueGivesRows() {
        preferences.edit().clear().putString("rainbrook.library.view.playlists", "unknown")
            .putInt("rainbrook.library.view.tracks", 1).commit()
        assertEquals(rows, LibraryViewStore(context).read())
    }
}
