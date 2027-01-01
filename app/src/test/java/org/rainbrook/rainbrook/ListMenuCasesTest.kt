package org.rainbrook.rainbrook

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.rainbrook.rainbrook.search.jsonValue
import uniffi.musicindex_ffi.*

class ListMenuCasesTest {
    @Test fun phoneListsAndLibraryUseTheSharedCases() {
        val file = cases("phoneLists")
        val rows = file.getJSONArray("rows").objects().map { row ->
            ListRowFacts(row.getString("name"), if (row.isNull("date")) null else row.getLong("date"))
        }
        for (case in file.getJSONArray("cases").objects()) {
            val name = case.getString("name")
            val browse = phoneLayouts.getValue(case.optString("browse_layout", "Tiles"))
            val selections = readListSelections((case.opt("saved_json") as? String)?.toByteArray(), browse)
            withSelections(case, selections).let { selected ->
                val restored = readListSelections(selected.write(), browse)
                for (list in PhoneList.entries) {
                    assertEquals(name, selected.sort(list), restored.sort(list))
                    assertEquals(name, selected.layout(list), restored.layout(list))
                }
                case.optJSONObject("state")?.let { settings ->
                    for (key in settings.keys()) {
                        val list = phoneList(key)
                        val setting = settings.getJSONObject(key)
                        assertEquals(name, phoneSorts.getValue(setting.getString("sort")), restored.sort(list))
                        assertEquals(name, phoneLayouts.getValue(setting.getString("layout")), restored.layout(list))
                    }
                }
                val result = listArrangement(phoneList(case.getString("list")), rows.take(case.getInt("count")),
                    case.optBoolean("complete", true), case.optBoolean("page_order"), restored, case.optString("language", "en"))
                val actual = JSONObject()
                    .put("order", JSONArray(result.order.map { it.toLong() }))
                    .put("layout", phoneLayouts.entries.first { it.value == result.layout }.key)
                    .put("menu", result.menu?.let(::listMenuJSON) ?: JSONObject.NULL)
                assertEquals(name, jsonValue(case.getJSONObject("expected")), jsonValue(actual))
            }
        }
        val defaults = readListSelections(null, ListLayout.TILES).write()
        assertEquals(ListLayout.ROWS, readListSelections(defaults, ListLayout.ROWS).layout(PhoneList.BROWSE_RELEASES))

        for (case in file.getJSONArray("library_cases").objects()) {
            val name = case.getString("name")
            val list = LibraryList.valueOf(case.getString("list").uppercase())
            val state = LibraryMenuState(
                phoneSorts.getValue(case.getString("sort")), listShows.getValue(case.getString("show")),
                phoneLayouts.getValue(case.getString("layout")), case.getLong("row_count").toUInt(),
                case.getLong("selectable_count").toUInt(), case.optBoolean("selecting"),
            )
            val menu = libraryListMenu(list, state, case.optString("language", "en"))
            assertEquals(name, jsonValue(case.get("expected")), jsonValue(menu?.let(::listMenuJSON)))
            if (case.has("ignored_sort")) LibraryModel().use { model ->
                model.update(LibraryEvent.Sort(list, state.sort))
                val before = model.view("en").lists.sorts
                assertTrue(name, model.update(LibraryEvent.Sort(list, phoneSorts.getValue(case.getString("ignored_sort")))).isEmpty())
                assertEquals(name, before, model.view("en").lists.sorts)
            }
        }
    }

    @Test fun theQueueUsesEachSharedMenuStep() {
        val menuCases = cases("queue").getJSONArray("cases").objects()
            .filter { case -> case.getJSONArray("steps").objects().any { it.has("list_menu") } }
        assertTrue(menuCases.isNotEmpty())
        for (case in menuCases) {
            var queue = PlaybackQueue()
            try {
                case.getJSONArray("steps").objects().forEachIndexed { index, step ->
                    val label = "${case.getString("name")} step ${index + 1}"
                    val event = step.getJSONObject("event")
                    val result = when (event.getString("type")) {
                        "read" -> {
                            queue.close()
                            queue = PlaybackQueue.read(event.getJSONObject("body").toString().toByteArray())
                            QueueResult.None
                        }
                        "roundtrip" -> {
                            val stored = queue.toJson()
                            queue.close()
                            queue = PlaybackQueue.read(stored)
                            assertTrue(label, stored.contentEquals(queue.toJson()))
                            QueueResult.None
                        }
                        else -> queue.update(queueEvent(event))
                    }
                    val expected = step.getJSONObject("result")
                    when (expected.getString("type")) {
                        "none" -> assertEquals(label, QueueResult.None, result)
                        "play" -> assertEquals(label, QueueResult.Play(item(expected.getJSONObject("item"))), result)
                        else -> error(expected.toString())
                    }
                    step.optJSONObject("view")?.let { assertQueueView(label, it, queue.view()) }
                    if (step.has("list_menu")) {
                        val menu = queue.listMenu(step.optBoolean("selecting"), step.optString("language", "en"))
                        assertEquals(label, jsonValue(step.get("list_menu")), jsonValue(menu?.let(::listMenuJSON)))
                    }
                }
            } finally {
                queue.close()
            }
        }
    }

    private fun assertQueueView(label: String, expected: JSONObject, view: QueueView) {
        assertEquals(label, expected.getJSONArray("context").objects().map(::item), view.context)
        assertEquals(label, expected.getJSONArray("up_next").objects().map(::item), view.upNext)
        assertEquals(label, expected.getJSONArray("history").objects().map(::item), view.history)
        assertEquals(label, expected.optJSONObject("current")?.let(::item), view.current)
        assertEquals(label, expected.optionalString("current_origin"), view.currentOrigin?.name?.lowercase())
        assertEquals(label, expected.optionalString("context_title"), view.contextTitle)
        val position = if (expected.isNull("context_position")) null else expected.getLong("context_position").toUInt()
        assertEquals(label, position, view.contextPosition)
        assertEquals(label, expected.getDouble("resume_seconds"), view.resumeSeconds, 0.0)
    }

    private fun queueEvent(event: JSONObject): QueueEvent = when (event.getString("type")) {
        "start_context" -> QueueEvent.StartContext(event.getJSONArray("items").objects().map(::item),
            event.getInt("index").toUInt(), event.getString("title"))
        "play_row" -> QueueEvent.PlayRow(QueueSection.valueOf(event.getString("section").uppercase()),
            event.getInt("index").toUInt())
        "set_resume_seconds" -> QueueEvent.SetResumeSeconds(event.getDouble("seconds"))
        "add_to_queue" -> QueueEvent.AddToQueue(event.getJSONArray("items").objects().map(::item))
        "shuffle_up_next" -> QueueEvent.ShuffleUpNext(event.getLong("seed").toULong())
        else -> error(event.toString())
    }

    private fun item(value: JSONObject): QueueItem {
        val url = value.getString("audioURL")
        return QueueItem(
            isExplicit = false, group = MediumGroup.MUSIC, id = value.getString("id"),
            feedGuid = value.getString("feedGuid"), trackGuid = value.getString("trackGuid"),
            title = value.getString("title"), artist = value.optionalString("artist"), imageUrl = null, audioUrl = url,
            candidates = mediaCandidates(ItemMedia(MediaEnclosureInput(url, null), emptyList()), null),
            versions = emptyList(), durationSeconds = null,
        )
    }

    private fun withSelections(case: JSONObject, selections: ListSelections): ListSelections {
        val changes = case.optJSONObject("changes") ?: return selections
        return changes.keys().asSequence().fold(selections) { current, key ->
            val list = phoneList(key)
            val change = changes.getJSONObject(key)
            val sorted = if (change.has("sort")) current.selectSort(list, phoneSorts.getValue(change.getString("sort"))) else current
            if (change.has("layout")) sorted.selectLayout(list, phoneLayouts.getValue(change.getString("layout"))) else sorted
        }
    }

    private fun phoneList(name: String) = PhoneList.valueOf(name.replace(Regex("(?<=[a-z])(?=[A-Z])"), "_").uppercase())
    private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)
    private fun JSONObject.optionalString(key: String) = if (isNull(key)) null else getString(key)

    private fun cases(name: String) = JSONObject(File(requireNotNull(System.getProperty("musicindex.${name}Cases"))).readText())
}
