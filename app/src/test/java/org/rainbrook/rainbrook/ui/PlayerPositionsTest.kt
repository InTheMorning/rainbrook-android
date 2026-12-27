package org.rainbrook.rainbrook.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.PlayingSource
import org.rainbrook.rainbrook.player.PlayingSources
import org.rainbrook.rainbrook.relay.ShownTrack
import org.rainbrook.rainbrook.cover.CoverSource
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.*

/** musicindex ADR 0165 R-VIDEO-4 items 1 to 4: the positions of the parts for an Icecast source and an HLS source. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerPositionsTest {
    @get:Rule val compose = createEmptyComposeRule()

    data class Shown(val source: TransportSource, val window: WindowRow?, val playing: PlayingSource?, val live: Boolean,
        val status: String?, val artist: String? = "Artist")

    class PositionsActivity : ComponentActivity() {
        var shown by mutableStateOf(ICECAST)

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            PlaybackCenter.initialize(application)
            setContent {
                MaterialTheme {
                    PlayerScreen(
                        station = "Station",
                        state = PlayerScreenView(shown.status, MainControl.PAUSE, true, true, shown.window, null),
                        track = ShownTrack(shown.artist, "Song", null, CoverSource.Index),
                        onClose = {}, onMainAction = {}, source = shown.source, duration = null, mediaId = "station",
                        onSeek = {}, onPrevious = {}, onNext = {}, hasCurrent = true, onUpNext = {},
                        showLiveDot = shown.live, playingSource = shown.playing,
                    )
                }
            }
        }
    }

    private val hls: Shown get() {
        val stream = MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = null,
            sources = listOf("https://media.example/a.m3u8"), title = null, bitrate = null, height = null, lang = null,
            codecs = null, rel = null)
        val sources = PlayingSources()
        sources.start("station", SelectionItem.TYPED_STATION,
            listOf(stream, stream.copy(sources = listOf("https://media.example/b.mp3"))), emptyList())
        return Shown(TransportSource.HLS_STATION, WINDOW, requireNotNull(sources.state.value), true, null)
    }

    private fun positions(): Map<String, Rect> {
        compose.waitForIdle()
        return compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { node ->
                val name = node.config.getOrNull(SemanticsProperties.TestTag)
                    ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.first()
                    ?: node.config.getOrNull(SemanticsProperties.Text)?.first()?.text
                if (name == null) emptyList() else listOf(name to node.boundsInRoot)
            }.toMap()
    }

    private fun compare(width: Float) {
        val controller = Robolectric.buildActivity(PositionsActivity::class.java).setup()
        try {
            val icecast = positions()
            assertFalse("The empty slot has no semantics.", "Position" in icecast)
            assertEquals(width, icecast.getValue("track-artwork-placeholder").width, 0f)
            val bottom = controller.get().window.decorView.height
            assertTrue("The controls show with no scroll.", icecast.getValue("Boost").bottom <= bottom)
            for (next in listOf(hls, ICECAST.copy(status = "Connecting"), hls.copy(window = null))) {
                compose.runOnIdle { controller.get().shown = next }
                val now = positions()
                assertTrue("Song" in now && "infoButton" in now && "Pause" in now)
                assertEquals("${now - icecast.keys}", icecast, now.filterKeys { it in icecast })
                // ADR 0012 R-LOOK-5 item 5: the status has no space above it.
                now["Connecting"]?.let { assertEquals(now.getValue("Artist").bottom, it.top, 1f) }
                assertEquals(next.window != null, "Position" in now)
            }
        } finally {
            controller.closeComposeActivity()
        }
    }

    @Test fun nothingMovesOnALargePhone() = compare(379f)

    @Test @Config(qualifiers = "w360dp-h640dp-mdpi") fun nothingMovesOnASmallPhone() = compare(192f)

    @Test @Config(qualifiers = "w891dp-h411dp-land-mdpi") fun nothingMovesInLandscape() = compare(331f)

    @Test @Config(fontScale = 2f) fun nothingMovesWithLargeText() = compare(357f)

    @Test fun theStatusIsDirectlyBelowATitleWithNoArtist() {
        val controller = Robolectric.buildActivity(PositionsActivity::class.java).setup()
        try {
            compose.runOnIdle { controller.get().shown = ICECAST.copy(status = "Connecting", artist = null) }
            val now = positions()
            assertFalse("Artist" in now)
            assertEquals("ADR 0012 R-LOOK-5 item 5: an empty artist line leaves no space above the status.",
                now.getValue("Song").bottom, now.getValue("Connecting").top, 1f)
        } finally {
            controller.closeComposeActivity()
        }
    }

    private companion object {
        val ICECAST = Shown(TransportSource.ICECAST_STATION, null, null, false, null)
        val WINDOW = WindowRow(0.0, 100.0, 50.0, 50.0, "0:50 behind live", "50 seconds behind live", true)
    }
}
