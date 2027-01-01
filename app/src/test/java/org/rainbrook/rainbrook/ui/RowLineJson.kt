package org.rainbrook.rainbrook.ui

import org.json.JSONArray
import org.json.JSONObject
import uniffi.musicindex_ffi.RowLine
import uniffi.musicindex_ffi.RowPart

/** One row line in the form of the case files of musicindex-lib (musicindex ADR 0180 R-ROWTEXT-1). */
internal fun RowLine.json(): JSONObject = JSONObject()
    .put("dot", dot?.let { JSONObject().put("color", it.color.name.lowercase()).put("hollow", it.hollow) } ?: JSONObject.NULL)
    .put("parts", JSONArray(parts.map { it.json() }))

private fun RowPart.json(): JSONObject = when (this) {
    is RowPart.Type -> part("type").put("word", word)
    is RowPart.Date -> part("date").put("unix_secs", unixSecs).put("part", part.name.lowercase())
    is RowPart.State -> part("state").put("word", word)
    is RowPart.Credit -> part("credit").put("text", text).put("fallback", fallback)
    is RowPart.FeedName -> part("feed_name").put("text", text)
    is RowPart.ItemTitle -> part("item_title").put("text", text)
    is RowPart.NewItem -> part("new_item").put("text", text)
    is RowPart.Count -> part("count").put("kind", kind.name.lowercase()).put("value", value.toLong()).put("text", text)
    is RowPart.Duration -> part("duration").put("secs", secs)
    is RowPart.TimeLeft -> part("time_left").put("text", text)
    is RowPart.Played -> part("played").put("word", word)
    is RowPart.DateRange -> part("date_range").put("oldest", oldest).put("newest", newest)
    is RowPart.LiveNow -> part("live_now").put("word", word)
    is RowPart.StartTime -> part("start_time").put("unix_secs", unixSecs)
}

private fun part(type: String) = JSONObject().put("type", type)

// Row text task 005 lists these fields. Remove them from the expected test data.
internal fun JSONObject.withoutOldRowText(vararg keys: String): JSONObject = apply {
    keys.forEach { remove(it) }
}
