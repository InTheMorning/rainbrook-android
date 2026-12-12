package org.rainbrook.rainbrook.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.*

class PrivateLibraryRowsTest {
    @Test fun privateSourcesSelectStoredPagesAndPrivateCovers() {
        LibraryModel().use { library ->
            library.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes(), null))
            val release = library.view().releases.single()
            val track = release.tracks.single()
            assertEquals(Page.PrivateRelease(release.feedGuid, release.title), libraryReleasePage(release.feedGuid, release.title))
            assertEquals(CoverSource.PrivateFeed, keyCoverSource(release.feedGuid))
            assertEquals(CoverSource.PrivateFeed, keyCoverSource(track.feedGuid))
            assertEquals("Private", privateReleaseRow(release).mark)
            assertEquals("Private", privateTrackRow(track).mark)
        }
    }

    @Test fun indexKeysKeepIndexCoversAndRoutes() {
        LibraryModel().use { library ->
            library.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes(), null))
            val release = library.view().releases.single()
            assertEquals(CoverSource.Index, keyCoverSource(null))
            assertEquals(Page.Release("feed", "Release"), libraryReleasePage("feed", "Release"))
            assertNotEquals(Page.Release(release.feedGuid, release.title), libraryReleasePage(release.feedGuid, release.title))
        }
    }
}
