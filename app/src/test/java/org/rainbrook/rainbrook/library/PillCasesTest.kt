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
        "added_to_up_next" -> PillEvent.AddedToUpNext(UpNextPlace.valueOf(v.getString("place").uppercase()),
            v.getInt("tracks").toUInt(), v.unsigned("now_ms"))
        "bell_on" -> PillEvent.BellOn(v.unsigned("undo"), v.getString("feed_guid"), v.getString("title"),
            time(v.getJSONObject("time")), v.unsigned("now_ms"))
        "bell_off" -> PillEvent.BellOff(v.getString("feed_guid"), v.unsigned("now_ms"))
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
                    val expected = step.optJSONObject("result")
                    val label = "${case.getString("name")} step $j"
                    if (expected == null) assertNull(label, end)
                    else when (expected.getString("type")) {
                        "put_back" -> assertEquals(label, UndoEnd.PutBack(expected.unsigned("undo")), end)
                        "discard" -> assertEquals(label, UndoEnd.Discard(expected.unsigned("undo")), end)
                        else -> error("Unknown undo result")
                    }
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
