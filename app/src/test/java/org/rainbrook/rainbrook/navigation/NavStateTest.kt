package org.rainbrook.rainbrook.navigation

import org.junit.Assert.*
import org.junit.Test

class NavStateTest {
    @Test fun startStateHasFourOrderedRoots() {
        val state = NavState()
        assertEquals(listOf(Destination.Live, Destination.Library, Destination.Playlists, Destination.Search), Destination.entries)
        assertEquals(Destination.Live, Destination.start)
        assertEquals(Destination.start, state.selected)
        Destination.entries.forEach { assertEquals(listOf(Page.Root(it)), state.stacks[it]) }
        assertEquals(listOf(Page.Root(Destination.Live)), state.visibleEntries())
    }

    @Test fun destinationChangesKeepAllStacks() {
        val original = NavState().push(Page.Root(Destination.Library))
        val search = original.select(Destination.Search).state.push(Page.Root(Destination.Playlists))
        val live = search.select(Destination.Live).state
        assertEquals(original.stacks[Destination.Live], live.stacks[Destination.Live])
        assertEquals(search.stacks, live.stacks)
        assertEquals(search, live.select(Destination.Search).state)
        assertEquals(search.stacks.getValue(Destination.Live) + search.stacks.getValue(Destination.Search), search.visibleEntries())
    }

    @Test fun reselectClosesPagesThenScrollsToTop() {
        val first = Page.Root(Destination.Library)
        val second = Page.Root(Destination.Search)
        val original = NavState().push(first).push(second)
        val result = original.select(Destination.Live)
        assertEquals(NavState(), result.state)
        assertEquals(listOf(second, first), result.closedPages)
        assertTrue(result.effects.isEmpty())
        assertEquals(3, original.stacks.getValue(Destination.Live).size)
        val again = result.state.select(Destination.Live)
        assertEquals(listOf(NavEffect.ScrollToTop(Destination.Live)), again.effects)
        assertTrue(again.closedPages.isEmpty())
    }

    @Test fun backClosesLayersThenPagesThenReturnsHome() {
        val page = Page.Root(Destination.Library)
        val base = NavState().select(Destination.Search).state.push(page)
        var state = base.openSettings().pushSettings(SettingsPage.Diagnostics).openPlayer()
        var result = state.back()
        assertEquals(state.closePlayer(), result.state)
        assertTrue(result.closedPages.isEmpty())
        state = result.state
        result = state.back()
        assertEquals(listOf(SettingsPage.Diagnostics), result.closedPages)
        assertEquals(listOf(SettingsPage.SettingsRoot), result.state.settings)
        result = result.state.back()
        assertEquals(listOf(SettingsPage.SettingsRoot), result.closedPages)
        assertEquals(base, result.state)
        result = result.state.back()
        assertEquals(listOf(page), result.closedPages)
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

    @Test fun savedStateRestoresAllStacksAndLayers() {
        val state = NavState().push(Page.Root(Destination.Library)).select(Destination.Search).state
            .push(Page.Root(Destination.Playlists)).openSettings().pushSettings(SettingsPage.Diagnostics).openPlayer()
        assertEquals(state, NavState.decode(state.encode()))
        assertEquals(NavState(), NavState.decode(emptyList()))
        assertEquals(NavState(), NavState.decode(listOf("unknown")))
        state.encode().indices.forEach { index ->
            val invalid = state.encode().toMutableList().also { it[index] = "unknown" }
            assertEquals(NavState(), NavState.decode(invalid))
        }
        assertEquals(NavState(), NavState.decode(state.encode() + "extra"))
        assertEquals(NavState(), NavState.decode(state.encode().dropLast(1)))
    }

    @Test fun entityPagesRestoreArbitraryTitles() {
        listOf("a,b", "line\nbreak", "").forEach { title ->
            val pages = listOf(Page.Release("f", title), Page.Playlist("p", title),
                Page.Curator("c", title), Page.ArtistPublisher("a", title))
            val original = pages.fold(NavState().select(Destination.Search).state) { state, page -> state.push(page) }
            assertEquals(original, NavState.decode(original.encode()))
            assertEquals(pages, original.stacks.getValue(Destination.Search).drop(1))
        }
    }

    @Test fun settingsRootHasOnlyDiagnostics() {
        assertEquals(listOf(SettingsPage.Diagnostics), SettingsPage.SettingsRoot.rows)
        assertEquals(NavState().openSettings(), NavState().openSettings().openSettings())
    }
}
