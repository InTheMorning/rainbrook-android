package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.EntityCoverArt
import org.rainbrook.rainbrook.library.LibraryLayout
import org.rainbrook.rainbrook.library.ListSelectionsStore
import org.robolectric.RuntimeEnvironment
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.page.PageQueue
import org.rainbrook.rainbrook.page.PageQueueAction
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

    @Test fun theTileOfAGroupHasTheCountThenTheDatesAndNoDot() {
        val group = list.view("en").items.filterIsInstance<RecentFeedItem.Singles>().single().group
        show { LibraryTileRow(listOf({ SinglesGroupTile(group, EntityCoverArt.Placeholder) {} })) }
        fun top(text: String) = compose.onNode(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        val dates = PageDates.span(group.oldestDate, group.newestDate, Locale.US, "en")
        val lines = listOf(dates, "Ada", "3 Singles")
        assertEquals(listOf("Ada", "3 Singles", dates), lines.sortedBy(::top))
        compose.onAllNodes(hasTestTag("type-dot"), useUnmergedTree = true).assertCountEquals(0)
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

    @Test fun shuffleReadsEverySingleAndStartsThePage() {
        val model = SinglesPageModel("singles:a", { id, tag -> list.singlesPage(id, null, tag) }, scope, MutableStateFlow("en"))
        val played = mutableListOf<PageQueue>()
        var reads = 0
        show { SinglesScreen(Page.Singles("singles:a", "Ada"), model, {}, {}, {}, { played.add(it) }) { rows ->
            reads++
            rows.map {
                FeedPageItem(group = MediumGroup.MUSIC, feedGuid = it.feedGuid, trackGuid = it.feedGuid,
                    title = it.title, audioUrl = "https://audio.example/${it.feedGuid}", isExplicit = false,
                    artist = null, imageUrl = null, candidates = emptyList(), versions = emptyList(), durationSecs = null)
            }
        } }
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription("Shuffle")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Shuffle").performClick()
        compose.runOnIdle {
            assertEquals(1, reads)
            val queue = played.single()
            assertEquals(PageQueueAction.PLAY, queue.action)
            assertEquals(QueuePage.App("name-singles:ada"), queue.page)
            assertEquals(0, queue.start)
            assertEquals(listOf("a", "b", "c"), queue.items.map { it.feedGuid }.sorted())
        }
    }

    @Test fun theSectionsHaveAHeadingWithTheCount() {
        val sections = listOf(
            ReleaseSection(ReleaseSectionKind.ALBUMS_AND_EPS, "Albums and EPs", 1u, listOf(1u), layout = ListLayout.ROWS),
            ReleaseSection(ReleaseSectionKind.SINGLES, "Singles", 2u, listOf(0u, 2u), layout = ListLayout.ROWS))
        val rows = listOf("one", "two", "three")
        show { LazyColumn { releaseSections(sections, rows, { it }) { Text(it) } } }
        fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top
        compose.onNode(isHeading() and hasText("Albums and EPs") and hasText("1")).assertExists()
        compose.onNode(isHeading() and hasText("Singles") and hasText("2")).assertExists()
        assertEquals(listOf("two", "Singles", "one", "three"), listOf("one", "two", "three", "Singles").sortedBy(::top))
    }

    @Config(qualifiers = "w320dp-h1000dp")
    @Test fun theSectionMenuChangesOnlyItsOwnSortAndView() {
        val store = ListSelectionsStore(RuntimeEnvironment.getApplication())
        val rows = listOf("New album", "Old album", "New single", "Old single")
        val names = rows.mapIndexed { index, title -> ListRowFacts(title, if (index % 2 == 0) 200L else 100L) }
        fun sections(selections: ListSelections) = listOf(
            Triple(PhoneList.ALBUMS_AND_EPS, ReleaseSectionKind.ALBUMS_AND_EPS, "Albums and EPs"),
            Triple(PhoneList.SINGLES, ReleaseSectionKind.SINGLES, "Singles"),
        ).mapIndexed { index, (list, kind, title) ->
            val start = index * 2
            val arrangement = listArrangement(list, names.subList(start, start + 2), true, false, selections, "en")
            ReleaseSection(kind, title, 2u, arrangement.order.map { it + start.toUInt() }, arrangement.layout, arrangement.menu)
        }
        show {
            val selections by store.selections.collectAsState()
            CompositionLocalProvider(LocalListSelections provides store,
                LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                LazyColumn {
                    releaseSections(sections(selections), rows, { it }, tile = { row ->
                        LibraryTile(row, emptyList(), null, null, {})
                    }) { row -> Text(row, Modifier.clickable { opened += Page.Release(row, row) }) }
                }
            }
        }
        val albums = sections(store.selections.value).first().menu!!
        val titleLayouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Albums and EPs", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(titleLayouts)) }
        assertTrue(!titleLayouts.single().hasVisualOverflow)
        compose.onAllNodes(hasContentDescription(albums.accessibleName))[0].assertIsDisplayed()
            .assertWidthIsEqualTo(48.dp).performClick()
        albums.groups.mapNotNull { it.title }.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Oldest").performClick()
        fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top
        assertEquals(listOf("Old album", "New album", "New single", "Old single"), rows.sortedBy(::top))
        compose.onNodeWithText("Old album").performClick()
        assertEquals(listOf<Page>(Page.Release("Old album", "Old album")), opened)
        val oldest = sections(store.selections.value).first().menu!!
        compose.onNodeWithContentDescription(oldest.accessibleName).performClick()
        compose.onNodeWithText("Tiles").performClick()
        compose.onAllNodes(hasTestTag("library-tile"), useUnmergedTree = true).assertCountEquals(2)
        assertEquals(ListLayout.ROWS, store.selections.value.layout(PhoneList.SINGLES))
    }

    @Test fun oneRowHasNoMenu() {
        val arrangement = listArrangement(PhoneList.SINGLES, listOf(ListRowFacts("One", null)), true, false,
            readListSelections(null, ListLayout.ROWS), "en")
        val section = ReleaseSection(ReleaseSectionKind.SINGLES, "Singles", 1u, arrangement.order, arrangement.layout, arrangement.menu)
        assertEquals(null, section.menu)
        show { LazyColumn { releaseSections(listOf(section), listOf("One"), { it }) { Text(it) } } }
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
        compose.onNodeWithText("One").assertIsDisplayed()
    }

    @Test fun playSinglesReadsTheShownSequence() {
        val model = SinglesPageModel("singles:a", { id, tag -> list.singlesPage(id, null, tag) }, scope, MutableStateFlow("en"))
        val store = ListSelectionsStore(RuntimeEnvironment.getApplication())
        store.sort(PhoneList.SINGLES_GROUP, ListSort.Z_TO_A)
        var played = emptyList<String>()
        show {
            CompositionLocalProvider(LocalListSelections provides store) {
                SinglesScreen(Page.Singles("singles:a", "Ada"), model, {}, {}, {}, {}) { rows ->
                    played = rows.map { it.feedGuid }
                    emptyList()
                }
            }
        }
        compose.onNode(hasText("Play 3 Singles") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(listOf("c", "b", "a"), played)
    }

    @Test fun thePageOpensAtTheSinglesBelowTheAlbumTiles() {
        val rows = (0 until 60).map { "row $it" }
        val sections = listOf(
            ReleaseSection(ReleaseSectionKind.ALBUMS_AND_EPS, "Albums and EPs", null, (0u until 30u).toList(), layout = ListLayout.TILES),
            ReleaseSection(ReleaseSectionKind.SINGLES, "Singles", null, (30u until 60u).toList(), layout = ListLayout.ROWS))
        var shown by mutableStateOf(sections.take(1))
        lateinit var state: LazyListState
        show {
            state = rememberLazyListState()
            rememberSinglesScroll(true, state, shown, before = 1, loading = true)
            LazyColumn(state = state) {
                item { Text("header") }
                releaseSections(shown, rows, { it }, tile = { Text(it) }) { Text(it) }
            }
        }
        compose.waitForIdle()
        // The page waits at the top until the singles arrive.
        assertEquals(0, state.firstVisibleItemIndex)
        shown = sections
        compose.waitForIdle()
        compose.onNode(isHeading() and hasText("Singles")).assertIsDisplayed()
        compose.onNodeWithText("row 30").assertIsDisplayed()
        assertEquals(16, sectionHeadingIndex(sections, ReleaseSectionKind.SINGLES, 0))
        compose.onNodeWithText("header").assertDoesNotExist()
    }
}
