package org.rainbrook.rainbrook.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.waitingForNetwork
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.relay.ShownTrack
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.MainControl
import uniffi.musicindex_ffi.PlaybackState
import uniffi.musicindex_ffi.PlayerScreenInput
import uniffi.musicindex_ffi.playerScreen
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.TransportSource

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayerScreenTitleTest {
    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private fun topBarTexts(contextTitle: String?): List<String> {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val view = PlayerScreenView("Connecting", MainControl.PLAY, true, true, null, null)
        var titleTexts = emptyList<String>()
        withContent({
            PlayerScreen(
                station = "Station",
                state = view,
                track = ShownTrack("Artist", "Track title", null, CoverSource.Index),
                onClose = {},
                onMainAction = {},
                stationSource = false,
                source = TransportSource.TRACK,
                duration = null,
                mediaId = "track",
                onSeek = {},
                onPrevious = {},
                onNext = {},
                hasCurrent = false,
                onUpNext = {},
                contextTitle = contextTitle,
            )
        }) { nodes ->
            titleTexts = nodes().filter { it.boundsInRoot.top < 120f }.flatMap { it.texts() }
        }
        return titleTexts
    }

    @Test fun onlyRecoveryWithNoNetworkPathShowsTheWaitingStatus() {
        fun status(dropping: Boolean, pathSatisfied: Boolean) = playerScreen(PlayerScreenInput(
            PlaybackState.Connecting, true, waitingForNetwork(dropping, pathSatisfied),
            TransportSource.ICECAST_STATION, null, null, null,
        )).status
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
}
