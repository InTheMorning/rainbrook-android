package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.library.LibraryItem
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.TrackRowAction

class RemovalSymbolTest {
    private val rule = "musicindex ADR 0154 R-SLIDEICON-1"

    @Test fun eachRemovalHasTheSpecifiedDrawableOrTextOnly() {
        val expected = mapOf(
            Removal.PLAYLIST to R.drawable.playlist_off,
            Removal.QUEUE to R.drawable.queue_off,
            Removal.LIBRARY to R.drawable.library_off,
            Removal.PRIVATE_ITEM to null,
            Removal.DOWNLOAD to R.drawable.file_download_off_default,
            Removal.DELETE_PLAYLIST to null,
            Removal.DELETE_STATION to null,
        )
        assertEquals(rule, expected.keys, Removal.entries.toSet())
        expected.forEach { (removal, drawable) ->
            assertEquals("$rule ($removal)", drawable, removal.drawable())
        }
    }

    @Test fun privateReleasesShowsAndTracksUseTextOnlyRemoval() {
        val privateKey = "private:00000000-0000-0000-0000-000000000003"
        val expected = mapOf(
            LibraryItem.Release("feed", MediumGroup.MUSIC) to Removal.LIBRARY,
            LibraryItem.Release("feed", MediumGroup.PODCAST) to Removal.LIBRARY,
            LibraryItem.Release(privateKey, MediumGroup.MUSIC) to Removal.PRIVATE_ITEM,
            LibraryItem.Release(privateKey, MediumGroup.PODCAST) to Removal.PRIVATE_ITEM,
            LibraryItem.Track(privateKey, "track") to Removal.PRIVATE_ITEM,
            LibraryItem.Track("feed", "track") to Removal.LIBRARY,
        )
        expected.forEach { (item, removal) ->
            assertEquals("$rule ($item)", removal, item.libraryRemoval())
        }
    }

    @Test fun trackRemovalsUseTheSameDrawable() {
        val expected = mapOf(
            TrackRowAction.REMOVE_FROM_PLAYLIST to Removal.PLAYLIST,
            TrackRowAction.REMOVE_FROM_UP_NEXT to Removal.QUEUE,
            TrackRowAction.REMOVE_FROM_LIBRARY to Removal.LIBRARY,
            TrackRowAction.REMOVE_DOWNLOAD to Removal.DOWNLOAD,
        )
        expected.forEach { (action, removal) ->
            assertEquals("$rule ($action)", removal.drawable(), action.glyph(privateItem = false).drawable)
            val privateRemoval = if (action == TrackRowAction.REMOVE_FROM_LIBRARY) Removal.PRIVATE_ITEM else removal
            assertEquals("$rule ($action)", privateRemoval.drawable(), action.glyph(privateItem = true).drawable)
        }
    }
}
