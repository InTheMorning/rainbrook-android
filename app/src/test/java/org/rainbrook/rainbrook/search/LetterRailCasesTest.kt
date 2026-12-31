package org.rainbrook.rainbrook.search

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class LetterRailCasesTest {
    @Test fun sharedRailCasesUseTheBinding() {
        val file = JSONObject(File(requireNotNull(System.getProperty("musicindex.letterRailCases"))).readText())
        for (key in listOf("letters", "at", "marked", "step")) {
            val cases = file.getJSONArray(key)
            assertTrue(cases.length() > 0)
            for (index in 0 until cases.length()) {
                val case = cases.getJSONObject(index)
                val reverse = case.optBoolean("reverse")
                val actual: Any? = when (key) {
                    "letters" -> JSONArray(railLetters(case.getLong("positions").toUInt(), reverse))
                    "at" -> railLetterAt(when (case.get("fraction")) {
                        "nan" -> Double.NaN
                        "infinity" -> Double.POSITIVE_INFINITY
                        "-infinity" -> Double.NEGATIVE_INFINITY
                        else -> case.getDouble("fraction")
                    }, reverse)
                    "marked" -> railMarkedLetter(case.getString("letter"), case.getLong("positions").toUInt(), reverse)
                    else -> railLetterStep(case.getString("letter"), case.getInt("offset"), reverse)
                }
                val expected = case.get("expected").takeUnless { it == JSONObject.NULL }
                assertEquals("${case.getString("owner")}: ${case.getString("name")}",
                    if (expected is JSONArray) expected.toString() else expected,
                    if (actual is JSONArray) actual.toString() else actual)
            }
        }
    }
}
