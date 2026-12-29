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

    private val artist = SearchListRowTarget.ArtistName("artist", "Artist")
    private val track = SearchListRowTarget.Track("feed", "track", "Track title")
    private val release = PlayerReleaseRoute("feed", "Track title", MediumGroup.MUSIC)
    private val context = QueuePage.Target(SearchListRowTarget.Playlist("playlist", "Playlist"))
    private val sourcePage = mutableStateOf<QueuePage?>(context)
    private val lines = mutableStateOf(PlayerLines(artist, false, release, false, track))
    private val album = mutableStateOf<String?>("Album")
    private val openedLines = mutableListOf<SearchListRowTarget>()
    private val openedSources = mutableListOf<QueuePage>()
    private val openedReleases = mutableListOf<PlayerReleaseRoute>()
    private var plain = Color.Unspecified
    private var plainTitle = Color.Unspecified
    private var accent = Color.Unspecified

    private fun showPlayer(playing: PlayingSource? = null, source: TransportSource = TransportSource.TRACK,
        live: LiveTabRow? = null, station: StationKind? = null) {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val seek = SeekRow("0:05", "-0:55", "5 seconds", 5.0 / 60.0)
        val screen = PlayerScreenView("Connecting", MainControl.PLAY, true, true, null, seek)
        compose.setContent {
            MaterialTheme {
                plain = MaterialTheme.colorScheme.onSurfaceVariant
                plainTitle = MaterialTheme.colorScheme.onSurface
                accent = MaterialTheme.colorScheme.primary
                PlayerScreen(station = "Station", state = screen, onClose = {}, onMainAction = {},
                    track = ShownTrack("Artist", "Track title", null, CoverSource.Index), stationSource = station != null,
                    source = source, duration = 60.0, mediaId = "track", onSeek = {},
                    onPrevious = {}, onNext = {}, hasCurrent = false, onUpNext = {}, lines = lines.value,
                    album = album.value, playingSource = playing, contextTitle = "Playlist", contextPage = sourcePage.value,
                    liveItem = live, stationKind = station, onSourcePage = { page, _ -> openedSources += page },
                    onLineTarget = { openedLines += it }, onRelease = { openedReleases += it })
            }
        }
    }

    @Test fun theTopBarAndEachTextLineOpenTheirRoutesWithPlainText() {
        showPlayer()
        for (text in listOf("Playlist", "Track title", "Artist", "Album")) {
            val line = compose.onNodeWithText(text).assertHasClickAction()
            assertEquals(Role.Button, line.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
            line.assertHeightIsEqualTo(48.dp)
            compose.onNodeWithText(text, useUnmergedTree = true).performTouchInput { click() }
            assertEquals(if (text == "Artist" || text == "Album") plain else plainTitle, color(text))
        }
        assertEquals(listOf(context), openedSources)
        assertEquals(listOf(track, artist), openedLines)
        assertEquals(listOf(release), openedReleases)
    }

    @Test fun theFullTouchAreaOfTheTitleLineOpensItsRoute() = tapTheEdges("Track title").also {
        assertEquals(listOf(track, track), openedLines)
    }

    @Test fun theFullTouchAreaOfTheAlbumLineOpensItsRoute() = tapTheEdges("Album").also {
        assertEquals(listOf(release, release), openedReleases)
    }

    @Test fun theFullTouchAreaOfAnArtistLineWithNoAlbumOpensItsRoute() {
        album.value = null
        tapTheEdges("Artist")
        assertEquals(listOf(artist, artist), openedLines)
    }

    private fun tapTheEdges(text: String) {
        showPlayer()
        compose.onNodeWithText(text).performTouchInput { click(topCenter + Offset(0f, 2f)) }
        compose.onNodeWithText(text).performTouchInput { click(bottomCenter - Offset(0f, 2f)) }
    }

    @Test fun eachLineUsesItsOwnAccentAndRoute() {
        showPlayer()
        compose.runOnIdle { lines.value = PlayerLines(artist, true, null, false, track, true) }
        assertEquals(accent, color("Artist"))
        assertEquals(accent, color("Track title"))
        assertEquals(plain, color("Album"))
        val plainAlbum = compose.onNodeWithText("Album").assertHasNoClickAction()
        assertNull(plainAlbum.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        plainAlbum.performTouchInput { click() }
        assertTrue(openedReleases.isEmpty())

        compose.runOnIdle { lines.value = PlayerLines(null, false, release, true) }
        assertEquals(plain, color("Artist"))
        assertEquals(accent, color("Album"))
        assertEquals(plainTitle, color("Track title"))
        val plainArtist = compose.onNodeWithText("Artist").assertHasNoClickAction()
        assertNull(plainArtist.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        plainArtist.performTouchInput { click() }
        val plainTrack = compose.onNodeWithText("Track title").assertHasNoClickAction()
        assertNull(plainTrack.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        plainTrack.performTouchInput { click() }
        assertTrue(openedLines.isEmpty())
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
        assertTrue(openedLines.isEmpty())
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

    @Test fun aLiveBarTitleAndSubtitleShareOneButton() {
        val live = LiveTabRow(isExplicit = false, group = MediumGroup.PODCAST, status = "live", added = false,
            id = "live-item", section = LiveTabSection.LIVE_NOW, feedGuid = "show", title = "Live episode",
            feedTitle = "Live show", imageUrl = null, scheduledStart = null, scheduledEnd = null,
            streamUrl = "https://example.org/live", candidates = emptyList(), liveValues = emptyList(),
            showsLiveDot = true, canPlay = true, versions = emptyList())
        showPlayer(live = live)
        val button = compose.onNode(hasText("Live show") and hasText("Live episode")).assertHasClickAction()
        assertEquals(Role.Button, button.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        val subtitle = compose.onNodeWithText("Live episode", useUnmergedTree = true)
        subtitle.performTouchInput { click() }
        assertEquals(accent, color("Live show"))
        assertEquals(plain, color("Live episode"))
        assertEquals(listOf(QueuePage.Target(SearchListRowTarget.Show("show", "Live show"))), openedSources)
    }

    @Test fun anUnreadableContextPageHasNoButton() {
        sourcePage.value = QueuePage.App("unknown:value")
        showPlayer()
        val bar = compose.onNodeWithText("Playlist").assertHasNoClickAction()
        assertNull(bar.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertEquals(plainTitle, color("Playlist"))
        bar.performTouchInput { click() }
        assertTrue(openedSources.isEmpty())
    }

    @Test fun aPausedFeedStationOpensItsFeed() {
        showPlayer(source = TransportSource.HLS_STATION, station = StationKind.Feed(MediumGroup.MUSIC, "feed"))
        compose.onNodeWithText("Station").assertHasClickAction().performTouchInput { click() }
        assertEquals(accent, color("Station"))
        assertEquals(listOf(QueuePage.Target(SearchListRowTarget.Release("feed", "Station"))), openedSources)
    }

    @Test fun aPlainTitleKeepsItsTapsWhenTheArtistIsAButton() {
        showPlayer()
        val artistLine = compose.onNodeWithText("Artist", useUnmergedTree = true)
        val bounds = artistLine.fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { lines.value = lines.value.copy(title = null) }
        compose.onNodeWithText("Track title").assertHasNoClickAction().performTouchInput { click() }
        assertTrue(openedLines.isEmpty())
        assertEquals(bounds, artistLine.fetchSemanticsNode().boundsInRoot)
    }

    @Test fun theShowTitleKeepsTheSeekRowInPlace() {
        album.value = null
        val show = PlayerReleaseRoute("show", "Show title", MediumGroup.PODCAST)
        lines.value = PlayerLines(null, false, show, false)
        showPlayer(source = TransportSource.EPISODE)
        val seek = compose.onNodeWithContentDescription("Position")
        val bounds = seek.fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { lines.value = lines.value.copy(showTitle = show.title) }
        compose.onNodeWithText(show.title, useUnmergedTree = true).performTouchInput { click() }
        assertEquals(listOf(show), openedReleases)
        assertEquals(bounds, seek.fetchSemanticsNode().boundsInRoot)
    }

    private fun color(text: String): Color {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        return layouts.single().layoutInput.style.color
    }
}
