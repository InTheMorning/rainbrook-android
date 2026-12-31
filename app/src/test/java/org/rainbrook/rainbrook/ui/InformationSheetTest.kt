package org.rainbrook.rainbrook.ui

import android.content.ClipboardManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

/** The information sheet and its entry in the track menu (musicindex ADR 0166 and ADR 0167). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp")
class InformationSheetTest {
    @get:Rule val compose = createComposeRule()

    private val route = PaymentRoute(name = "Ada", fullAddress = "ada-full-address@example.com", shortAddress = "ada-short",
        typeText = "Lightning address", sharesText = "100 shares", percentageText = "100%", feePercentageText = null,
        fraction = 1.0, fee = false, customKey = null, customValue = null)
    private val routes = PaymentRoutes(listOf(PaymentRouteSegment("Ada", listOf(route), false, 1.0, false)),
        "Ada 100 percent", "Ada 100%", listOf(PaymentRouteGroup("Recipients", listOf(route), "None listed.")), null)
    private val splitTarget = SearchListRowTarget.Track("feed", "song", "Song")
    private val sheet = InformationSheet("Information", "Release",
        InformationLinks("Links", listOf(InformationLink("Website: example.com", "https://example.com", "https://example.com")),
            null, emptyList()),
        InformationPayments("Payments", null, null, listOf(InformationBlock("Lightning", routes, null)), "Time splits",
            listOf(InformationTimeSplit(0.0, "0:00 to 1:00", null, InformationSplitRecipients.Remote("Song", "Band", null,
                "90%", null, null, null, splitTarget))), "Copy", "Type", "Custom key", "Custom value"),
        InformationCredits("Credits", listOf(InformationCredit("Bob", "Vocals", null, null, null, LinkState.NAME,
            LinkMarker.NONE, "Name", "Help", SearchListRowTarget.Search("Bob")))))

    private fun show(sheet: InformationSheet, onTarget: (SearchListRowTarget) -> Unit = {}) = compose.setContent {
        MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) { InformationContent(sheet, onTarget) } }
    }

    @Test fun sectionsShowInSequence() {
        show(sheet)
        val tops = listOf("Release", "Links", "Payments", "Credits").map {
            compose.onNodeWithText(it).getUnclippedBoundsInRoot().top
        }
        assertEquals(tops.sorted(), tops)
        assertEquals(4, tops.distinct().size)
    }

    @Test fun aSectionWithNoDataDoesNotShow() {
        show(sheet.copy(links = null, payments = null))
        compose.onNodeWithText("Links").assertDoesNotExist()
        compose.onNodeWithText("Payments").assertDoesNotExist()
        compose.onNodeWithText("Credits").assertExists()
    }

    @Test fun aFeedLinkHasACopyButtonAndASupportLinkDoesNot() {
        val links = requireNotNull(sheet.links)
        val support = RelaySupportLink(url = "https://support.example", label = null, shownText = "Donate")
        show(sheet.copy(links = links.copy(supportTitle = "Support links", supportLinks = listOf(support))))
        compose.onNodeWithContentDescription("Copy, Donate").assertDoesNotExist()
        compose.onNodeWithContentDescription("Copy, Website: example.com").performClick()
        val clipboard = RuntimeEnvironment.getApplication().getSystemService(ClipboardManager::class.java)
        assertEquals("https://example.com", clipboard.primaryClip?.getItemAt(0)?.text.toString())
    }

    @Test fun aPaymentRowOpensAndCloses() {
        // A link row also has a Copy button.
        show(sheet.copy(links = null))
        val facts = listOf("ada-full-address@example.com", "Lightning address", "100 shares", "Copy")
        facts.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithText("ada-short", substring = true).performScrollTo().performClick()
        facts.forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("ada-short", substring = true).performScrollTo().performClick()
        facts.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }

    // musicindex ADR 0082 R-ROUTES-2 item 6: the bar gives the values of the names line.
    @Test fun theNamesLineHasNoSemantics() {
        show(sheet)
        compose.onNodeWithContentDescription("Ada 100 percent").assertExists()
        compose.onNodeWithText("Ada 100%").assertDoesNotExist()
    }

    @Test fun aSplitAndANameGiveTheirTargets() {
        val opened = mutableListOf<SearchListRowTarget>()
        show(sheet) { opened += it }
        compose.onNodeWithText("Song", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Bob", substring = true).performScrollTo().performClick()
        assertEquals(listOf(splitTarget, SearchListRowTarget.Search("Bob")), opened)
    }

    @Test fun informationIsDirectlyBeforeReport() {
        val actions = trackRowActions(TrackRowInput(null, TrackRowPlace.LIST, LibraryItemState.NotInLibrary, false, true, false, true), "en")
        val run = mutableListOf<TrackRowAction>()
        compose.setContent {
            MaterialTheme {
                TrackActionMenu(true, {}, actions, false, { run += it }) {
                    androidx.compose.material3.DropdownMenuItem({ androidx.compose.material3.Text("Extra") }, onClick = {})
                }
            }
        }
        val tops = listOf("Extra", "Information", "Report This Content").map {
            compose.onNodeWithText(it).getUnclippedBoundsInRoot().top
        }
        assertEquals(tops.sorted(), tops)
        compose.onNodeWithText("Information").performClick()
        assertEquals(listOf(TrackRowAction.INFORMATION), run)
    }

    @Test fun aPrivateTrackHasNoInformation() {
        val actions = trackRowActions(TrackRowInput(null, TrackRowPlace.LIST, LibraryItemState.NotInLibrary, false, true, true, true), "en")
        assertTrue(actions.menu.none { it.action == TrackRowAction.INFORMATION })
    }

    @Test fun informationOfANewRowDoesNotMarkItAsHeard() {
        val open = FeedPageEvent.Open(FeedPageKind.RELEASE, "feed", null, MediumGroup.MUSIC)
        val row = NewRow(isExplicit = false, id = "new", kind = NewRowKind.RELEASE, title = "Album", subtitle = "Ada",
            imageUrl = null, newCount = 1u, foundAt = 0, accessibilityLabel = "Album", pageOpen = open,
            menu = listOf(TrackRowItem(TrackRowAction.INFORMATION, "Information", false)))
        val heard = mutableListOf<String>()
        compose.setContent {
            CompositionLocalProvider(LocalReportContent provides {}) {
                LibraryNewRow(row, open, null, onHeard = { heard += it }, onClick = {})
            }
        }
        compose.onNodeWithContentDescription("More", substring = true).performClick()
        compose.onNodeWithText("Information").performClick()
        compose.runOnIdle { assertEquals(emptyList<String>(), heard) }
    }

    @Test fun aFailedReadHasTryAgain() {
        var retries = 0
        compose.setContent {
            MaterialTheme {
                TrackInformationSheet(TrackInformationView("Information", ListState.Failed("It did not load.", uniffi.musicindex_ffi.ReadFailure.ANSWER), null, null,
                    "Try Again"), { retries++ }, {}, {})
            }
        }
        compose.onNodeWithText("It did not load.").assertExists()
        compose.onNodeWithText("Try Again").performClick()
        assertEquals(1, retries)
    }

    // ADR 0012 R-LOOK-8 item 2.
    @Test fun doneClosesTheSheet() {
        var closes = 0
        compose.setContent {
            MaterialTheme {
                TrackInformationSheet(TrackInformationView("Information", ListState.Idle, sheet, null, null), {}, { closes++ }, {})
            }
        }
        compose.onNodeWithText("Done").performClick()
        compose.runOnIdle { assertEquals(1, closes) }
    }
}
