package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.page.SinglesPageModel
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import uniffi.musicindex_ffi.*

/** The groups, the group page and the sections of singles (musicindex ADR 0169 R-SINGLES-4 to R-SINGLES-6). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SinglesUiTest {
    @get:Rule val compose = createComposeRule()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val opened = mutableListOf<Page>()

    @After fun cleanup() = scope.cancel()

    /** Three singles of Ada, then one album. */
    private val list = RecentFeedsList("https://node.example").apply {
        val send = update(RecentFeedsEvent.Open(RecentFeedsQuery(null, null, null, releases = ReleaseFilter.ALL)))
            .filterIsInstance<ListEffect.Send>().single()
        val rows = listOf("a" to 1, "b" to 1, "c" to 1, "album" to 9).joinToString(",") { (id, tracks) ->
            """{"feed_guid":"$id","title":"Title $id","feed_url":"https://feed.example/$id","copy_count":0,"created_at":0,
                "updated_at":0,"explicit":false,"episode_count":$tracks,"newest_item_at":1728950400,"release_artist":"Ada"}"""
        }
        update(RecentFeedsEvent.Response(send.request, 200u, null, """{"data":[$rows],"pagination":{"has_more":false,"cursor":null},
            "meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray(), 0u))
    }

    private fun show(content: @Composable () -> Unit) = compose.setContent { MaterialTheme { content() } }

    private fun showList(layout: LibraryLayout) {
        val view = list.view("en")
        val lines = releaseLines(view, layout)
        show { LazyColumn { releaseItems(view, lines, layout) { opened.add(it) } } }
        compose.onNodeWithText("Title album", useUnmergedTree = true).assertIsDisplayed()
        // The singles of the group have no rows of their own.
        compose.onAllNodes(hasText("Title a"), useUnmergedTree = true).assertCountEquals(0)
        val group = view.items.filterIsInstance<RecentFeedItem.Singles>().single().group
        val label = singlesGroupLabel(group, PageDates.span(group.oldestDate, group.newestDate, Locale.US, "en"), "en")
        val node = compose.onNode(hasContentDescription(label) and hasClickAction())
        // TalkBack gets the group as one button with only the label of the crate.
        assertEquals(null, node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text))
        node.performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(listOf<Page>(Page.Singles("singles:a", "Ada")), opened)
    }

    @Test fun aGroupIsOneRow() = showList(LibraryLayout.Rows)

    @Test fun aGroupIsOneTile() = showList(LibraryLayout.Tiles)

    @Test fun theTileOfAGroupHasNoLineForADot() {
        val group = list.view("en").items.filterIsInstance<RecentFeedItem.Singles>().single().group
        show { LibraryTileRow(listOf(
            { Box(Modifier.testTag("group")) { SinglesGroupEntry(group, LibraryLayout.Tiles) {} } },
            { Box(Modifier.testTag("plain")) { LibraryTile(group.artist, "text", null, null, null, null, {}) } },
        )) }
        fun height(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().size.height
        assertEquals("musicindex ADR 0032 R-DOT-1 item 5: a dot needs its type word", height("plain"), height("group"))
    }

    @Test fun aReleaseTileShowsItsDotOnlyWithATypeWord() {
        val words = listOf("Album", null, "")
        var word by mutableStateOf(words.first())
        show { LibraryTileRow(listOf({
            LibraryTile("Title", "Ada", null, RowDotColor.FEED, false, word, {}, item = LibraryItem.Release("a")) {
                Box(Modifier.size(24.dp).testTag("state"))
            }
        })) }
        // The state icon starts at the edge of the tile when no dot and no word are before it.
        val starts = words.map {
            word = it
            compose.waitForIdle()
            fun left(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
            left("state") > left("library-tile")
        }
        assertEquals("musicindex ADR 0032 R-DOT-1 item 5: a dot needs its type word", listOf(true, false, false), starts)
    }

    @Test fun theGroupPageHasPlayAllSinglesAndTheRows() {
        val model = SinglesPageModel("singles:a", { id, tag -> list.singlesPage(id, null, tag) }, scope, MutableStateFlow("en"))
        var played = emptyList<String>()
        show { SinglesScreen(Page.Singles("singles:a", "Ada"), model, {}, { opened.add(it) }, {}, {}) { rows ->
            played = rows.map { it.feedGuid }
            emptyList()
        } }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Play 3 Singles")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Title c").assertExists()
        compose.onNode(hasText("Play 3 Singles") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(listOf("a", "b", "c"), played)
        compose.onNodeWithText("All Singles").performClick()
        compose.waitForIdle()
        // R-SINGLES-6 item 4: the artist page opens at its section of singles.
        assertEquals(listOf<Page>(Page.ArtistName("ada", "Ada", singles = true)), opened)
    }

    @Test fun theSectionsHaveAHeadingWithTheCount() {
        val sections = listOf(
            ReleaseSection(ReleaseSectionKind.ALBUMS_AND_EPS, "Albums and EPs", 1u, listOf(1u)),
            ReleaseSection(ReleaseSectionKind.SINGLES, "Singles", 2u, listOf(0u, 2u)))
        val rows = listOf("one", "two", "three")
        assertEquals(listOf("two", "one", "three"), sections.shownRows(rows))
        show { LazyColumn { releaseSections(sections, rows, { it }) { Text(it) } } }
        fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top
        compose.onNode(isHeading() and hasText("Albums and EPs") and hasText("1")).assertExists()
        compose.onNode(isHeading() and hasText("Singles") and hasText("2")).assertExists()
        assertEquals(listOf("two", "Singles", "one", "three"), listOf("one", "two", "three", "Singles").sortedBy(::top))
    }

    @Test fun thePageOpensAtTheSinglesBelowTheAlbums() {
        val rows = (0 until 60).map { "row $it" }
        val sections = listOf(
            ReleaseSection(ReleaseSectionKind.ALBUMS_AND_EPS, "Albums and EPs", null, (0u until 30u).toList()),
            ReleaseSection(ReleaseSectionKind.SINGLES, "Singles", null, (30u until 60u).toList()))
        var shown by mutableStateOf(sections.take(1))
        lateinit var state: LazyListState
        show {
            state = rememberLazyListState()
            rememberSinglesScroll(true, state, shown, before = 1, loading = true)
            LazyColumn(state = state) {
                item { Text("header") }
                releaseSections(shown, rows, { it }) { Text(it) }
            }
        }
        compose.waitForIdle()
        // The page waits at the top until the singles arrive.
        assertEquals(0, state.firstVisibleItemIndex)
        shown = sections
        compose.waitForIdle()
        compose.onNode(isHeading() and hasText("Singles")).assertIsDisplayed()
        compose.onNodeWithText("row 30").assertIsDisplayed()
        compose.onNodeWithText("header").assertDoesNotExist()
    }
}
