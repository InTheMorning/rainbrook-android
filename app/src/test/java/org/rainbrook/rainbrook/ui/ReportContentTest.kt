package org.rainbrook.rainbrook.ui

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.BuildValues
import org.rainbrook.rainbrook.about.AboutLinks
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.FeedPageEvent
import uniffi.musicindex_ffi.FeedPageKind
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.NewRow
import uniffi.musicindex_ffi.NewRowKind
import uniffi.musicindex_ffi.ReportKind
import uniffi.musicindex_ffi.ReportMessage
import uniffi.musicindex_ffi.ReportSubject
import uniffi.musicindex_ffi.StationKind
import uniffi.musicindex_ffi.StationRow
import uniffi.musicindex_ffi.StationState
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.TrackRowItem
import uniffi.musicindex_ffi.reportMessage

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class ReportContentTest {
    @get:Rule val compose = createComposeRule()

    @Test fun intentEncodesTheSubjectAndBody() {
        val subject = "Café & tea? #1\nSecond line"
        val message = ReportMessage(subject, "Title: $subject")
        val intent = reportIntent(message)
        val uri = requireNotNull(intent.data)
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals("mailto", uri.scheme)
        val fields = uri.encodedSchemeSpecificPart.substringAfter('?').split('&')
        assertEquals(AboutLinks.REPORT_ADDRESS, uri.encodedSchemeSpecificPart.substringBefore('?'))
        assertEquals(listOf("subject=${message.subject}", "body=${message.text}"), fields.map(Uri::decode))
        assertEquals(null, uri.fragment)
    }

    @Test fun theContentConcernRowOpensAnEmailWithNoText() {
        val sent = mutableListOf<Intent>()
        compose.setContent {
            val original = LocalContext.current
            val context = object : ContextWrapper(original) {
                override fun startActivity(intent: Intent) { sent += intent }
            }
            CompositionLocalProvider(LocalContext provides context) { ReportContent { AboutScreen({}, {}) } }
        }
        compose.onNodeWithText(AboutLinks.REPORT_ADDRESS).assertExists()
        compose.onNodeWithText("Report a Content Concern").performClick()
        compose.runOnIdle {
            assertEquals(listOf("mailto:${AboutLinks.REPORT_ADDRESS}"), sent.map { it.dataString })
            assertEquals(listOf(Intent.ACTION_SENDTO), sent.map { it.action })
        }
    }

    @Test fun theContentConcernDialogCopiesTheAddressWhenEmailIsUnavailable() {
        compose.setContent {
            val original = LocalContext.current
            val noEmail = object : ContextWrapper(original) {
                override fun startActivity(intent: Intent) { throw ActivityNotFoundException() }
            }
            CompositionLocalProvider(LocalContext provides noEmail) { ReportContent { AboutScreen({}, {}) } }
        }
        compose.onNodeWithText("Report a Content Concern").performClick()
        compose.onNodeWithText("Copy").performClick()
        compose.runOnIdle {
            val clipboard = RuntimeEnvironment.getApplication().getSystemService(ClipboardManager::class.java)
            assertEquals(AboutLinks.REPORT_ADDRESS, clipboard.primaryClip?.getItemAt(0)?.text.toString())
        }
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Copy").assertDoesNotExist()
    }

    private fun station(kind: StationKind, state: StationState) = StationRow(stream = null, alternateStream = null, id = "id", kind = kind, name = "Show",
        imageUrl = null, state = state, candidates = emptyList(), versions = emptyList(), liveValues = emptyList(),
        trackInfo = null, canPlay = true, showsLiveDot = false)

    @Test fun onlyAStationOfAFeedHasTheReport() {
        val feed = station(StationKind.Feed(MediumGroup.PODCAST, "feed"), StationState.Loading)
            .copy(liveItemGuid = "live")
        val failed = feed.copy(state = StationState.Failed("Read failed", uniffi.musicindex_ffi.ReadFailure.ANSWER))
        val offAir = feed.copy(state = StationState.OffAir, liveItemGuid = null)
        var shown by mutableStateOf(feed)
        val reports = mutableListOf<ReportSubject>()
        compose.setContent {
            CompositionLocalProvider(LocalReportContent provides { reports += it }) {
                StationMenu(shown, expanded = true, onDismiss = {}, onPage = {}, onDelete = {})
            }
        }
        compose.onNodeWithText("Report This Content").performClick()
        compose.runOnIdle { shown = failed }
        compose.onNodeWithText("Report This Content").performClick()
        compose.runOnIdle { shown = offAir }
        compose.onNodeWithText("Report This Content").performClick()
        compose.runOnIdle {
            val live = ReportSubject(ReportKind.LIVE_ITEM, "Show", "feed", "live")
            assertEquals(listOf(live, live,
                ReportSubject(ReportKind.LIVE_ITEM, "Show", "feed", null)), reports)
            shown = station(StationKind.Typed, StationState.Ready(null, ""))
        }
        compose.onNodeWithText("Report This Content").assertDoesNotExist()
        compose.onNodeWithText("Delete Station").assertDoesNotExist()
    }

    @Test fun aCuratorRowOfNewReportsItsPlaylist() {
        val open = FeedPageEvent.Open(FeedPageKind.PUBLIC_PLAYLIST, "playlist", null, MediumGroup.MUSIC)
        val row = NewRow(isExplicit = false, id = "new", kind = NewRowKind.CURATOR, title = "Mix", subtitle = "Curator",
            imageUrl = null, newCount = 1u, foundAt = 0, accessibilityLabel = "Mix", pageOpen = open,
            menu = listOf(TrackRowItem(TrackRowAction.REPORT, "Report This Content", false)))
        val reports = mutableListOf<ReportSubject>()
        val heard = mutableListOf<String>()
        compose.setContent {
            CompositionLocalProvider(LocalReportContent provides { reports += it }) {
                LibraryNewRow(row, open, null, onHeard = { heard += it }, onClick = {})
            }
        }
        compose.onNodeWithContentDescription("More", substring = true).performClick()
        compose.onNodeWithText("Report This Content").performClick()
        compose.runOnIdle {
            assertEquals(listOf(ReportSubject(ReportKind.PLAYLIST, "Mix", "playlist", null)), reports)
            assertEquals(emptyList<String>(), heard)
        }
    }

    @Test fun theDialogCopiesTheAddressAndMessageWhenEmailIsUnavailable() {
        val subject = ReportSubject(ReportKind.TRACK, "Café & tea?", "feed", "track")
        val message = requireNotNull(reportMessage(subject, BuildValues.current.version.orEmpty(), "en"))
        compose.setContent {
            val original = LocalContext.current
            val noEmail = object : ContextWrapper(original) {
                override fun startActivity(intent: Intent) { throw ActivityNotFoundException() }
            }
            CompositionLocalProvider(LocalContext provides noEmail) {
                ReportContent {
                    val report = LocalReportContent.current
                    TextButton(onClick = { report(subject) }) { Text("Report") }
                }
            }
        }
        compose.onNodeWithText("Report").performClick()
        compose.onNodeWithText(AboutLinks.REPORT_ADDRESS, substring = true).assertExists()
        compose.onNodeWithText("Copy").performClick()
        compose.runOnIdle {
            val clipboard = RuntimeEnvironment.getApplication().getSystemService(ClipboardManager::class.java)
            val text = clipboard.primaryClip?.getItemAt(0)?.text.toString()
            assertEquals("${AboutLinks.REPORT_ADDRESS}\n\n${message.subject}\n\n${message.text}", text)
        }
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText(AboutLinks.REPORT_ADDRESS, substring = true).assertDoesNotExist()
    }
}
