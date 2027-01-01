package org.rainbrook.rainbrook.navigation

import org.junit.Assert.*
import org.junit.Test

class NavStateTest {
    @Test fun aboutLicenseAndDetailRoutesRestoreAndBackReturnsToEachPage() {
        val root = NavState().select(Destination.Settings).state
        val about = root.push(Page.About)
        val licenses = about.push(Page.Licenses)
        val detail = licenses.push(Page.LicenseDetail(3))
        assertEquals(detail, NavState.decode(detail.encode()))
        assertEquals(licenses, detail.back().state)
        assertEquals(about, licenses.back().state)
        assertEquals(root, about.back().state)
    }

    @Test fun privateReleaseRestoresWithoutAnIndexRoute() {
        val state = NavState().select(Destination.Library).state.push(Page.PrivateRelease("stored-feed", "Example show"))
        assertEquals(state, NavState.decode(state.encode()))
        assertEquals(Page.PrivateRelease("stored-feed", "Example show"), NavState.decode(state.encode()).stacks.getValue(Destination.Library).last())
    }

    @Test fun startStateHasFourOrderedRoots() {
        val state = NavState()
        assertEquals(listOf(Destination.Live, Destination.Library, Destination.Settings, Destination.Search), Destination.entries)
        assertEquals(Destination.Live, Destination.start)
        assertEquals(Destination.start, state.selected)
        Destination.entries.forEach { assertEquals(listOf(Page.Root(it)), state.stacks[it]) }
        assertEquals(listOf(Page.Root(Destination.Live)), state.visibleEntries())
    }

    @Test fun destinationChangesKeepAllStacks() {
        var state = NavState()
        Destination.entries.forEach { destination ->
            state = state.select(destination).state.push(
                if (destination == Destination.Settings) Page.Diagnostics else Page.Release(destination.name, destination.name),
            )
        }
        val original = state
        Destination.entries.forEach { destination ->
            state = state.select(destination).state
            assertEquals(original.stacks, state.stacks)
        }
        assertEquals(original, state)
        assertEquals(state.stacks.getValue(Destination.Live) + state.stacks.getValue(Destination.Search), state.visibleEntries())
    }

    @Test fun notificationsOpensInSettingsAndSurvivesSavedNavigation() {
        val live = NavState().push(Page.StationEditor(null))
        val opened = live.openNotifications()
        assertEquals(Destination.Settings, opened.selected)
        assertEquals(Page.Notifications, opened.stacks.getValue(Destination.Settings).last())
        assertEquals(live.stacks.getValue(Destination.Live), opened.stacks.getValue(Destination.Live))
        assertTrue("notifications" in opened.encode())
        assertEquals(opened, NavState.decode(opened.encode()))
        assertEquals(opened, opened.openNotifications())
    }

    @Test fun openWalletClosesThePlayerAndPushesTheWalletOneTimeOnTheSettingsStack() {
        val start = NavState().select(Destination.Settings).state.push(Page.Diagnostics)
            .select(Destination.Library).state.openPlayer()
        val opened = start.openWallet()
        assertEquals(Destination.Settings, opened.selected)
        assertEquals(false, opened.playerOpen)
        assertEquals(listOf(Page.Root(Destination.Settings), Page.Diagnostics, Page.Wallet), opened.stacks.getValue(Destination.Settings))
        assertEquals(start.stacks - Destination.Settings, opened.stacks - Destination.Settings)
        assertEquals(opened, opened.openPlayer().openWallet())
    }

    @Test fun undoReturnsToTheExistingPlaylistById() {
        val playlist = Page.PersonalPlaylist("list", "Favorites")
        val detail = Page.Release("release", "Release")
        val before = NavState().select(Destination.Library).state.push(playlist).push(detail)
            .select(Destination.Search).state.openPlayer()
        val result = before.openRestoredPlaylist(playlist.copy(name = "New name"))
        assertEquals(listOf(Page.Root(Destination.Library), playlist), result.state.stacks.getValue(Destination.Library))
        assertEquals(listOf(detail), result.closedPages)
        assertEquals(Destination.Library, result.state.selected)
        assertFalse(result.state.playerOpen)
    }

    @Test fun reselectClosesPagesThenScrollsToTop() {
        Destination.entries.forEach { destination ->
            val first = if (destination == Destination.Settings) Page.Diagnostics else Page.Release("f", "Release")
            val second = Page.ArtistPublisher("a", "Artist")
            val root = NavState().select(destination).state
            val original = root.push(first).push(second)
            val result = original.select(destination)
            assertEquals(root, result.state)
            assertEquals(listOf(second, first), result.closedPages)
            assertTrue(result.effects.isEmpty())
            assertEquals(3, original.stacks.getValue(destination).size)
            val again = result.state.select(destination)
            assertEquals(listOf(NavEffect.ScrollToTop(destination)), again.effects)
            assertTrue(again.closedPages.isEmpty())
        }
    }

    @Test fun backClosesPlayerThenPagesThenReturnsHome() {
        val first = Page.Release("f", "Release")
        val second = Page.ArtistPublisher("a", "Artist")
        val base = NavState().select(Destination.Search).state.push(first).push(second)
        var result = base.openPlayer().back()
        assertTrue(result.handled)
        assertEquals(base, result.state)
        assertTrue(result.closedPages.isEmpty())
        result = result.state.back()
        assertEquals(listOf(second), result.closedPages)
        assertEquals(listOf(Page.Root(Destination.Search), first), result.state.stacks[Destination.Search])
        result = result.state.back()
        assertEquals(listOf(first), result.closedPages)
        assertEquals(listOf(Page.Root(Destination.Search)), result.state.stacks[Destination.Search])
        val searchRoot = result.state
        result = searchRoot.back()
        assertTrue(result.handled)
        assertEquals(Destination.Live, result.state.selected)
        assertEquals(searchRoot.stacks, result.state.stacks)
        val home = result.state
        result = home.back()
        assertFalse(result.handled)
        assertEquals(home, result.state)
        assertTrue(result.closedPages.isEmpty())
    }

    @Test fun backClosesDiagnosticsThenReturnsHome() {
        val root = NavState().select(Destination.Settings).state
        var result = root.push(Page.Diagnostics).back()
        assertTrue(result.handled)
        assertEquals(listOf(Page.Diagnostics), result.closedPages)
        assertEquals(root, result.state)
        result = result.state.back()
        assertTrue(result.handled)
        assertEquals(Destination.Live, result.state.selected)
        assertEquals(root.stacks, result.state.stacks)
        assertTrue(result.closedPages.isEmpty())
    }

    @Test fun savedStateRestoresAllStacksAndPlayer() {
        val state = NavState().push(Page.Release("f", "Release"))
            .select(Destination.Settings).state.push(Page.Diagnostics)
            .select(Destination.Search).state.push(Page.Curator("c", "Curator")).openPlayer()
        assertEquals("nav3", state.encode().first())
        assertEquals(state, NavState.decode(state.encode()))
        assertEquals(NavState(), NavState.decode(emptyList()))
        assertEquals(NavState(), NavState.decode(listOf("unknown")))
        assertEquals(NavState(), NavState.decode(state.encode().toMutableList().also { it[0] = "nav2" }))
        assertEquals(NavState(), NavState.decode(listOf("nav2", "Live", "false", "1", "root", "Live",
            "1", "root", "Library", "1", "root", "Playlists", "1", "root", "Search", "0")))
        val rootState = NavState().select(Destination.Settings).state.push(Page.Diagnostics).openPlayer()
        rootState.encode().indices.forEach { index ->
            val invalid = rootState.encode().toMutableList().also { it[index] = "unknown" }
            assertEquals(NavState(), NavState.decode(invalid))
        }
        assertEquals(NavState(), NavState.decode(state.encode() + "extra"))
        assertEquals(NavState(), NavState.decode(state.encode().dropLast(1)))
        assertEquals(NavState(), NavState.decode(rootState.encode().toMutableList().also { it[3] = "0" }))
        assertEquals(NavState(), NavState.decode(rootState.encode().toMutableList().also { it[5] = "Search" }))
    }

    @Test fun entityPagesRestoreArbitraryTitles() {
        listOf("a,b", "line\nbreak", "").forEach { title ->
            val pages = listOf(Page.Release("f", title), Page.Playlist("p", title), Page.PersonalPlaylist("personal", title),
                Page.Curator("c", title), Page.ArtistPublisher("a", title), Page.ArtistName(title, title),
                Page.Podcast("s", null, title), Page.Podcast("s", "e", title),
                Page.Singles("singles:a", title), Page.ArtistPublisher("a", title).atSingles(), Page.ArtistName(title, title).atSingles())
            val original = pages.fold(NavState().select(Destination.Search).state) { state, page -> state.push(page) }
            assertEquals(original, NavState.decode(original.encode()))
            assertEquals(pages, original.stacks.getValue(Destination.Search).drop(1))
        }
    }

    @Test fun libraryActionPagesRestoreAndReturnToLibrary() {
        listOf(Page.AddPrivateFeed to "addPrivateFeed", Page.NewPlaylist to "newPlaylist").forEach { (page, tag) ->
            val root = NavState().select(Destination.Library).state
            val state = root.push(page)
            assertTrue(tag in state.encode())
            assertEquals(listOf(Page.Root(Destination.Library), page), state.stacks[Destination.Library])
            assertEquals(state, NavState.decode(state.encode()))
            assertEquals(root, NavState.decode(state.encode()).back().state)
            val away = state.select(Destination.Search).state
            assertEquals(state, NavState.decode(away.encode()).select(Destination.Library).state)
        }
    }

    @Test fun savedFilterPageRestoresAndReturnsToSettings() {
        val root = NavState().select(Destination.Settings).state
        val state = root.push(Page.SavedFilter)
        assertTrue("savedFilter" in state.encode())
        assertEquals(state, NavState.decode(state.encode()))
        assertEquals(root, NavState.decode(state.encode()).back().state)
    }

    @Test fun settingsRootHasFourGroups() {
        assertEquals(
            listOf(
                listOf(Page.LibrarySettings, Page.Playback, Page.SavedFilter),
                listOf(Page.Notifications),
                listOf(Page.Wallet, Page.Boosts),
                listOf(Page.Node, Page.Diagnostics),
                listOf(Page.About),
            ),
            SettingsRows.groups,
        )
    }

    @Test fun nodePageRestoresAndReturnsToSettings() {
        val root = NavState().select(Destination.Settings).state
        val state = root.push(Page.Node)
        assertTrue("node" in state.encode())
        assertEquals(state, NavState.decode(state.encode()))
        assertEquals(root, NavState.decode(state.encode()).back().state)
    }

    @Test fun librarySettingsRestoresWithItsRouteKey() {
        val root = NavState().select(Destination.Settings).state
        val state = root.push(Page.LibrarySettings)
        val saved = state.encode()
        assertTrue("librarySettings" in saved)
        val restored = NavState.decode(saved)
        assertEquals(state, restored)
        assertEquals(root, restored.back().state)
    }
    @Test fun playbackPagesRestoreAndBackReturnsThroughDiagnostics() {
        val root = NavState().select(Destination.Settings).state
        val playback = root.push(Page.Playback)
        assertEquals(playback, NavState.decode(playback.encode()))
        assertEquals(root, playback.back().state)
        val diagnostics = root.push(Page.Diagnostics)
        val log = diagnostics.push(Page.PlaybackLog)
        assertEquals(log, NavState.decode(log.encode()))
        assertEquals(diagnostics, log.back().state)
    }

    @Test fun stationEditorKeepsTheLiveStackAndSavedId() {
        val editor = Page.StationEditor("station")
        val opened = NavState().push(editor)
        val restored = NavState.decode(opened.encode())
        assertEquals(opened, restored)
        assertEquals(listOf(Page.Root(Destination.Live), editor), restored.stacks.getValue(Destination.Live))
        assertEquals(NavState(), restored.back().state)
        val add = NavState().push(Page.StationEditor(null))
        assertEquals(add, NavState.decode(add.encode()))
    }

    @Test fun boostPagesKeepTheirRouteKeys() {
        val state = NavState().select(Destination.Settings).state.push(Page.Boosts).push(Page.AutoBoost)
        assertEquals(state, NavState.decode(state.encode()))
    }

    @Test fun boostHistoryRestoresWithItsRouteKey() {
        val boosts = NavState().select(Destination.Settings).state.push(Page.Boosts)
        val history = boosts.push(Page.BoostHistory)
        assertTrue("boostHistory" in history.encode())
        assertEquals(history, NavState.decode(history.encode()))
        assertEquals(boosts, NavState.decode(history.encode()).back().state)
    }

    // Rainbrook ADR 0029 Decision 3: a Play with no selected station shows the Live root.
    @Test fun openLiveShowsTheLiveRootAndClosesItsPages() {
        val editor = Page.StationEditor(null)
        val release = Page.Release("feed", "Release")
        val state = NavState().push(editor).select(Destination.Library).state.push(release).openPlayer()
        val result = state.openLive()
        assertEquals(Destination.Live, result.state.selected)
        assertFalse(result.state.playerOpen)
        assertEquals(listOf(Page.Root(Destination.Live)), result.state.visibleEntries())
        assertEquals(listOf<Any>(editor), result.closedPages)
        assertEquals(release, result.state.stacks.getValue(Destination.Library).last())
    }
}
