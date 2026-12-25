package org.rainbrook.rainbrook.search

import org.junit.Assert.assertEquals
import org.junit.Test
import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.SearchListRowTarget

class RowRouteTest {
    @Test fun mapsEveryTarget() {
        assertEquals(Page.Release("f", "title"), SearchListRowTarget.Release("f", "title").page())
        assertEquals(Page.Release("f", "track", "t"), SearchListRowTarget.Track("f", "t", "track").page())
        assertEquals(Page.Playlist("f", "title"), SearchListRowTarget.Playlist("f", "title").page())
        assertEquals(Page.Curator("f", "name"), SearchListRowTarget.Curator("f", "name").page())
        assertEquals(Page.ArtistPublisher("f", "name"), SearchListRowTarget.ArtistPublisher("f", "name").page())
        assertEquals(Page.ArtistName("k", "name"), SearchListRowTarget.ArtistName("k", "name").page())
        assertEquals(Page.Podcast("f", null, "show"), SearchListRowTarget.Show("f", "show").page())
        assertEquals(Page.Podcast("f", "t", "episode"), SearchListRowTarget.Episode("f", "t", "episode").page())
    }
    @Test fun searchTargetSubmitsQueryWithoutPage() {
        val target = SearchListRowTarget.Search("Late Rain")
        val pages = mutableListOf<Page>()
        val queries = mutableListOf<String>()
        target.open(pages::add, queries::add)
        org.junit.Assert.assertNull(target.page())
        assertEquals(emptyList<Page>(), pages)
        assertEquals(listOf("Late Rain"), queries)
    }
}
