package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.PlayingSource
import org.rainbrook.rainbrook.relay.ShownTrack
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PlayerLinesUiTest {
    @get:Rule val compose = createComposeRule()

    private val artist = LibraryArtistRoute.Name("artist", "Artist")
    private val release = PlayerReleaseRoute("feed", "Track title", MediumGroup.MUSIC)
    private val lines = mutableStateOf(PlayerLines(artist, false, release, false))
    private val album = mutableStateOf<String?>("Album")
    private val openedArtists = mutableListOf<LibraryArtistRoute>()
    private val openedReleases = mutableListOf<PlayerReleaseRoute>()
    private var plain = Color.Unspecified
    private var accent = Color.Unspecified

    private fun showPlayer(playing: PlayingSource? = null) {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val seek = SeekRow("0:05", "-0:55", "5 seconds", 5.0 / 60.0)
        val screen = PlayerScreenView("Connecting", MainControl.PLAY, true, true, null, seek)
        compose.setContent {
            MaterialTheme {
                plain = MaterialTheme.colorScheme.onSurfaceVariant
                accent = MaterialTheme.colorScheme.primary
                PlayerScreen(station = "Rainbrook", state = screen, onClose = {}, onMainAction = {},
                    track = ShownTrack("Artist", "Track title", null, CoverSource.Index), stationSource = false,
                    source = TransportSource.TRACK, duration = 60.0, mediaId = "track", onSeek = {},
                    onPrevious = {}, onNext = {}, hasCurrent = false, onUpNext = {}, lines = lines.value,
                    album = album.value, playingSource = playing, onArtist = { openedArtists += it }, onRelease = { openedReleases += it })
            }
        }
    }

    @Test fun theArtistAndAlbumLinesOpenTheirRoutesWithPlainText() {
        showPlayer()
        for (text in listOf("Artist", "Album")) {
            val line = compose.onNodeWithText(text).assertHasClickAction()
            assertEquals(Role.Button, line.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
            line.assertHeightIsEqualTo(48.dp)
            compose.onNodeWithText(text, useUnmergedTree = true).performTouchInput { click() }
            assertEquals(plain, color(text))
        }
        compose.onNodeWithText("Track title").assertHasNoClickAction().performTouchInput { click() }
        assertEquals(listOf(artist), openedArtists)
        assertEquals(listOf(release), openedReleases)
    }

    @Test fun theFullTouchAreaOfTheAlbumLineOpensItsRoute() = tapTheEdges("Album").also {
        assertEquals(listOf(release, release), openedReleases)
    }

    @Test fun theFullTouchAreaOfAnArtistLineWithNoAlbumOpensItsRoute() {
        album.value = null
        tapTheEdges("Artist")
        assertEquals(listOf(artist, artist), openedArtists)
    }

    private fun tapTheEdges(text: String) {
        showPlayer()
        compose.onNodeWithText(text).performTouchInput { click(topCenter + Offset(0f, 2f)) }
        compose.onNodeWithText(text).performTouchInput { click(bottomCenter - Offset(0f, 2f)) }
    }

    @Test fun eachLineUsesItsOwnAccentAndRoute() {
        showPlayer()
        compose.runOnIdle { lines.value = PlayerLines(artist, true, null, false) }
        assertEquals(accent, color("Artist"))
        assertEquals(plain, color("Album"))
        val plainAlbum = compose.onNodeWithText("Album").assertHasNoClickAction()
        assertNull(plainAlbum.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        plainAlbum.performTouchInput { click() }
        assertTrue(openedReleases.isEmpty())

        compose.runOnIdle { lines.value = PlayerLines(null, false, release, true) }
        assertEquals(plain, color("Artist"))
        assertEquals(accent, color("Album"))
        val plainArtist = compose.onNodeWithText("Artist").assertHasNoClickAction()
        assertNull(plainArtist.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        plainArtist.performTouchInput { click() }
        assertTrue(openedArtists.isEmpty())
    }

    @Test fun theSourceControlBetweenTheLinesKeepsItsTap() {
        val media = MediaCandidate(MediaCandidateKind.ENCLOSURE, "audio/mpeg", listOf("https://example.org/a.mp3"),
            null, null, null, null, null, null)
        val alternate = media.copy(sources = listOf("https://example.org/b.mp3"), title = "Instrumental", rel = "instrumental")
        val playing = PlayingSource(Unit, "track", SelectionItem.TRACK, listOf(media), listOf(alternate), media.sources.first())
        val selection = playing.selection("en")
        showPlayer(playing)
        compose.onNodeWithText(requireNotNull(selection.currentLabel)).performTouchInput { click() }
        compose.onNodeWithText(selection.versionsTitle).assertExists()
        assertTrue(openedArtists.isEmpty())
        assertTrue(openedReleases.isEmpty())
    }

    @Test fun theAlbumLineDoesNotMoveTheSeekRow() {
        showPlayer()
        val seek = compose.onNodeWithContentDescription("Position")
        val bounds = seek.fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { album.value = null }
        compose.onNodeWithText("Album").assertDoesNotExist()
        assertEquals(bounds, seek.fetchSemanticsNode().boundsInRoot)
    }

    private fun color(text: String): Color {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        return layouts.single().layoutInput.style.color
    }
}
