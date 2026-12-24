package org.rainbrook.rainbrook.library

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class LibraryItemTest {
    @Test fun onlyReleaseAndTrackRowsHaveLibraryItems() {
        val release = SearchListRowTarget.Release("f", "Release")
        val playlist = SearchListRowTarget.Playlist("p", "Playlist")
        val targets = listOf(release, playlist, SearchListRowTarget.ArtistPublisher("a", "Artist"),
            SearchListRowTarget.Search("Artist"), SearchListRowTarget.Curator("c", "Curator"), SearchListRowTarget.ArtistName("name:a", "A"))
        for (entity in SearchRowEntity.entries) for (target in targets) {
            val row = SearchListRow(false, "id", entity, "t", "f", null, "Title", null, RowDotColor.TRACK, false,
                null, null, false, null, null, null, target)
            val expected = when (entity) {
                SearchRowEntity.TRACK -> LibraryItem.Track("f", "t")
                SearchRowEntity.FEED -> if (target == release) LibraryItem.Release("f") else null
                else -> null
            }
            assertEquals(expected, row.libraryItem())
            val withoutFeed = row.copy(feedGuid = null).libraryItem()
            assertEquals(if (entity == SearchRowEntity.TRACK) null else expected, withoutFeed)
        }
    }

    @Test fun membershipUsesTrackGuidAcrossFeeds() {
        val saved = SavedItems(setOf("release"), setOf("release-track", "single"))
        assertEquals(LibraryItemState.InLibrary, saved.state(LibraryItem.Release("release")))
        assertEquals(LibraryItemState.InLibrary, saved.state(LibraryItem.Track("release", "release-track")))
        assertEquals(LibraryItemState.InLibrary, saved.state(LibraryItem.Track("other", "single")))
        assertEquals(LibraryItemState.NotInLibrary, saved.state(LibraryItem.Track("release", "missing")))
        assertEquals(LibraryItemState.NotInLibrary, saved.state(LibraryItem.Release("other")))
    }
}
