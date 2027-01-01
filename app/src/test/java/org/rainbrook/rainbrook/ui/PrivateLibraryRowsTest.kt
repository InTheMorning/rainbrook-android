package org.rainbrook.rainbrook.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.*

class PrivateLibraryRowsTest {
    @Test fun privateSourcesSelectStoredPagesAndPrivateCovers() {
        LibraryModel().use { library ->
            library.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes(), null))
            val release = library.view("en").releases.single()
            val track = release.tracks.single()
            assertEquals(Page.PrivateRelease(release.feedGuid, release.title), libraryReleasePage(release.feedGuid, release.title, release.group))
            assertEquals(CoverSource.PrivateFeed, keyCoverSource(release.feedGuid))
            assertEquals(CoverSource.PrivateFeed, keyCoverSource(track.feedGuid))
            assertEquals("Private", privateReleaseRow(release, "en").mark)
            assertEquals("Private", privateTrackRow(track, "en").mark)
        }
    }

    @Test fun aSavedPrivateTrackOpensOnlyWhileTheFeedHasStoredTracks() {
        LibraryModel().use { source ->
            source.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes(), null))
            val track = source.view("en").allTracks.single()
            LibraryModel().use { library ->
                assertNull(libraryTrackPage(track, library.view("en")))
                library.update(LibraryEvent.AddTrack(track))
                val view = library.view("en")
                assertTrue(view.releases.isEmpty())
                assertEquals(Page.PrivateRelease(track.feedGuid, track.releaseTitle), libraryTrackPage(track, view))
                assertEquals(listOf(track.trackGuid), privateReleaseTracks(view, track.feedGuid).map { it.trackGuid })
            }
        }
    }

    @Test fun artistDownloadTracksIncludeSingleTracksOfListedReleases() {
        LibraryModel().use { source ->
            source.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
            val track = source.view("en").allTracks.first()
            LibraryModel().use { library ->
                library.update(LibraryEvent.AddTrack(track))
                val view = library.view("en")
                assertTrue(view.releases.isEmpty())
                assertEquals(listOf(track.trackGuid), artistPageTracks(view, listOf(track.feedGuid)).map { it.trackGuid })
                assertTrue(artistPageTracks(view, listOf("other-feed")).isEmpty())
            }
        }
    }

    /** Podcast search task 003 step 4: a Library show of the group podcast opens the podcast page. */
    @Test fun libraryPodcastReleaseOpensThePodcastPage() {
        assertEquals(Page.Podcast("show", null, "Show"), libraryReleasePage("show", "Show", MediumGroup.PODCAST))
        assertEquals(Page.Release("show", "Show"), libraryReleasePage("show", "Show", MediumGroup.MUSIC))
    }

    @Test fun indexKeysKeepIndexCoversAndRoutes() {
        LibraryModel().use { library ->
            library.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes(), null))
            val release = library.view("en").releases.single()
            assertEquals(CoverSource.Index, keyCoverSource(null))
            assertEquals(Page.Release("feed", "Release"), libraryReleasePage("feed", "Release", MediumGroup.MUSIC))
            assertNotEquals(Page.Release(release.feedGuid, release.title), libraryReleasePage(release.feedGuid, release.title, release.group))
        }
    }

    /** musicindex ADR 0180 R-CLIENT-3 item 1: the crate gives the credit of a stored track with no artist. */
    @Test fun aStoredTrackWithNoArtistShowsTheCreditOfTheCrate() {
        LibraryModel().use { library ->
            library.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes(), null))
            val track = library.view("en").releases.single().tracks.single()
            val song = track.copy(group = MediumGroup.MUSIC, medium = "music", artist = "")
            fun credit(track: LibraryTrack, list: RowList) =
                track.lines(list, "en").flatMap { it.parts }.filterIsInstance<RowPart.Credit>().singleOrNull()
            assertEquals(RowPart.Credit("Unknown artist", true), credit(song, RowList.LibraryTracks))
            assertEquals(RowPart.Credit("Ada", false), credit(song.copy(artist = "Ada"), RowList.LibraryTracks))
            assertNull(credit(song.copy(group = MediumGroup.PODCAST), RowList.LibraryEpisodes))
        }
    }
}
