package org.rainbrook.rainbrook.ui

import java.io.File
import java.util.Locale
import java.util.TimeZone
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.search.jsonValue
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RowLinesTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val noon = 1_764_936_000L
    private val end = noon + 2 * 86_400

    @Test fun bindingGivesEachSharedCase() {
        val file = File(requireNotNull(System.getProperty("musicindex.rowLinesCases")))
        val cases = JSONObject(file.readText()).getJSONArray("cases")
        assertTrue(cases.length() > 0)
        for (index in 0 until cases.length()) {
            val case = cases.getJSONObject(index)
            val name = case.getString("name")
            val list = case.optJSONObject("list")?.let {
                assertEquals(name, "browse_releases", it.getString("kind"))
                RowList.BrowseReleases(it.getBoolean("singles_only"))
            } ?: lists.getValue(case.getString("list"))
            val actual = rowLines(list, item(case.getJSONObject("item")), case.getString("language"))
            val expected = case.getJSONArray("lines")
            assertEquals(name, expected.length(), actual.size)
            for (lineIndex in actual.indices) {
                assertEquals("$name line $lineIndex", jsonValue(expected[lineIndex]), jsonValue(actual[lineIndex].json()))
            }
        }
    }

    @Test fun writesEachPartInEnglishAndFrench() {
        checkParts(Locale.US, "en", listOf(
            RowPart.Type("Album") to "Album",
            RowPart.Date(noon, RowDatePart.YEAR) to "2025",
            RowPart.Date(noon, RowDatePart.DAY) to "Dec 5, 2025",
            RowPart.State("claim") to "claim",
            RowPart.Credit("Unknown artist", true) to "Unknown artist",
            RowPart.FeedName("Evening Show") to "Evening Show",
            RowPart.ItemTitle("Night Song") to "Night Song",
            RowPart.Count(RowCountKind.TRACK, 12u, "12 tracks") to "12 tracks",
            RowPart.Duration(225) to "3:45",
            RowPart.TimeLeft("3 min left") to "3 min left",
            RowPart.Played("Played") to "Played",
            RowPart.DateRange(noon, end) to "Dec 5 to Dec 7",
            RowPart.LiveNow("Live now") to "Live now",
            RowPart.StartTime(noon + 600) to "Today 12:10 PM · in 10 min",
        ))
        checkParts(Locale.FRANCE, "fr", listOf(
            RowPart.Type("Album") to "Album",
            RowPart.Date(noon, RowDatePart.YEAR) to "2025",
            RowPart.Date(noon, RowDatePart.DAY) to "5 déc. 2025",
            RowPart.State("Revendication") to "Revendication",
            RowPart.Credit("Artiste inconnu", true) to "Artiste inconnu",
            RowPart.FeedName("Le soir") to "Le soir",
            RowPart.ItemTitle("La nuit") to "La nuit",
            RowPart.Count(RowCountKind.TRACK, 12u, "12 pistes") to "12 pistes",
            RowPart.Duration(225) to "3:45",
            RowPart.TimeLeft("Il reste 3 min") to "Il reste 3 min",
            RowPart.Played("Lu") to "Lu",
            RowPart.DateRange(noon, end) to "du 5 déc. au 7 déc.",
            RowPart.LiveNow("En direct") to "En direct",
            RowPart.StartTime(noon + 600) to "Aujourd’hui 12:10 · dans 10 min",
        ))
    }

    @Test fun drawsTheSeparatorAndSpeaksTheDuration() {
        val line = RowLine(null, listOf(RowPart.Credit("Ava Lark", false), RowPart.Duration(225)))
        assertEquals("Ava Lark · 3:45", line.text(Locale.US, "en", noon, utc))
        assertEquals("Ava Lark, 3 minutes 45 seconds", line.spoken(Locale.US, "en", noon, utc))
        assertEquals("Ava Lark, 3 minutes 45 secondes", line.spoken(Locale.FRANCE, "fr", noon, utc))
    }

    private fun checkParts(locale: Locale, language: String, examples: List<Pair<RowPart, String>>) {
        for ((part, expected) in examples) {
            assertEquals(part.toString(), expected, part.text(locale, language, noon, utc)
                .replace('\u00a0', ' ').replace('\u202f', ' '))
        }
    }

    private fun item(json: JSONObject) = RowItem(
        kind = RowItemKind.valueOf(json.getString("kind").uppercase()),
        typeWord = json.optionalText("type_word"),
        dot = json.optJSONObject("dot")?.let {
            RowLineDot(RowDotColor.valueOf(it.getString("color").uppercase()), it.getBoolean("hollow"))
        },
        linkState = json.optionalText("link_state")?.let { LinkState.valueOf(it.uppercase()) },
        credit = json.optionalText("credit"),
        creditUnread = json.optBoolean("credit_unread"),
        feedTitle = json.optionalText("feed_title"),
        itemTitle = json.optionalText("item_title"),
        count = json.optionalLong("count")?.toULong(),
        date = json.optionalLong("date"),
        oldestDate = json.optionalLong("oldest_date"),
        durationSecs = json.optionalLong("duration_secs"),
        live = json.optJSONObject("live")?.let {
            when (val kind = it.getString("kind")) {
                "now" -> RowLive.Now
                "starts" -> RowLive.Starts(it.getLong("unix_secs"))
                else -> error(kind)
            }
        },
        listening = json.optJSONObject("listening")?.let {
            when (val kind = it.getString("kind")) {
                "not_started" -> RowListening.NotStarted
                "started" -> RowListening.Started(it.getLong("position_secs"))
                "played" -> RowListening.Played
                else -> error(kind)
            }
        },
    )

    private fun JSONObject.optionalText(name: String) = if (isNull(name)) null else getString(name)
    private fun JSONObject.optionalLong(name: String) = if (isNull(name)) null else getLong(name)

    private val lists = mapOf(
        "library_artists" to RowList.LibraryArtists,
        "library_releases" to RowList.LibraryReleases,
        "library_tracks" to RowList.LibraryTracks,
        "library_shows" to RowList.LibraryShows,
        "library_episodes" to RowList.LibraryEpisodes,
        "personal_playlists" to RowList.PersonalPlaylists,
        "library_curators" to RowList.LibraryCurators,
        "library_public_playlists" to RowList.LibraryPublicPlaylists,
        "entity_page_releases" to RowList.EntityPageReleases,
        "curator_page_playlists" to RowList.CuratorPagePlaylists,
        "release_page" to RowList.ReleasePage,
        "show_page" to RowList.ShowPage,
        "playlist_page" to RowList.PlaylistPage,
        "singles_page" to RowList.SinglesPage,
        "search_library" to RowList.SearchLibrary,
        "search_releases" to RowList.SearchReleases,
        "search_tracks" to RowList.SearchTracks,
        "search_artists" to RowList.SearchArtists,
        "search_backstage" to RowList.SearchBackstage,
        "search_podcasts" to RowList.SearchPodcasts,
        "browse_singles_groups" to RowList.BrowseSinglesGroups,
        "browse_tracks" to RowList.BrowseTracks,
        "browse_artists" to RowList.BrowseArtists,
        "browse_backstage" to RowList.BrowseBackstage,
        "browse_podcasts" to RowList.BrowsePodcasts,
        "queue" to RowList.Queue,
        "live_items" to RowList.LiveItems,
        "live_page_row" to RowList.LivePageRow,
    )
}
