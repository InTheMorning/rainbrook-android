package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.waitingForNetwork
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.atLiveOffset
import org.rainbrook.rainbrook.player.liveDisplayRow
import org.rainbrook.rainbrook.player.liveRowMediaItem
import org.rainbrook.rainbrook.relay.ShownTrack
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.MainControl
import uniffi.musicindex_ffi.HlsWindow
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.LiveTabSection
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PlaybackState
import uniffi.musicindex_ffi.PlayerScreenInput
import uniffi.musicindex_ffi.playerScreen
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.TransportSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayerScreenTitleTest {
    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private val liveRow = LiveTabRow(isExplicit = false, group = MediumGroup.MUSIC, status = "live", added = false,
        id = "live-item", section = LiveTabSection.LIVE_NOW,
        feedGuid = "feed", title = "Live item title", feedTitle = "Feed title", imageUrl = null, scheduledStart = null,
            scheduledEnd = null, streamUrl = "https://stream.example/live",
        candidates = emptyList(), liveValues = emptyList(), showsLiveDot = true, canPlay = true, versions = emptyList())

    private fun withPlayerScreen(
        contextTitle: String?,
        source: TransportSource,
        check: (List<SemanticsNode>) -> Unit,
    ) {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val view = PlayerScreenView("Connecting", MainControl.PLAY, true, true, null, null)
        withContent({
            PlayerScreen(
                station = "Station",
                state = view,
                track = ShownTrack("Artist", "Track title", null, CoverSource.Index),
                onClose = {},
                onMainAction = {},
                stationSource = false,
                source = source,
                duration = null,
                mediaId = "track",
                onSeek = {},
                onPrevious = {},
                onNext = {},
                hasCurrent = false,
                onUpNext = {},
                contextTitle = contextTitle,
            )
        }) { nodes -> check(nodes()) }
    }

    private fun topBarTexts(contextTitle: String?): List<String> {
        var titleTexts = emptyList<String>()
        withPlayerScreen(contextTitle, TransportSource.TRACK) { nodes ->
            titleTexts = nodes.filter { it.boundsInRoot.top < 120f }.flatMap { it.texts() }
        }
        return titleTexts
    }

    @Test fun anEpisodeShowsSkipLabels() {
        withPlayerScreen(null, TransportSource.EPISODE) { nodes ->
            val labels = nodes.flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            assertTrue("Back 15 seconds" in labels)
            assertTrue("Forward 30 seconds" in labels)
            assertFalse("Previous" in labels)
            assertFalse("Next" in labels)
        }
    }

    @Test fun onlyRecoveryWithNoNetworkPathShowsTheWaitingStatus() {
        fun status(dropping: Boolean, pathSatisfied: Boolean) = playerScreen(PlayerScreenInput(
            PlaybackState.Connecting, true, waitingForNetwork(dropping, pathSatisfied),
            TransportSource.ICECAST_STATION, null, null, null,
        ), "en").status
        assertEquals("Waiting for the network", status(dropping = true, pathSatisfied = false))
        assertNull(status(dropping = true, pathSatisfied = true))
        assertNull(status(dropping = false, pathSatisfied = false))
    }

    @Test fun queueUsesItsContextTitleInTheTopBar() {
        val texts = topBarTexts("Test Playlist")

        assertEquals(listOf("Test Playlist"), texts.filter { it == "Test Playlist" })
        assertFalse("The track title must not appear in the top bar", "Track title" in texts)
    }

    @Test fun queueWithoutContextTitleUsesTheAppNameInTheTopBar() {
        val texts = topBarTexts(null)
        val appName = RuntimeEnvironment.getApplication().getString(R.string.app_name)

        assertEquals(listOf(appName), texts.filter { it == appName })
        assertFalse("The track title must not appear in the top bar", "Track title" in texts)
    }

    @Test fun theLiveItemTitleBarUsesTheItemFromTheMediaExtras() {
        val item = liveRowMediaItem(liveRow, "en")
        withLivePlayer(requireNotNull(item.liveDisplayRow()), showLiveDot = true) { nodes ->
            val title = nodes.single { "Feed title" in it.texts() }
            val subtitle = nodes.single { "Live item title" in it.texts() }
            val liveNow = nodes.single { "Live now" in it.texts() }
            val status = nodes.single { "Connecting" in it.texts() }
            assertTrue(title.boundsInRoot.top < subtitle.boundsInRoot.top)
            assertTrue(subtitle.boundsInRoot.bottom < liveNow.boundsInRoot.top)
            assertTrue(liveNow.boundsInRoot.right <= status.boundsInRoot.left)
            assertTrue(subtitle.boundsInRoot.width > 0f)
            assertTrue(liveNow.boundsInRoot.width > 0f)
        }
    }

    @Test fun aLiveItemWithoutAFeedTitleHasOneTitleLine() {
        val item = liveRowMediaItem(liveRow.copy(feedTitle = null), "en")
        withLivePlayer(requireNotNull(item.liveDisplayRow()), showLiveDot = false) { nodes ->
            val texts = nodes.flatMap { it.texts() }
            assertEquals(1, texts.count { it == "Live item title" })
            assertFalse("Feed title" in texts)
            assertFalse("Live now" in texts)
        }
    }

    /** ADR 0012 R-LOOK-5 item 5: the title bar and the line below the cover, as on the iPhone. */
    @Test fun aStationWithNoTrackShowsItsNameBelowTheCover() {
        for (track in listOf(null, ShownTrack(null, "Station name", null, CoverSource.Relay))) {
            withStationTrack(track) { nodes ->
                assertEquals(2, nodes.flatMap { it.texts() }.count { it == "Station name" })
            }
        }
        withStationTrack(ShownTrack(null, "Station identity", null, CoverSource.Relay)) { nodes ->
            assertEquals(1, nodes.flatMap { it.texts() }.count { it == "Station identity" })
        }
    }

    @Test fun onlyACurrentLiveItemAtTheLiveOffsetShowsTheDot() {
        HlsWindow(0.0, 120.0, 6.0, 30.0).use { window ->
            val rows = listOf(liveRow)
            val atOffset = atLiveOffset(true, window, 90.0)
            assertTrue(playerShowsLiveDot(liveRow.id, rows, atOffset))
            assertFalse(playerShowsLiveDot(null, rows, atOffset))
            assertFalse(playerShowsLiveDot(liveRow.id, listOf(liveRow.copy(showsLiveDot = false)), atOffset))
            assertFalse(playerShowsLiveDot(liveRow.id, emptyList(), atOffset))
            assertFalse(playerShowsLiveDot(liveRow.id, rows, atLiveOffset(true, window, 35.0)))
            assertFalse(atLiveOffset(true, null, 90.0))
            assertTrue(atLiveOffset(false, null, null))
        }
    }

    private fun withStationTrack(track: ShownTrack?, check: (List<SemanticsNode>) -> Unit) {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        withContent({
            PlayerScreen(
                station = "Station name",
                state = PlayerScreenView("Connecting", MainControl.PAUSE, true, true, null, null),
                track = track,
                onClose = {},
                onMainAction = {},
                source = TransportSource.HLS_STATION,
                duration = null,
                mediaId = "station",
                onSeek = {},
                onPrevious = {},
                onNext = {},
                hasCurrent = false,
                onUpNext = {},
            )
        }) { nodes -> check(nodes()) }
    }

    private fun withLivePlayer(item: LiveTabRow, showLiveDot: Boolean, check: (List<SemanticsNode>) -> Unit) {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        withContent({
            Box(Modifier.requiredSize(320.dp, 640.dp)) {
                PlayerScreen(
                    station = item.title,
                    state = PlayerScreenView("Connecting", MainControl.PAUSE, true, true, null, null),
                    track = ShownTrack(null, "Song", null, CoverSource.Relay),
                    onClose = {},
                    onMainAction = {},
                    source = TransportSource.HLS_STATION,
                    duration = null,
                    mediaId = "live:${item.id}",
                    onSeek = {},
                    onPrevious = {},
                    onNext = {},
                    hasCurrent = false,
                    onUpNext = {},
                    liveItem = item,
                    showLiveDot = showLiveDot,
                )
            }
        }, useUnmergedTree = true) { nodes -> check(nodes()) }
    }
}
