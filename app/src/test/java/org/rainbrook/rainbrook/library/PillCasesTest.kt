package org.rainbrook.rainbrook.library

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class PillCasesTest {
    private fun event(v: JSONObject): PillEvent = when (v.getString("type")) {
        "removed" -> {
            val removal = v.getJSONObject("removal")
            val time = v.getJSONObject("time")
            PillEvent.Removed(v.getLong("undo").toULong(),
                Removal(RemovedItem.valueOf(removal.getString("item").uppercase()), removal.getString("title"),
                    removal.getInt("count").toUInt()),
                when (time.getString("type")) {
                    "usual" -> UndoPillTime.Usual
                    "at_least" -> UndoPillTime.AtLeast(time.getLong("ms").toULong())
                    "until_next_action" -> UndoPillTime.UntilNextAction
                    else -> error("Unknown pill time")
                }, v.getLong("now_ms").toULong())
        }
        "added_to_up_next" -> PillEvent.AddedToUpNext(UpNextPlace.valueOf(v.getString("place").uppercase()),
            v.getInt("tracks").toUInt(), v.getLong("now_ms").toULong())
        "clock" -> PillEvent.Clock(v.getLong("now_ms").toULong())
        "action" -> PillEvent.Action
        "undo" -> PillEvent.Undo(v.getLong("undo").toULong())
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
                        "put_back" -> assertEquals(label, UndoEnd.PutBack(expected.getLong("undo").toULong()), end)
                        "discard" -> assertEquals(label, UndoEnd.Discard(expected.getLong("undo").toULong()), end)
                        else -> error("Unknown undo result")
                    }
                    val view = step.getJSONObject("view")
                    val pill = view.optJSONObject("pill")
                    assertEquals(label, pill?.let { Pill(it.getLong("number").toULong(), it.getString("text"),
                        if (it.isNull("undo")) null else it.getLong("undo").toULong(),
                        if (it.isNull("undo_word")) null else it.getString("undo_word"),
                        if (it.isNull("ends_at_ms")) null else it.getLong("ends_at_ms").toULong()) }, model.view(language).pill)
                    assertEquals(label, if (view.isNull("undo")) null else view.getLong("undo").toULong(), model.view(language).undo)
                }
            }
        }
    }
}
