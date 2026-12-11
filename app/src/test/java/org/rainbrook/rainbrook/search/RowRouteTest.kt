package org.rainbrook.rainbrook.search

import org.junit.Assert.assertEquals
import org.junit.Test
import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.SearchListRowTarget

class RowRouteTest {
    @Test fun mapsEveryTarget() {
        assertEquals(Page.Release("f", "title"), SearchListRowTarget.Release("f", "title").page())
        assertEquals(Page.Playlist("f", "title"), SearchListRowTarget.Playlist("f", "title").page())
        assertEquals(Page.Curator("f", "name"), SearchListRowTarget.Curator("f", "name").page())
        assertEquals(Page.ArtistPublisher("f", "name"), SearchListRowTarget.ArtistPublisher("f", "name").page())
        assertEquals(Page.ArtistName("k", "name"), SearchListRowTarget.ArtistName("k", "name").page())
    }
}
