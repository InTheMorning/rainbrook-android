package org.rainbrook.rainbrook.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.rainbrook.rainbrook.search.page
import uniffi.musicindex_ffi.QueuePage
import uniffi.musicindex_ffi.SearchListRowTarget

class ContextPageTest {
    @Test fun eachQueueContextOpensItsPage() {
        val title = "Context"
        val release = Page.Release("feed", title)
        val show = Page.Podcast("feed", null, title)
        val pages = mapOf(
            release to release,
            release.copy(trackGuid = "track") to release,
            show to show,
            show.copy(trackGuid = "episode") to show,
            Page.Playlist("feed", title) to Page.Playlist("feed", title),
            Page.Curator("feed", title) to Page.Curator("feed", title),
            Page.ArtistPublisher("feed", title, singles = true) to Page.ArtistPublisher("feed", title),
            Page.ArtistName("key", title) to Page.ArtistName("key", title),
            Page.PersonalPlaylist("one:two", title) to Page.PersonalPlaylist("one:two", title),
            Page.PrivateRelease("private:one:two", title) to Page.PrivateRelease("private:one:two", title),
            Page.LibraryShow("one:two", title) to Page.LibraryShow("one:two", title),
        )
        for ((source, expected) in pages) {
            val actual = when (val context = source.contextPage(title)) {
                is QueuePage.Target -> context.target.page()
                is QueuePage.App -> context.page(title)
                null -> null
            }
            assertEquals(expected, actual)
        }
        assertNull(Page.Root(Destination.Library).contextPage(title))
    }

    @Test fun anUnreadableAppValueGivesNoPage() {
        for (value in listOf("other:key", "playlist", "playlist:", "private:", "show:", "artist-singles:", "name-singles")) {
            assertNull(QueuePage.App(value).page("Context"))
        }
    }

    @Test fun aGroupOfSinglesOpensTheArtistPageAtItsSingles() {
        val publisher = SearchListRowTarget.ArtistPublisher("feed", "Ada").singlesContextPage() as QueuePage.App
        val name = SearchListRowTarget.ArtistName("ada:key", "Ada").singlesContextPage() as QueuePage.App
        assertEquals(Page.ArtistPublisher("feed", "Ada", singles = true), publisher.page("Ada"))
        assertEquals(Page.ArtistName("ada:key", "Ada", singles = true), name.page("Ada"))
        val release = SearchListRowTarget.Release("feed", "Album")
        assertEquals(QueuePage.Target(release), release.singlesContextPage())
    }

    @Test fun theSectionOfSinglesOpensAboveTheSameArtistPage() {
        val plain = Page.ArtistPublisher("feed", "Ada")
        val singles = plain.copy(singles = true)
        val atTop = NavState().push(plain).openPlayer()
        val opened = atTop.openPlayerPage(singles, context = true)
        assertEquals(atTop.stacks.getValue(atTop.selected) + singles, opened.stacks.getValue(opened.selected))
        val again = opened.openPlayer()
        assertEquals(again.stacks, again.openPlayerPage(singles.copy(name = "ADA"), context = true).stacks)
        assertEquals(again.stacks, again.openPlayerPage(plain, context = true).stacks)
    }

    @Test fun theSamePageClosesThePlayerWithoutAddingAnEntry() {
        val episode = Page.Podcast("feed", "episode", "Episode")
        val nav = NavState().select(Destination.Library).state.push(episode).openPlayer()
        val context = nav.openPlayerPage(Page.Podcast("feed", null, "Show"), context = true)
        val line = nav.openPlayerPage(episode.copy(title = "New episode title"))
        assertFalse(context.playerOpen)
        assertEquals(nav.stacks, context.stacks)
        assertEquals(context, line)
        val artist = NavState().push(Page.ArtistName("ada", "Ada")).openPlayer()
        assertEquals(artist.stacks, artist.openPlayerPage(Page.ArtistName("ada", "ADA")).stacks)
        val other = episode.copy(trackGuid = "other")
        assertEquals(nav.stacks.getValue(nav.selected) + other, nav.openPlayerPage(other).stacks.getValue(nav.selected))
    }
}
