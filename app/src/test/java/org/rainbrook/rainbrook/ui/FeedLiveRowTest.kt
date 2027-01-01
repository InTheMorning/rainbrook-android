package org.rainbrook.rainbrook.ui

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h800dp")
class FeedLiveRowTest {
    private val group = MediumGroup.PODCAST
    private val header = FeedPageHeader(
        information = null, isExplicit = false, kind = PageKind.RELEASE, title = "Feed title", typeWord = null,
        metadataLine = null, description = "Feed description", subtitle = null, imageUrl = "https://feed.example/cover",
        fundingLinks = emptyList(), actions = PageActions(false, PagePlay.AVAILABLE, null, emptyList(), null, null, null),
    )
    private val audio = MediaCandidate(MediaCandidateKind.ENCLOSURE, "audio/mpeg",
        listOf("https://feed.example/stream.mp3"), null, null, null, null, null, null)
    private val unsupported = audio.copy(mimeType = "application/pdf", sources = listOf("https://feed.example/file.pdf"))
    private val stream = FeedStationState(StationState.Ready("live", "live"), listOf(unsupported, audio), listOf(audio),
        listOf(LiveValueTag("https://feed.example/values", "socket.io")))
    private val playItem = LiveTabRow(
        isExplicit = false, group = group, status = "live", added = false, id = "live", section = LiveTabSection.LIVE_NOW,
        feedGuid = "feed", title = "A long live item title that wraps across several lines", feedTitle = header.title,
        imageUrl = header.imageUrl, scheduledStart = null, scheduledEnd = null, streamUrl = audio.sources.first(),
        candidates = stream.candidates, liveValues = stream.liveValues, showsLiveDot = true, canPlay = true,
        versions = stream.versions,
    )
    private val live = FeedLiveRow(StationRowState.LiveNow, "live", playItem.title, stream.candidates, playItem)
    private val next = live.copy(state = StationRowState.Next(System.currentTimeMillis() / 1000 + 1800), playItem = null)

    @Test fun playbackUsesTheFeedAndItemOfTheSourceThatGivesSound() {
        val station = StationRow(
            id = "station", kind = StationKind.Feed(group, "feed"), name = "Feed title", imageUrl = null,
            state = stream.state, rowState = live.state, liveItemGuid = "live", candidates = stream.candidates,
            versions = stream.versions, liveValues = stream.liveValues, stream = audio.sources.first(),
            alternateStream = null, trackInfo = null, canPlay = true, showsLiveDot = true,
        )
        val nextAudio = audio.copy(sources = listOf("https://feed.example/next.mp3"))
        val nextStream = stream.copy(candidates = listOf(nextAudio))
        val rowB = live.copy(liveItemGuid = "other", candidates = nextStream.candidates)
        val stationB = station.copy(liveItemGuid = rowB.liveItemGuid, candidates = nextStream.candidates)
        val playing = listOf(audio)
        assertTrue(playsLiveItem("feed", live, true, "live:live", "feed", null, emptyList()))
        assertFalse(playsLiveItem("feed", live, false, "live:live", "feed", null, emptyList()))
        assertFalse(playsLiveItem("feed", live, true, "live:other", "feed", null, emptyList()))
        assertFalse(playsLiveItem("feed", live, true, "live:live", "other", null, emptyList()))
        for (selected in listOf(station, stationB)) {
            assertTrue(playsLiveItem("feed", live, true, "station", null, selected, playing))
            assertFalse(playsLiveItem("feed", rowB, true, "station", null, selected, playing))
        }
        val nextWithCandidates = next.copy(candidates = nextStream.candidates)
        assertTrue(playsLiveItem("feed", nextWithCandidates, true, "station", null, stationB, listOf(nextAudio)))
        assertFalse(playsLiveItem("feed", nextWithCandidates, false, "station", null, stationB, listOf(nextAudio)))
        assertFalse(playsLiveItem("feed", nextWithCandidates, true, "station", null, stationB, playing))
        assertTrue(playsLiveItem("feed", rowB.copy(candidates = stream.candidates), true, "station", null, stationB, playing))
        assertTrue(playsLiveItem("feed", live.copy(candidates = emptyList()), true, "station", null, station, playing))
        assertFalse(playsLiveItem("feed", live, false, "station", null, station, playing))
        assertFalse(playsLiveItem("other", live, true, "station", null, station, playing))
        assertFalse(playsLiveItem("feed", live, true, "other-station", null, station, playing))
        assertFalse(playsLiveItem("feed", live, true, "station", null, station.copy(kind = StationKind.Typed), playing))
    }

    @Test fun playUsesThePlayItemFromTheBinding() {
        var started: LiveTabRow? = null
        withContent({ FeedLiveRowView(live, null, { started = it }, { error("Unexpected action") }) }) { nodes ->
            val button = nodes().single { it.hasDescription("Play, ${live.title}") }
            assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
        }
        val item = requireNotNull(started)
        assertEquals(playItem, item)
    }

    @Test fun hlsLiveRowUsesThePlayerPauseControl() = checkPlayingControl(TransportSource.HLS_STATION, "Pause")

    @Test fun icecastLiveRowUsesThePlayerStopControl() = checkPlayingControl(TransportSource.ICECAST_STATION, "Stop")

    private fun checkPlayingControl(source: TransportSource, label: String) {
        var actions = 0
        lateinit var view: View
        val control = playerScreen(PlayerScreenInput(
            PlaybackState.Playing, true, false, source, null, null, null,
        ), "en").control
        withContent({
            view = LocalView.current
            FeedLiveRowView(live, control, { error("Unexpected Play") }, { actions++ })
        }) { nodes ->
            val all = nodes()
            val button = all.single { it.hasDescription("$label, ${live.title}") }
            val bounds = button.boundsInRoot
            assertTrue(bounds.width >= 48f && bounds.height >= 48f)
            assertEquals(button.id, all.single { SemanticsActions.OnClick in it.config }.id)
            view.tap(all.single { it.hasText(live.title) }.boundsInRoot.center)
            assertEquals(0, actions)
            view.tap(bounds.center)
            assertEquals(1, actions)
        }
    }

    @Test fun rowsWithoutAPlayableStreamHaveNoPlayButton() {
        val cases = listOf(
            live.copy(playItem = null) to false,
            live.copy(playItem = playItem.copy(candidates = listOf(unsupported))) to false,
            next to false,
            next to true,
            live.copy(playItem = null) to true,
        )
        for ((row, playing) in cases) {
            val control = if (playing) MainControl.STOP else null
            withContent({ FeedLiveRowView(row, control, {}, {}) }) { nodes ->
                val all = nodes()
                assertTrue(all.any { it.hasText(live.title) })
                assertEquals(playing, all.any { it.hasDescription("Stop, ${live.title}") })
                assertEquals(if (playing) 1 else 0, all.count { SemanticsActions.OnClick in it.config })
                if (playing) assertTrue(all.any { it.hasText("Playing") })
            }
        }
        withContent({ FeedLiveRowView(live.copy(state = StationRowState.OffAir), null, {}, {}) }) { nodes ->
            assertFalse(nodes().any { it.hasText(live.title) })
        }
    }

    @Test fun theLiveRowIsBetweenTheActionRowAndDescription() {
        var pagePlays = 0
        withContent({
            PageHeaderContent({}, artwork = null, title = header.title, play = PagePlay.AVAILABLE,
                onPlay = { pagePlays++ }, onShuffle = null, description = header.description,
                below = { FeedLiveRowView(live, null, {}, {}) })
        }) { nodes ->
            val all = nodes()
            val play = all.single { it.hasText("Play") }
            assertTrue(play.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(1, pagePlays)
            val status = all.single { it.hasText(stationLiveNowText("en")) }.boundsInRoot
            val title = all.single { it.hasText(live.title) }.boundsInRoot
            val description = all.single { it.hasText(requireNotNull(header.description)) }.boundsInRoot
            assertTrue(play.boundsInRoot.bottom <= status.top)
            assertTrue(status.bottom <= title.top)
            assertTrue(title.bottom <= description.top)
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun englishTextWraps() = checkText("en", "Playing", "Stop", "Pause")

    @Test @Config(qualifiers = "fr-w360dp-h800dp") @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun frenchTextWraps() = checkText("fr", "En lecture", "Arrêter", "Pause")

    @Test @Config(qualifiers = "fr-rCA-w360dp-h800dp") @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun canadianFrenchTextWraps() = checkText("fr-CA", "En lecture", "Arrêter", "Pause")

    private fun checkText(language: String, playingLabel: String, stopLabel: String, pauseLabel: String) {
        for ((row, control) in listOf<Pair<FeedLiveRow, MainControl?>>(live to null, live to MainControl.STOP, live to MainControl.PAUSE, next to null)) {
            lateinit var tag: String
            withContent({
                tag = stringResource(R.string.language_tag)
                CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                    Box(Modifier.width(360.dp)) {
                        FeedLiveRowView(row, control, {}, {})
                    }
                }
            }, useUnmergedTree = true) { nodes ->
                assertEquals(language, tag)
                val all = nodes()
                val textNodes = all.filter { SemanticsActions.GetTextLayoutResult in it.config }
                val titleLines = textNodes.filter { node ->
                    val text = node.textLayout().layoutInput.text.text
                    row.title.contains(text)
                }.sortedBy { it.boundsInRoot.top }
                assertTrue(titleLines.size > 1)
                assertEquals(row.title, titleLines.joinToString(" ") { it.textLayout().layoutInput.text.text })
                val label = textNodes.single { node ->
                    val text = node.config.getOrNull(SemanticsProperties.Text)?.singleOrNull()?.text
                    when {
                        control != null -> text == playingLabel
                        row.state == StationRowState.LiveNow -> text == stationLiveNowText(language)
                        else -> text?.startsWith(if (language == "en") "Next:" else "Prochaine diffusion") == true
                    }
                }
                for (node in listOf(label) + titleLines) {
                    val layout = node.textLayout()
                    val bounds = node.boundsInRoot
                    val text = "$language: ${layout.layoutInput.text}"
                    assertFalse(text, layout.multiParagraph.didExceedMaxLines)
                    for (line in 0 until layout.lineCount) {
                        assertFalse(text, layout.isLineEllipsized(line))
                        assertTrue(text, layout.getLineLeft(line) >= 0f && layout.getLineRight(line) <= bounds.width)
                        assertTrue(text, layout.getLineTop(line) >= 0f && layout.getLineBottom(line) <= bounds.height)
                    }
                    assertTrue(text, bounds.left >= 0f && bounds.right <= 360f)
                }
                if (control == MainControl.STOP) assertTrue(all.any { it.hasDescription("$stopLabel, ${row.title}") })
                if (control == MainControl.PAUSE) assertTrue(all.any { it.hasDescription("$pauseLabel, ${row.title}") })
            }
        }
    }

    private fun SemanticsNode.hasText(value: String) =
        config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == value }

    private fun SemanticsNode.hasDescription(value: String) =
        value in config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    private fun SemanticsNode.textLayout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        assertTrue(config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
        return layouts.single()
    }

    private fun View.tap(position: Offset) {
        val time = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(time, time, action, position.x, position.y, 0)
            try {
                dispatchTouchEvent(event)
            } finally {
                event.recycle()
            }
        }
    }
}
