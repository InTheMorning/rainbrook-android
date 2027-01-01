package org.rainbrook.rainbrook.ui

import android.content.res.Configuration
import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityViewCheckException
import com.google.android.apps.common.testing.accessibility.framework.uielement.ViewHierarchyElement
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.RainbrookApplication
import org.rainbrook.rainbrook.boost.BoostOverrideStore
import org.rainbrook.rainbrook.boost.BoostSettingsModel
import org.rainbrook.rainbrook.boost.BoostSettingsStore
import org.rainbrook.rainbrook.boost.SpendingLimitStore
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.library.LibrarySegment
import org.rainbrook.rainbrook.library.LibraryState
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.relay.ShownTrack
import org.rainbrook.rainbrook.wallet.WalletState
import uniffi.musicindex_ffi.RowItem
import uniffi.musicindex_ffi.RowItemKind
import uniffi.musicindex_ffi.RowList
import uniffi.musicindex_ffi.rowLines
import uniffi.musicindex_ffi.MainControl
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.TransportSource
import uniffi.musicindex_ffi.AutoBoostHeart
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.ManualBoostTarget
import uniffi.musicindex_ffi.boostManualPreview
import uniffi.musicindex_ffi.decodeLiveValue
import uniffi.musicindex_ffi.FeedPageEvent
import uniffi.musicindex_ffi.FeedPageKind
import uniffi.musicindex_ffi.NewRow
import uniffi.musicindex_ffi.NewRowKind
import uniffi.musicindex_ffi.RowCountKind
import uniffi.musicindex_ffi.RowLine
import uniffi.musicindex_ffi.RowPart
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.TrackRowItem

/**
 * musicindex ADR 0148 R-UICHECK-5 item 2: the accessibility checks of the UI tests. The checks run from the root
 * view, on each screen that the Robolectric UI tests open, in each state that those tests give.
 *
 * ATF reads Compose content only on a device at API 34 or higher. Under Robolectric it gives NOT_RUN for each
 * Compose view. For this reason these tests are instrumented tests. `scripts/a11y-audit.sh` runs them.
 *
 * Each result goes to logcat with the tag [TAG], as one line with tabs: screen, result type, check class, element,
 * bounds and message. A test does not fail on a result. `scripts/a11y-audit.sh` compares the results with its
 * baseline list (R-UICHECK-4, the ratchet of the operator choice of 2026-12-18). A suppressed result needs a comment
 * with the reason and ADR 0148 (R-UICHECK-5 item 3).
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityAuditTest {
    @get:Rule val compose = createComposeRule()

    private var screen = ""

    @Before fun enableChecks() {
        val validator = AccessibilityValidator().setRunChecksFromRootView(true)
        validator.addCheckListener { _, results ->
            for (result in results) {
                if (result.type == AccessibilityCheckResultType.NOT_RUN || result.type == AccessibilityCheckResultType.RESOLVED) continue
                val check = result.sourceCheckClass.simpleName
                // Suppression, musicindex ADR 0148 R-UICHECK-5 item 3: a disabled control is not a contrast finding.
                // WCAG 1.4.3 does not apply to an inactive control (operator choice of 2026-12-18, R-UICHECK-4).
                if (check in CONTRAST_CHECKS && disabled(result.element)) continue
                val element = result.element?.let { "${it.className} \"${it.text ?: it.contentDescription ?: ""}\"" }
                val message = result.message.toString().replace('\n', ' ').replace('\t', ' ')
                Log.i(TAG, "$screen\t${result.type}\t$check\t$element\t${result.element?.boundsInScreen}\t$message")
            }
        }
        compose.enableAccessibilityChecks(validator)
    }

    /** True when [element] or a parent of it is disabled. A Compose text in a disabled button is not disabled itself. */
    private fun disabled(element: ViewHierarchyElement?): Boolean =
        generateSequence(element) { it.parentView }.any { !it.isEnabled }

    /** Runs the checks on the current content. The listener reports each result before the validator throws. */
    private fun audit(name: String) {
        screen = name
        compose.waitForIdle()
        try {
            compose.onRoot().tryPerformAccessibilityChecks()
        } catch (_: AccessibilityViewCheckException) {
            // The test does not fail on a result. scripts/a11y-audit.sh compares the results with its baseline list.
        }
        Log.i(TAG, "$name\tDONE")
    }

    /** The app theme, because the contrast check must measure the colors that the app shows. */
    private fun content(body: @Composable () -> Unit) = compose.setContent { RainbrookTheme { body() } }

    /** The cases of EntityRowLayoutTest: each library state, with and without a tap, in light and dark. */
    @Test fun entityRow() {
        val states = listOf(LibraryItemState.NotInLibrary, LibraryItemState.InLibrary, LibraryItemState.Queued,
            LibraryItemState.Downloading(.4), LibraryItemState.Partly(2u, 3u), LibraryItemState.Downloaded, LibraryItemState.Failed)
        var case by mutableStateOf(Triple<LibraryItemState, Boolean, Boolean>(states.first(), false, false))
        compose.setContent {
            MaterialTheme(colorScheme = SuiteColors.scheme(case.third)) {
                Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
                    EntityRowContent("Title", rowLines(RowList.PlaylistPage, RowItem(RowItemKind.TRACK, credit = "Artist", durationSecs = 185L), "en"), null,
                        state = case.first, stateClick = if (case.second) ({}) else null) {}
                }
            }
        }
        for (dark in listOf(false, true)) for (state in states) for (click in listOf(false, true)) {
            case = Triple(state, click, dark)
            audit("EntityRow ${state.javaClass.simpleName} click=$click dark=$dark")
        }
    }

    /** The cases of AutoBoostHeartSemanticsTest. */
    @Test fun autoBoostHeart() {
        data class Heart(val value: String?, val hasManualTarget: Boolean, val status: String?)
        var heart by mutableStateOf(Heart("100 sats", true, null))
        content {
            AutoBoostHeartView(AutoBoostHeart(1.0, 100L, heart.value), walletConnected = true,
                hasManualTarget = heart.hasManualTarget, status = heart.status, marked = heart.status != null)
        }
        for (case in listOf(Heart("100 sats", true, null), Heart(null, true, null), Heart("100 sats", false, null),
            Heart("100 sats", true, "Payment failed"))) {
            heart = case
            audit("AutoBoostHeart value=${case.value} target=${case.hasManualTarget} status=${case.status}")
        }
    }

    /** The cases of ManualBoostSemanticsTest.buttonsAreActiveWithNoWalletOrWithAManualTarget. */
    @Test fun boostButtons() {
        var pair by mutableStateOf(false to false)
        content {
            Column {
                AutoBoostHeartView(AutoBoostHeart(0.0, null, "Auto-boost"), pair.first, hasManualTarget = pair.second)
                MiniBoostButton(pair.first, pair.second) {}
            }
        }
        for (wallet in listOf(false, true)) for (target in listOf(false, true)) {
            pair = wallet to target
            audit("BoostButtons wallet=$wallet target=$target")
        }
    }

    /** The case of ManualBoostSemanticsTest.routesKeepBindingOrderAndExpandAddress. */
    @Test fun boostRoutes() {
        val payload = requireNotNull(decodeLiveValue("""{"title":"Song","eventGuid":"event","blockGuid":"block","value":{"destinations":[{"name":"Artist","type":"node","address":"${"02" + "11".repeat(32)}","split":80},{"name":"Producer","type":"lnaddress","address":"producer@merchant.io","split":20},{"name":"Service","type":"lnaddress","address":"service@merchant.io","split":5,"fee":true}]}}""".toByteArray()))
        val preview = boostManualPreview(1000, payload.destinations)
        content { BoostRoutes(preview, ManualBoostTarget.OnDemand("Song", "Artist", payload), 1000) }
        audit("BoostRoutes")
    }

    /** The cases of LastBoostSettingsTest and ManualBoostSemanticsTest.boostMessageFieldHasLabelAndNeedsWallet. */
    @Test fun boostsScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val model = BoostSettingsModel(BoostSettingsStore(context), SpendingLimitStore(context), BoostOverrideStore(context))
        var case by mutableStateOf<Pair<Boolean, String?>>(false to null)
        content { BoostsScreen(model, case.first, {}, {}, {}, {}, case.second) }
        for (wallet in listOf(false, true)) for (status in listOf(null, "Payment failed")) {
            case = wallet to status
            audit("Boosts wallet=$wallet lastBoost=$status")
        }
    }

    /** The Settings root of the version line (musicindex ADR 0083 R-VERSION-4). WalletModelRecreateTest shows no screen. */
    @Test fun settingsRoot() {
        content {
            SettingsRoot(rememberLazyListState(), "", WalletState(), false,
                downloadSettings = uniffi.musicindex_ffi.defaultDownloadSettings(), onLibrary = {},
                onBoosts = {}, onPlayback = {}, onWallet = {}, onSavedFilter = {},
                nodeAddress = uniffi.musicindex_ffi.defaultNode(), onNode = {}, onDiagnostics = {}, onAbout = {})
        }
        audit("SettingsRoot")
    }

    /** Playback shows the chime switch and the end-of-queue controls (talkback-task-001 step 2). */
    @Test fun playbackScreen() {
        content { PlaybackSettingsScreen {} }
        audit("PlaybackSettings")
    }

    /** The player screen with a status text, and with no status (talkback-task-001 step 3). */
    @Test fun playerScreen() {
        // The Auto-boost heart of the player reads the shared playback model.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.runOnUiThread { PlaybackCenter.initialize(context) }
        var status by mutableStateOf<String?>("Connecting")
        content {
            PlayerScreen("Station", PlayerScreenView(status, MainControl.PLAY, true, status != null, null, null),
                ShownTrack("Artist", "Song", null, CoverSource.Index), {}, {}, true, TransportSource.ICECAST_STATION,
                null, null, {}, {}, {}, false, {})
        }
        for (case in listOf("Connecting", null)) {
            status = case
            audit("PlayerScreen status=$case")
        }
    }

    /** The mini player of a track and of a station. */
    @Test fun miniPlayer() {
        var station by mutableStateOf(true)
        content {
            MiniPlayer("Station", PlayerScreenView(null, MainControl.PAUSE, true, false, null, null),
                ShownTrack("Artist", "Song", null, CoverSource.Index), {}, {}, station)
        }
        for (case in listOf(true, false)) {
            station = case
            audit("MiniPlayer station=$case")
        }
    }

    /** The rows of the Up Next sheet. The sheet is a modal window, which the root view does not hold. */
    @Test fun upNextRows() {
        val items = listOf(QueueItem(group = MediumGroup.MUSIC, id = "a", feedGuid = "feed", trackGuid = "one",
            title = "First title", artist = "First artist", imageUrl = null, audioUrl = "https://example.com/1.mp3",
            candidates = emptyList(), durationSeconds = 185.0, isExplicit = false, versions = emptyList()),
            QueueItem(group = MediumGroup.MUSIC, id = "b", feedGuid = "feed", trackGuid = "two", title = "Second title",
                artist = null, imageUrl = null, audioUrl = "https://example.com/2.mp3", candidates = emptyList(),
                durationSeconds = null, isExplicit = false, versions = emptyList()))
        content { Column { items.forEach { QueueItemRow(it) } } }
        audit("UpNextRows")
    }

    /** A row of a personal playlist with the drag handle and More (talkback-task-001 steps 1 and 4). */
    @Test fun personalPlaylistRow() {
        content {
            PlaylistTrackRow("Song title", false, rowLines(RowList.PlaylistPage, RowItem(RowItemKind.TRACK, credit = "Some artist", durationSecs = 185L), "en"), null, CoverSource.Index,
                MaterialTheme.colorScheme.outline, false, null,
                trailing = { PlaylistReorderHandle(1, 3, false, { _, _ -> }, Modifier) },
                more = { LibraryItemMore(LibraryItem.Track("feed", "track"), "Song title", null) }, onClick = {})
        }
        audit("PersonalPlaylistRow")
    }

    /** The Library root with no items. */
    @Test fun libraryRoot() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        lateinit var library: LibraryContent
        compose.runOnUiThread {
            val app = context.applicationContext as RainbrookApplication
            library = LibraryContent.create(context, app.savedFilter, app.nodeOptions, MutableStateFlow("en"),
                restoreUpNext = {}, removeAddedFromUpNext = {})
        }
        var state by mutableStateOf(LibraryState().select(LibrarySegment.Releases))
        content { LibraryRoot(state, library, rememberLazyListState(), { state = it }, {}) }
        audit("LibraryRoot")
    }

    @Test fun newRows() {
        val releaseOpen = FeedPageEvent.Open(FeedPageKind.RELEASE, "release", null, MediumGroup.MUSIC)
        val trackOpen = FeedPageEvent.Open(FeedPageKind.RELEASE, "release", "track", MediumGroup.MUSIC)
        val release = NewRow(false, "release:release", NewRowKind.RELEASE, "Low Tide", "", null, 2u, 0,
            "Low Tide, Unknown artist · Album · 2 new tracks, New", releaseOpen,
            listOf(TrackRowItem(TrackRowAction.MARK_HEARD, "Mark as Heard", false),
                TrackRowItem(TrackRowAction.REPORT, "Report This Content", false)),
            listOf(RowLine(null, listOf(RowPart.Credit("Unknown artist", true), RowPart.Type("Album"),
                RowPart.Count(RowCountKind.TRACK, 2u, "2 new tracks")))))
        val track = NewRow(false, "track:track", NewRowKind.TRACK, "T4", "", null, 1u, 0,
            "T4, Mara Voss · New track in Low Tide, New", trackOpen, emptyList(),
            listOf(RowLine(null, listOf(RowPart.Credit("Mara Voss", false), RowPart.NewItem("New track in Low Tide")))))
        var dark by mutableStateOf(false)
        compose.setContent {
            val config = Configuration(LocalConfiguration.current).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            CompositionLocalProvider(LocalConfiguration provides config) {
                RainbrookTheme {
                    Column {
                        LibraryNewRow(release, releaseOpen, null, {}, {})
                        LibraryNewRow(track, trackOpen, null, {}, {})
                    }
                }
            }
        }
        audit("NewRows dark=false")
        dark = true
        audit("NewRows dark=true")
    }

    private companion object {
        const val TAG = "RainbrookA11y"
        val CONTRAST_CHECKS = setOf("TextContrastCheck", "ImageContrastCheck")
    }
}
