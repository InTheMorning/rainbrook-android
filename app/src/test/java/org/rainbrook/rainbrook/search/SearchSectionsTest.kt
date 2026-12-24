package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.*

class SearchSectionsTest {
    private fun row(id: String, entity: SearchRowEntity, dot: RowDotColor) = SearchListRow(false,
        id = id, entity = entity, entityId = id, feedGuid = "feed:$id", feedTitle = null,
        title = id, typeWord = null, dot = dot, hollow = false, subtitle = null,
        subtitleIsFallback = false, imageUrl = null, pubDate = null, durationSecs = null,
        target = SearchListRowTarget.Release("feed:$id", id),
    )

    private val releases = listOf(row("release", SearchRowEntity.FEED, RowDotColor.FEED))
    private val tracks = listOf(row("track", SearchRowEntity.TRACK, RowDotColor.TRACK))
    private val publishers = listOf(row("publisher", SearchRowEntity.PUBLISHER, RowDotColor.ARTIST))
    private val all = SearchListAllView(false, FilterState.Off, releases, tracks, publishers, null, null)

    @Test fun libraryPrecedesReleasesTracksAndPublishers() {
        val library = LibraryModel().use { model ->
            model.update(LibraryEvent.Load(java.io.File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
            model.update(LibraryEvent.Search(model.view("en").releases.first().title))
            model.view("en").lists.search
        }
        assertTrue(library.isNotEmpty())
        assertEquals(listOf(
            AllSection.Library(library),
            AllSection.Index(R.string.scope_releases, releases),
            AllSection.Index(R.string.scope_tracks, tracks),
            AllSection.Index(R.string.group_publishers, publishers),
        ), allSections(library, all))
    }

    @Test fun absentLibraryKeepsOnlyIndexSections() {
        assertEquals(listOf(
            AllSection.Index(R.string.scope_releases, releases),
            AllSection.Index(R.string.scope_tracks, tracks),
            AllSection.Index(R.string.group_publishers, publishers),
        ), allSections(emptyList(), all))
    }

    /** musicindex ADR 0149 R-PODSEARCH-1 item 3 and R-PODSEARCH-2 item 1. */
    @Test fun podcastsFollowTheMusicSectionsAndAreAbsentWithNoScope() {
        val podcasts = listOf(row("show", SearchRowEntity.FEED, RowDotColor.FEED))
        assertEquals(listOf(
            AllSection.Index(R.string.scope_releases, releases),
            AllSection.Index(R.string.scope_tracks, tracks),
            AllSection.Index(R.string.group_publishers, publishers),
            AllSection.Index(R.string.scope_podcasts, podcasts),
        ), allSections(emptyList(), all.copy(podcasts = podcasts)))
        assertEquals(3, allSections(emptyList(), all.copy(podcasts = emptyList())).size)
        assertEquals(3, allSections(emptyList(), all.copy(podcasts = null)).size)
    }

    @Test fun emptySectionsAreOmitted() {
        assertTrue(allSections(emptyList(), SearchListAllView(false, FilterState.Off, emptyList(), emptyList(), emptyList(), null, null)).isEmpty())
        assertEquals(listOf(AllSection.Index(R.string.scope_tracks, tracks)),
            allSections(emptyList(), SearchListAllView(false, FilterState.Off, emptyList(), tracks, emptyList(), null, null)))
    }
}
