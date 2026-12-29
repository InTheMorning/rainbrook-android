package org.rainbrook.rainbrook.library

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class PillCasesTest {
    private fun JSONObject.unsigned(key: String) = get(key).toString().toULong()

    private fun time(v: JSONObject): UndoPillTime = when (v.getString("type")) {
        "usual" -> UndoPillTime.Usual
        "at_least" -> UndoPillTime.AtLeast(v.unsigned("ms"))
        "until_next_action" -> UndoPillTime.UntilNextAction
        else -> error("Unknown pill time")
    }

    private fun event(v: JSONObject): PillEvent = when (v.getString("type")) {
        "removed" -> {
            val removal = v.getJSONObject("removal")
            PillEvent.Removed(v.unsigned("undo"),
                Removal(RemovedItem.valueOf(removal.getString("item").uppercase()), removal.getString("title"),
                    removal.getInt("count").toUInt()),
                time(v.getJSONObject("time")), v.unsigned("now_ms"))
        }
        "added" -> {
            val addition = v.getJSONObject("addition")
            val to = addition.getJSONObject("to")
            val destination = when (to.getString("type")) {
                "library_tracks" -> AddedTo.LibraryTracks
                "library_releases" -> AddedTo.LibraryReleases
                "downloads" -> AddedTo.Downloads
                "playlist" -> AddedTo.Playlist(to.getString("title"))
                "up_next" -> AddedTo.UpNext(UpNextPlace.valueOf(to.getString("place").uppercase()))
                "up_next_album" -> AddedTo.UpNextAlbum(to.getString("title"))
                else -> error("Unknown addition destination")
            }
            PillEvent.Added(v.unsigned("undo"),
                Addition(destination, addition.getInt("selected").toUInt(), addition.getInt("added").toUInt()),
                time(v.getJSONObject("time")), v.unsigned("now_ms"))
        }
        "clock" -> PillEvent.Clock(v.unsigned("now_ms"))
        "action" -> PillEvent.Action
        "undo" -> PillEvent.Undo(v.unsigned("undo"), v.unsigned("now_ms"))
        "background" -> PillEvent.Background
        else -> error("Unknown pill event")
    }

    @Test fun sharedPillCases() {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.pillCases"))).readText()).getJSONArray("cases")
        assertTrue(cases.length() > 0)
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            for (key in listOf("name", "owner", "source")) assertTrue(case.getString(key).isNotEmpty())
            val language = case.optString("language", "en")
            PillModel().use { model ->
                assertNull(model.view(language).pill)
                assertNull(model.view(language).undo)
                val steps = case.getJSONArray("steps")
                assertTrue(steps.length() > 0)
                for (j in 0 until steps.length()) {
                    val step = steps.getJSONObject(j)
                    val end = model.update(event(step.getJSONObject("event")))
                    val results = step.getJSONArray("result")
                    val expected = List(results.length()) { index ->
                        val result = results.getJSONObject(index)
                        val undo = result.unsigned("undo")
                        when (result.getString("type")) {
                            "put_back" -> UndoEnd.PutBack(undo)
                            "discard" -> UndoEnd.Discard(undo)
                            "keep_addition" -> UndoEnd.KeepAddition(undo)
                            else -> error("Unknown undo result")
                        }
                    }
                    val label = "${case.getString("name")} step $j"
                    assertEquals(label, expected, end)
                    val view = step.getJSONObject("view")
                    val pill = view.optJSONObject("pill")
                    assertEquals(label, pill?.let { Pill(it.unsigned("number"), it.getString("text"),
                        if (it.isNull("undo")) null else it.unsigned("undo"),
                        if (it.isNull("undo_word")) null else it.getString("undo_word"),
                        if (it.isNull("ends_at_ms")) null else it.unsigned("ends_at_ms")) }, model.view(language).pill)
                    assertEquals(label, if (view.isNull("undo")) null else view.unsigned("undo"), model.view(language).undo)
                }
            }
        }
    }
}
