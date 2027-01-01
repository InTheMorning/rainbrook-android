package org.rainbrook.rainbrook.page

import org.rainbrook.rainbrook.cover.CoverSource
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class PageScreenStateTest {
    @Test fun pendingRowsShowLoadingOnlyBeforeFailure() {
        val row = FeedPageRow(playBlock = null, feedGuid = null, trackGuid = null, id = 0u, title = "Track", titleIsFallback = false, artist = null, artistIsFallback = false,
            durationSecs = null, imageUrl = null, pending = true, item = null, queueIndex = null, isExplicit = false)
        val loading = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Loading,
            header = null, footer = null, release = null, rows = listOf(row), canPlay = false, isWithheld = false,
            explicitNote = null, hiddenCount = 0u, explicitUnknown = false).screenState(CoverSource.Index)
        assertTrue(loading.showsLoading(row))
        assertFalse(loading.copy(state = ListState.Failed("Failed", uniffi.musicindex_ffi.ReadFailure.ANSWER)).showsLoading(row))
        assertFalse(loading.showsLoading(row.copy(pending = false)))
    }

    @Test fun releaseAddFollowsTheBindingAndNotPlay() {
        val item = FeedPageItem(group = MediumGroup.MUSIC, feedGuid = "feed", trackGuid = "one", title = "One", artist = null,
            imageUrl = null, audioUrl = "https://audio.example/one.mp3", candidates = emptyList(), durationSecs = null,
            isExplicit = false, versions = emptyList())
        val loaded = FeedPageRow(playBlock = null, feedGuid = null, trackGuid = null, id = 0u, title = "One", titleIsFallback = false, artist = null, artistIsFallback = false,
            durationSecs = null, imageUrl = null, pending = false, item = item, queueIndex = 0u, isExplicit = item.isExplicit)
        val partial = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Idle,
            header = null, footer = null, release = null, rows = listOf(loaded), canPlay = true, isWithheld = false,
            explicitNote = null, hiddenCount = 0u, explicitUnknown = false)
        for (state in listOf(ListState.Loading, ListState.Paused(1uL), ListState.Failed("Failed", uniffi.musicindex_ffi.ReadFailure.ANSWER), ListState.Idle)) {
            val screen = partial.copy(state = state).screenState(CoverSource.Index)
            assertTrue(screen.canPlay)
            assertFalse(state.toString(), screen.canAddRelease)
        }
        assertTrue(partial.copy(canAddRelease = true).screenState(CoverSource.Index).canAddRelease)
    }

    @Test fun trackAddIsNotAvailableOnAFailedPage() {
        val view = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Loading,
            header = null, footer = null, release = null, rows = emptyList(), canPlay = false, isWithheld = false,
            explicitNote = null, hiddenCount = 0u, explicitUnknown = false)
        assertTrue(view.screenState(CoverSource.Index).canAddTrack)
        assertTrue(view.copy(state = ListState.Paused(1uL)).screenState(CoverSource.Index).canAddTrack)
        assertTrue(view.copy(state = ListState.Idle).screenState(CoverSource.Index).canAddTrack)
        assertFalse(view.copy(state = ListState.Failed("Failed", uniffi.musicindex_ffi.ReadFailure.ANSWER)).screenState(CoverSource.Index).canAddTrack)
    }

    @Test fun copiesBindingTextAndFallbacksWithoutPageRules() {
        val subtitle = PageSubtitle("An unusual fallback", true,
            link = SearchListRowTarget.Curator("curator", "Source name"))
        val header = FeedPageHeader(information = null, kind = PageKind.RELEASE, title = "Bound title", typeWord = "Unexpected type",
            metadataLine = null, description = null, subtitle = subtitle,
            imageUrl = "https://image.example", fundingLinks = listOf(RelaySupportLink("https://support.example", "Support", "Support")),
            actions = pageActions(kind = PageKind.RELEASE, group = MediumGroup.MUSIC, canPlay = false, hasFunding = true, hasInformation = false, trackCount = 0u, completeTracks = true,
                downloads = null, library = null, language = "en", privateFeed = false), isExplicit = false)
        val rows = listOf(FeedPageRow(playBlock = null, feedGuid = null, trackGuid = null, id = 9u, title = "Bound row", titleIsFallback = true,
            artist = "An unusual artist fallback", artistIsFallback = true, durationSecs = 89,
            imageUrl = "https://image.example/row", pending = false, item = null, queueIndex = null, isExplicit = false,
            lines = listOf(RowLine(null, listOf(RowPart.Credit("An unusual artist fallback", true), RowPart.Duration(89))))))
        val view = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE,
            state = ListState.Failed("Bound failure", uniffi.musicindex_ffi.ReadFailure.ANSWER), header = header, footer = null, release = null, rows = rows,
            canPlay = false, isWithheld = false, explicitNote = null, hiddenCount = 0u, explicitUnknown = false)
        val screen = view.screenState(CoverSource.Index)
        assertEquals(header, screen.header)
        assertEquals(subtitle, screen.header!!.subtitle)
        assertEquals("Unexpected type", screen.header.typeWord)
        assertEquals(rows, screen.rows)
        assertTrue(screen.rows.first().titleIsFallback)
        assertEquals(rows.first().lines, screen.rows.first().lines)
        assertEquals("An unusual artist fallback", screen.rows.first().artist)
        assertEquals(view.state, screen.state)
        assertEquals(view.canPlay, screen.canPlay)
        // musicindex ADR 0166 R-PAGEHEADER-1 item 3: the app shows only the items of ⋯ that it has.
        assertEquals(listOf(PageMenuItem.FOLLOW, PageMenuItem.AUTO_BOOST, PageMenuItem.REPORT), screen.menu)

        val withheldActions = PageActions(false, PagePlay.NONE, null, listOf(PageMenuItem.SHARE, PageMenuItem.REPORT), null, null, null)
        val withheld = view.copy(isWithheld = true, rows = emptyList(),
            header = header.copy(isExplicit = true, actions = withheldActions)).screenState(CoverSource.Index)
        assertEquals(withheldActions, withheld.actions(PageDownloads(true, emptyList()), "en"))
    }

    // Rainbrook ADR 0044 §The Library item 4: a Library release has its data with no network.
    @Test fun aStoredReleaseWithNoIndexAnswerHasThePlayAndDownloadEntries() {
        val release = storedRelease()
        val failed = noAnswer()
        assertNull(failed.releaseState(null, showExplicit = false, language = "en").header)

        val screen = failed.releaseState(release, showExplicit = false, language = "en")
        assertEquals("Stored album", screen.header?.title)
        assertEquals(failed.state, screen.state)
        assertTrue(screen.canPlay)
        val states = PageDownloads(true, screen.rows.map { PageTrackDownload(LibraryItemState.InLibrary, it.playBlock) })
        val actions = requireNotNull(screen.actions(states, "en", PageLibrary(inLibrary = true, canAdd = false)))
        val menu = PageMenu.shown(actions.menu)
        assertTrue(menu.toString(), menu.containsAll(listOf(PageMenuItem.PLAY_NEXT, PageMenuItem.ADD_TO_QUEUE,
            PageMenuItem.ADD_TO_PLAYLIST, PageMenuItem.DOWNLOAD, PageMenuItem.REMOVE_FROM_LIBRARY)))
        assertEquals(listOf("one", "two"), screen.queueFromStart()?.items?.map { it.trackGuid })
    }

    @Test fun aStoredReleaseWithEachTrackBlockedCannotPlay() {
        val release = storedRelease().let { it.copy(tracks = it.tracks.map { track -> track.copy(isExplicit = true) }) }
        val hidden = noAnswer().releaseState(release, showExplicit = false, language = "en")
        assertFalse(hidden.canPlay)
        assertNull(hidden.queueFromStart())
        val menu = requireNotNull(hidden.actions(PageDownloads(true, hidden.rows.map { PageTrackDownload(LibraryItemState.InLibrary, it.playBlock) }), "en")).menu
        assertFalse(PageMenuItem.ADD_TO_QUEUE in menu)
        assertTrue(noAnswer().releaseState(release, showExplicit = true, language = "en").canPlay)
    }

    @Test fun theIndexAnswerAndAWithheldPageReplaceTheStoredRelease() {
        val withheld = noAnswer().copy(isWithheld = true).releaseState(storedRelease(), showExplicit = false, language = "en")
        assertNull(withheld.header)
        assertTrue(withheld.rows.isEmpty())
        val stored = noAnswer().releaseState(storedRelease(), showExplicit = false, language = "en")
        val answer = noAnswer().copy(state = ListState.Idle, header = stored.header?.copy(title = "Index album"))
        val screen = answer.releaseState(storedRelease(), showExplicit = false, language = "en")
        assertEquals("Index album", screen.header?.title)
        assertFalse(screen.isStored)
    }

    private fun noAnswer() = FeedPageView(addReleaseReason = null, group = MediumGroup.MUSIC, kind = FeedPageKind.RELEASE, state = ListState.Failed("Failed", uniffi.musicindex_ffi.ReadFailure.ANSWER),
        header = null, footer = null, release = null, rows = emptyList(), canPlay = false, isWithheld = false,
        explicitNote = null, hiddenCount = 0u, explicitUnknown = false)

    private fun storedRelease(): LibraryRelease = LibraryModel().use { model ->
        model.update(LibraryEvent.Load(java.io.File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
        val release = model.view("en").releases.first()
        val track = release.tracks.first().copy(isExplicit = false)
        release.copy(title = "Stored album", tracks = listOf("one", "two").map { track.copy(trackGuid = it, title = it) })
    }
}
