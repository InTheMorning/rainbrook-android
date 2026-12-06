package org.rainbrook.rainbrook

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.musicindex_ffi.ValueAmountException
import uniffi.musicindex_ffi.ValueEntry
import uniffi.musicindex_ffi.ValueParts
import uniffi.musicindex_ffi.ValuePayment
import uniffi.musicindex_ffi.ValueSongBlock
import uniffi.musicindex_ffi.splitAmount

/**
 * Runs each case of `value/cases/amounts.json` through the Kotlin binding of musicindex-ffi on the host JVM.
 * scripts/build-musicindex-ffi.sh copies the case file of the pinned musicindex-lib revision. A difference is a
 * defect in the binding or in the crate. Do not change the case file here (musicindex ADR 0117 R-CORE-5 item 1).
 */
class AmountCasesTest {
    @Test
    fun eachAmountCasePasses() {
        val path = System.getProperty("musicindex.amounts")
            ?: error("The system property musicindex.amounts is not set. Run the tests through Gradle.")
        val file = File(path)
        assertTrue("$path is missing. Run scripts/build-musicindex-ffi.sh first.", file.isFile)
        val cases = JSONObject(file.readText()).getJSONArray("cases")
        assertTrue("The case file has no case.", cases.length() > 0)

        val differences = mutableListOf<String>()
        for (index in 0 until cases.length()) {
            val case = cases.getJSONObject(index)
            val expected = if (case.has("error")) case.getString("error") else parts(case.getJSONObject("parts_msat"))
            val actual = try {
                splitAmount(payment(case)).toString()
            } catch (error: ValueAmountException) {
                errorWord(error)
            }
            if (actual != expected) differences += "${case.getString("name")}: expected $expected, got $actual"
        }
        println("AmountCasesTest: ${cases.length()} cases of $path")
        assertEquals("The binding differs from the case file:\n${differences.joinToString("\n")}", 0, differences.size)
    }

    @Test
    fun theDebugLineHasTheProbeNumbers() {
        assertEquals("95000 50000 | 812250 42750", ValueProbe.line())
    }

    private fun payment(case: JSONObject) = ValuePayment(
        amountMsat = case.getLong("amount_msat").toULong(),
        appPercents = doubles(case.getJSONArray("app_percents")),
        episode = entries(case.getJSONArray("episode")),
        songs = objects(case.getJSONArray("songs")).map { song ->
            ValueSongBlock(
                remotePercentage = if (song.isNull("remote_percentage")) null else song.getDouble("remote_percentage"),
                entries = entries(song.getJSONArray("entries")),
            )
        },
    )

    private fun parts(json: JSONObject): String = ValueParts(
        app = ulongs(json.getJSONArray("app")),
        episode = ulongs(json.getJSONArray("episode")),
        songs = (0 until json.getJSONArray("songs").length()).map { ulongs(json.getJSONArray("songs").getJSONArray(it)) },
    ).toString()

    private fun errorWord(error: ValueAmountException): String = when (error) {
        is ValueAmountException.AppPercent -> "app_percent"
        is ValueAmountException.RemotePercentage -> "remote_percentage"
    }

    private fun entries(array: JSONArray) =
        objects(array).map { ValueEntry(share = it.getString("share"), fee = it.getBoolean("fee")) }

    private fun objects(array: JSONArray) = (0 until array.length()).map { array.getJSONObject(it) }

    private fun doubles(array: JSONArray) = (0 until array.length()).map { array.getDouble(it) }

    private fun ulongs(array: JSONArray) = (0 until array.length()).map { array.getLong(it).toULong() }
}
