package org.rainbrook.rainbrook.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.library.newItemsCaseView
import org.rainbrook.rainbrook.page.PageDates
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w600dp-h900dp-mdpi")
class RowLinesUiTest {
    @get:Rule val compose = createComposeRule()

    private data class TextPair(val shown: String, val spoken: String = shown)
    private data class Example(val content: @Composable () -> Unit, val text: List<TextPair>, val episodeRow: Boolean = false)

    @Test fun storedRecordsDrawAndSpeakThePartsOfTheirList() {
        val release = LibraryModel().use { model ->
            val file = File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary")))
            model.update(LibraryEvent.Load(file.readBytes(), null))
            model.view("en").releases.single()
        }.copy(title = "Night album", artist = "Ava Lark", typeWord = "Album", artworkUrl = null, group = MediumGroup.MUSIC)
        val track = release.tracks.single().copy(title = "Night Song", artist = "Ava Lark", durationSeconds = 225,
            releaseTitle = release.title, artworkUrl = null, group = MediumGroup.MUSIC)
        val episode = track.copy(group = MediumGroup.PODCAST, title = "The interview", releaseTitle = "Evening Show",
            pubDate = 1_764_936_000)
        val show = LibraryShowRow(false, "show", "Evening Show", "Ava Lark", null, true, 1u)
        val playlist = PersonalPlaylist("mine", "After dark", 0, listOf(PersonalPlaylistEntry("song", track)))
        val queue = QueueItem(false, MediumGroup.MUSIC, "queued", "feed", "track", "Night Song", "",
            null, "https://example.org/audio", emptyList(), emptyList(), 225.0)
        val live = FeedLiveRow(StationRowState.LiveNow, "live", "Tonight's session", emptyList(), null)
        val minutes = TextPair("3:45", "3 minutes 45 seconds")
        val creditAndTime = TextPair("Ava Lark · 3:45", "Ava Lark, 3 minutes 45 seconds")
        val date = PageDates.date(requireNotNull(episode.pubDate), Locale.US)
        val dateAndTime = TextPair("$date · 3:45", "$date, 3 minutes 45 seconds")
        val releaseCredit = TextPair("Album · Ava Lark", "Album, Ava Lark")
        val browseEpisode = RecentTrackRow(false, "episode", "show", "episode", episode.title, "", false, null, 225,
            SearchListRowTarget.Episode("show", "episode", episode.title), episode.lines(RowList.LibraryEpisodes, "en"))
        val examples = listOf(
            Example({ LibraryTracksSegmentRow(track) {} }, listOf(creditAndTime)),
            Example({ LibraryTracksSegmentRow(episode, RowList.LibraryEpisodes) {} }, listOf(TextPair("Evening Show"), dateAndTime), episodeRow = true),
            Example({ StoredTrackRow(track, RowList.ReleasePage) }, listOf(minutes)),
            Example({ StoredTrackRow(episode, RowList.ShowPage) }, listOf(dateAndTime), episodeRow = true),
            Example({ StoredTrackRow(track, RowList.PlaylistPage) }, listOf(creditAndTime)),
            Example({ StoredTrackRow(episode, RowList.PlaylistPage) }, listOf(creditAndTime)),
            Example({ LibraryTrackRow(track) {} }, listOf(TextPair("Track · Ava Lark · 3:45", "Track, Ava Lark, 3 minutes 45 seconds"))),
            Example({ LibraryTrackRow(episode) {} }, listOf(TextPair("Episode · Evening Show", "Episode, Evening Show"), dateAndTime), episodeRow = true),
            Example({ BrowseTrackRow(browseEpisode) {} }, listOf(TextPair("Evening Show"), dateAndTime), episodeRow = true),
            Example({ LibraryReleaseRow(release) {} }, listOf(releaseCredit)),
            Example({ LibraryReleaseRow(release, RowList.SearchLibrary, "Matched song") {} }, listOf(releaseCredit, TextPair("Matched song"))),
            Example({ LibraryShowEntry(show) {} }, listOf(TextPair("Ava Lark"))),
            Example({ PersonalPlaylistRow(playlist) {} }, listOf(TextPair("1 track"))),
            Example({ QueueItemRow(queue) }, listOf(TextPair("Unknown artist"))),
            Example({ QueueItemRow(queue.copy(group = MediumGroup.PODCAST, artist = "Evening Show")) },
                listOf(TextPair("Evening Show"))),
            Example({ FeedLiveRowView(live, null, {}, {}) }, listOf(TextPair("Tonight's session"))),
        )
        val example = mutableStateOf(examples.first())
        compose.setContent { MaterialTheme { example.value.content() } }
        assertExample(examples.first())
        compose.onAllNodes(hasText("Track")).assertCountEquals(0)
        for (entry in examples.drop(1)) {
            compose.runOnIdle { example.value = entry }
            assertExample(entry)
        }
    }

    @Test fun artistPageRowDrawsTheDotTypeAndYear() {
        val line = rowLines(RowList.EntityPageReleases,
            RowItem(RowItemKind.RELEASE, typeWord = "Album", date = 1_764_936_000, linkState = LinkState.CONFIRMED), "en").single()
        val work = PageWork(false, "album", "Night album", false, null, null, LinkState.CONFIRMED, line,
            SearchListRowTarget.Release("album", "Night album"))
        val example = Example({ PublisherWorkRow(work, {}, {}) }, listOf(TextPair("Album · 2025", "Album, 2025")))
        compose.setContent { MaterialTheme { example.content() } }
        assertExample(example)
        compose.onNodeWithTag("type-dot", useUnmergedTree = true).assertExists()
    }

    @Test fun newTrackRowShowsTheGuestArtist() {
        val view = newItemsCaseView("one new track")
        val row = view.lists.new.sections.single().rows.single()
        val track = view.allTracks.single()
        compose.setContent {
            RainbrookTheme { LibraryNewRow(row, row.pageOpen as FeedPageEvent.Open, track, {}, {}) }
        }
        compose.onNodeWithText("Mara Voss · New track in Low Tide", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Ava Lark", substring = true, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("type-dot", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun newReleaseRowShowsUnknownArtistInTheOutlineColor() {
        val view = newItemsCaseView("a release with no artist does not show the name of the follow")
        val row = view.lists.new.sections.single().rows.single()
        var outline = Color.Unspecified
        compose.setContent {
            RainbrookTheme {
                outline = MaterialTheme.colorScheme.outline
                LibraryNewRow(row, row.pageOpen as FeedPageEvent.Open, null, {}, {})
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNode(hasText("Unknown artist · Album · 2 new tracks") and
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        val text = layouts.single().layoutInput.text
        val span = text.spanStyles.single()
        assertEquals("Unknown artist", text.text.substring(span.start, span.end))
        assertEquals(outline, span.item.color)
    }

    private fun assertExample(example: Example) {
        compose.onAllNodes(hasTestTag("episode-row")).assertCountEquals(if (example.episodeRow) 1 else 0)
        for ((shown, spoken) in example.text) {
            assertTrue(shown, compose.onAllNodes(hasText(shown), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            assertTrue(spoken, compose.onAllNodes(hasText(spoken)).fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Composable
    private fun StoredTrackRow(track: LibraryTrack, list: RowList) {
        val text = privateTrackText(track, "en")
        val title = text?.title ?: track.title
        val lines = track.lines(list, "en")
        if (list == RowList.ShowPage) {
            EpisodeRow(title, track.isExplicit, lines, notStartedEpisodeLook(), null, Color.Gray, null,
                privateMark = text?.mark, more = {}, onClick = {})
        } else if (list == RowList.PlaylistPage) {
            PlaylistTrackRow(title, false, lines, null, CoverSource.PrivateFeed, Color.Gray, false, null,
                privateMark = text?.mark, more = {}, onClick = {})
        } else {
            ReleaseTrackRow(title, false, lines, 1, "00", false, {}, null, Color.Black, Color.Gray,
                privateMark = text?.mark, more = {}, onClick = {})
        }
    }
}
