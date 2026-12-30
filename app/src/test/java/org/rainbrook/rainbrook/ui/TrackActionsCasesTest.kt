package org.rainbrook.rainbrook.ui

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.PlayBlock
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.TrackRowInput
import uniffi.musicindex_ffi.TrackRowItem
import uniffi.musicindex_ffi.TrackRowPlace
import uniffi.musicindex_ffi.trackRowActions

class TrackActionsCasesTest {
    @Test fun bindingMatchesTrackActionCases() {
        val cases = JSONArray(File(requireNotNull(System.getProperty("musicindex.trackActionsCases"))).readText())
        assertTrue(cases.length() > 0)
        for (index in 0 until cases.length()) {
            val case = cases.getJSONObject(index)
            val name = case.getString("name")
            val input = case.getJSONObject("input")
            val expected = case.getJSONObject("expected")
            val actual = trackRowActions(TrackRowInput(
                if (input.isNull("play_block")) null else PlayBlock.valueOf(input.getString("play_block").uppercase()),
                TrackRowPlace.valueOf(input.getString("place").uppercase()),
                readState(input.getJSONObject("state")),
                input.getBoolean("selecting"),
                input.getBoolean("playable"),
                input.getBoolean("private_feed"),
                input.optBoolean("has_guids", false),
            ), "en")
            assertEquals(name, readItems(expected.getJSONArray("menu")), actual.menu)
            assertEquals(name, readItems(expected.getJSONArray("leading")), actual.leading)
            assertEquals(name, readItems(expected.getJSONArray("trailing")), actual.trailing)
            assertEquals(name, readFullAction(expected, "leading_full"), actual.leadingFull)
            assertEquals(name, readFullAction(expected, "trailing_full"), actual.trailingFull)
            for ((slide, full) in listOf(actual.leading to actual.leadingFull, actual.trailing to actual.trailingFull)) {
                assertTrue(name, actual.menu.containsAll(slide))
                if (full != null) assertEquals(name, slide.firstOrNull()?.action, full)
            }
        }
    }

    private fun readItems(items: JSONArray) = List(items.length()) { index ->
        val item = items.getJSONObject(index)
        TrackRowItem(TrackRowAction.valueOf(item.getString("action").uppercase()),
            item.getString("label"), item.getBoolean("destructive"))
    }

    private fun readFullAction(expected: JSONObject, key: String) =
        if (expected.isNull(key)) null else TrackRowAction.valueOf(expected.getString(key).uppercase())

    private fun readState(state: JSONObject): LibraryItemState = when (state.getString("type")) {
        "not_in_library" -> LibraryItemState.NotInLibrary
        "in_library" -> LibraryItemState.InLibrary
        "queued" -> LibraryItemState.Queued
        "downloaded" -> LibraryItemState.Downloaded
        "failed" -> LibraryItemState.Failed
        "downloading" -> LibraryItemState.Downloading(state.getDouble("fraction"))
        "partly" -> LibraryItemState.Partly(state.getInt("downloaded").toUInt(), state.getInt("of").toUInt())
        else -> error(state.toString())
    }
}
