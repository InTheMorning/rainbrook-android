package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.page.PageDates
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.LiveTabSection
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.StationKind
import uniffi.musicindex_ffi.StationRow
import uniffi.musicindex_ffi.StationRowState
import uniffi.musicindex_ffi.StationState
import uniffi.musicindex_ffi.stationNextText
import uniffi.musicindex_ffi.stationStreamText

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp")
class StationRowTest {
    @get:Rule val compose = createComposeRule()

    private val feed = StationRow(
        id = "station", kind = StationKind.Feed(MediumGroup.PODCAST, "feed"), name = "Station",
        stream = "https://stream.example/live", alternateStream = null, imageUrl = null,
        state = StationState.Ready("live", "live"), candidates = emptyList(), versions = emptyList(),
        liveValues = emptyList(), trackInfo = null, canPlay = true, showsLiveDot = true,
    )

    @Test fun theRowShowsOnlyTheFirstApplicableState() {
        val now = System.currentTimeMillis() / 1000
        val start = Instant.ofEpochSecond(now).atZone(ZoneId.systemDefault())
            .toLocalDate().plusDays(1).atTime(18, 0).atZone(ZoneId.systemDefault()).toEpochSecond()
        val nextText = stationNextText(PageDates.startTime(start, now, labelLocale("en", Locale.getDefault())), "en")
        val offAir = feed.copy(rowState = StationRowState.OffAir)
        val next = feed.copy(state = StationState.Loading, rowState = StationRowState.Next(start), canPlay = false)
        val stream = feed.copy(state = StationState.Failed("Read failed", uniffi.musicindex_ffi.ReadFailure.ANSWER), rowState = StationRowState.Stream)
        val cases = listOf(
            Triple(offAir, true, "Playing"),
            Triple(feed.copy(rowState = StationRowState.LiveNow, showsLiveDot = false), false, "Live now"),
            Triple(offAir, false, "Off air"),
            Triple(stream, false, stationStreamText("en")),
            Triple(feed, false, null),
            Triple(next, false, nextText),
        )
        val current = mutableStateOf(cases.first())
        val plays = mutableListOf<String>()
        compose.setContent {
            val (item, playing) = current.value
            StationListRow(item, playing, { plays += it.id }, {}, {}, {})
        }
        for (case in cases) {
            compose.runOnIdle { current.value = case }
            val row = compose.onNode(hasClickAction() and hasText(feed.name))
            val config = row.fetchSemanticsNode().config
            assertEquals(Role.Button, config[SemanticsProperties.Role])
            assertEquals(listOfNotNull(feed.name, case.third), config[SemanticsProperties.Text].map { it.text })
            val height = row.fetchSemanticsNode().boundsInRoot.height
            assertTrue(height >= with(compose.density) { 56.dp.toPx() })
        }
        compose.onNode(hasClickAction() and hasText(feed.name)).assertIsNotEnabled()
        compose.runOnIdle { current.value = cases.first() }
        compose.onNode(hasClickAction() and hasText(feed.name)).performClick()
        compose.runOnIdle { assertEquals(listOf(feed.id), plays) }
    }

    @Test fun onlyTheRowAndMoreAreActionsWithPushAvailable() = withLiveRowPush { push ->
        val live = LiveTabRow(
            isExplicit = false, group = MediumGroup.PODCAST, status = "live", added = false,
            id = "live", section = LiveTabSection.LIVE_NOW, feedGuid = "feed", title = "Live item",
            feedTitle = "Show", imageUrl = null, scheduledStart = null, scheduledEnd = null,
            streamUrl = null, candidates = emptyList(), liveValues = emptyList(), showsLiveDot = true,
            canPlay = false, versions = emptyList(),
        )
        compose.setContent {
            Column {
                Box(Modifier.testTag("station")) { StationListRow(feed, false, {}, {}, {}, {}) }
                LivePodcastRow(live, false, {}, {}, {}, push, {})
            }
        }
        val switch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        val inStation = hasAnyAncestor(hasTestTag("station"))
        compose.onAllNodes(switch).assertCountEquals(1)
        compose.onAllNodes(inStation and switch).assertCountEquals(0)
        compose.onAllNodes(inStation and hasClickAction()).assertCountEquals(2)
    }

    @Test fun moreOpensTheEditorForTypedStations() {
        var edits = 0
        val typed = feed.copy(kind = StationKind.Typed, showsLiveDot = false)
        compose.setContent { StationListRow(typed, false, {}, { edits++ }, {}, {}) }
        compose.onNodeWithContentDescription("More, Station").performClick()
        compose.onNodeWithText("Go to Show").assertDoesNotExist()
        compose.onNodeWithText("Delete Station").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, edits) }
    }

    @Test fun feedMenuShowsTheActionsInOrderAndOpensTheShow() {
        val group = mutableStateOf(MediumGroup.PODCAST)
        val pages = mutableListOf<Page>()
        compose.setContent {
            StationListRow(feed.copy(kind = StationKind.Feed(group.value, "feed")), false, {}, {}, {}, { pages += it })
        }
        for (medium in listOf(MediumGroup.PODCAST, MediumGroup.MUSIC)) {
            compose.runOnIdle { group.value = medium }
            compose.onNodeWithContentDescription("More, Station").performClick()
            val entries = listOf("Go to Show", "Delete Station", "Report This Content")
                .map { compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.center.y }
            assertEquals(entries.sorted(), entries)
            compose.onNodeWithText("Go to Show").performClick()
            compose.onAllNodesWithText("Go to Show").assertCountEquals(0)
        }
        compose.runOnIdle {
            assertEquals(listOf(Page.Podcast("feed", null, "Station"), Page.Release("feed", "Station")), pages)
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun moreStaysBesideTheNameAtBothTextSizes() {
        val scale = mutableStateOf(1f)
        val station = feed.copy(name = "A station with a long name that wraps across several lines")
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(compose.density.density, scale.value)) {
                Box(Modifier.width(328.dp).testTag("station")) {
                    CardRow { StationListRow(station, true, {}, {}, {}, {}) }
                }
            }
        }
        for (fontScale in listOf(1f, 2f)) {
            compose.runOnIdle { scale.value = fontScale }
            val row = compose.onNodeWithTag("station").fetchSemanticsNode().boundsInRoot
            val more = compose.onNodeWithContentDescription("More, ${station.name}").fetchSemanticsNode().boundsInRoot
            val title = compose.onNodeWithText(station.name, useUnmergedTree = true)
            val textBounds = title.fetchSemanticsNode().boundsInRoot
            val layouts = mutableListOf<TextLayoutResult>()
            title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
            val layout = layouts.single()
            assertFalse("Scale $fontScale. Size ${layout.size}. Constraints ${layout.layoutInput.constraints}. " +
                "Lines ${layout.lineCount}. Row $row. Title $textBounds.", layout.hasVisualOverflow)
            assertTrue(layout.lineCount > 1)
            val minimum = with(compose.density) { 48.dp.toPx() }
            assertTrue(more.width >= minimum && more.height >= minimum)
            assertTrue(more.right <= row.right && more.left >= textBounds.right)
            assertTrue(more.top >= row.top && more.bottom <= row.bottom)
            assertTrue(more.center.y in row.top..row.bottom)
        }
    }
}
