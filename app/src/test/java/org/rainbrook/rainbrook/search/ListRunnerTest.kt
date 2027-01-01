package org.rainbrook.rainbrook.search

import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.ui.json
import org.rainbrook.rainbrook.ui.withoutOldRowText
import uniffi.musicindex_ffi.*

internal fun jsonValue(value: Any?): Any? = when (value) {
    is JSONObject -> value.keys().asSequence().associateWith { jsonValue(value.get(it)) }
    is org.json.JSONArray -> (0 until value.length()).map { jsonValue(value.get(it)) }
    is Number -> value.toString()
    JSONObject.NULL -> null
    else -> value
}


@OptIn(ExperimentalCoroutinesApi::class)
class ListRunnerTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun list() = SearchList("https://node.example", nodeOptions(0u, byteArrayOf()).list.copy(podcasts = false))
    private val empty = """{"data":[],"pagination":{"has_more":false},"meta":{"api_version":"v1","node_pubkey":"node"}}""".toByteArray()

    private data class CountedView(val language: String, val events: Int)

    private open class CountingBinding : ListBinding<Unit, CountedView> {
        val made = mutableListOf<CountedView>()
        private var events = 0

        override fun view(language: String) = CountedView(language, events).also { made.add(it) }
        override fun update(event: Unit): List<ListEffect> {
            events++
            return emptyList()
        }

        override fun close() = Unit
        override fun response(request: ULong, status: UShort, retryAfter: String?, body: ByteArray, nowMs: ULong) =
            error("Unexpected response")
        override fun networkFailed(request: ULong) = error("Unexpected network error")
        override fun clock(nowMs: ULong): Unit = error("Unexpected timer")
        override fun paused() = error("Unexpected pause")
        override fun resumed(nowMs: ULong) = error("Unexpected resume")
        override fun isClosed(event: Unit) = false
    }

    private open class RevisionBinding : CountingBinding() {
        var revision = 0uL
        override fun viewRevision(): ULong? = revision
    }

    private fun TestScope.countingRunner(
        binding: CountingBinding,
        dispatcher: TestDispatcher,
        language: MutableStateFlow<String> = MutableStateFlow("en"),
    ) = ListRunner(binding, { _, _, _ -> error("Unexpected request") }, { testScheduler.currentTime },
        backgroundScope, dispatcher, dispatcher, language)

    @Test fun dispatchMakesOneViewForEachBatch() = runTest {
        val binding = CountingBinding()
        val runner = countingRunner(binding, StandardTestDispatcher(testScheduler))
        runCurrent()
        assertSame(binding.made.single(), runner.views.value)

        val before = runner.views.value
        runner.dispatch { view ->
            assertSame(before, view)
            listOf(Unit)
        }
        assertEquals(2, binding.made.size)
        assertEquals(CountedView("en", 1), runner.views.value)

        runner.dispatch { emptyList() }
        assertEquals(3, binding.made.size)
    }

    @Test fun sendGivesBothCallbacksTheViewsOfTheBatch() = runTest {
        val binding = CountingBinding()
        val runner = countingRunner(binding, StandardTestDispatcher(testScheduler))
        runCurrent()
        val published = runner.views.value
        var afterCalled = false

        runner.send(build = { before ->
            assertSame(published, before)
            listOf(Unit, Unit)
        }, after = { before, after ->
            assertSame(published, before)
            assertSame(binding.made.last(), after)
            assertSame(runner.views.value, after)
            afterCalled = true
        })
        runCurrent()

        assertTrue(afterCalled)
        assertEquals(listOf(CountedView("en", 0), CountedView("en", 2)), binding.made)
    }

    @Test fun dispatchRefreshesTheLanguageBeforeTheCollectorRuns() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val language = MutableStateFlow("en")
        val binding = CountingBinding()
        val runner = countingRunner(binding, dispatcher, language)
        runCurrent()

        withContext(dispatcher) {
            language.value = "fr"
            assertEquals("en", runner.views.value.language)
            runner.dispatch { before ->
                assertEquals(CountedView("fr", 0), before)
                assertSame(before, runner.views.value)
                listOf(Unit)
            }
        }
        runCurrent()

        assertEquals(listOf(CountedView("en", 0), CountedView("fr", 0), CountedView("fr", 1)), binding.made)
        assertEquals(CountedView("fr", 1), runner.views.value)
    }

    @Test fun equalRevisionKeepsTheViewAndRunsEffects() = runTest {
        var wakes = 0
        val binding = object : RevisionBinding() {
            override fun update(event: Unit): List<ListEffect> {
                super.update(event)
                return if (wakes == 0) listOf(ListEffect.WakeAt(1uL)) else emptyList()
            }

            override fun clock(nowMs: ULong) {
                wakes++
            }
        }
        val runner = countingRunner(binding, StandardTestDispatcher(testScheduler))
        val published = runner.views.value

        runner.send(Unit)
        runCurrent()
        assertEquals(1, binding.made.size)
        assertSame(published, runner.views.value)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, wakes)
        assertEquals(1, binding.made.size)

        binding.revision++
        runner.send(Unit)
        runCurrent()
        assertEquals(2, binding.made.size)
        assertEquals(CountedView("en", 3), runner.views.value)
        assertSame(binding.made.last(), runner.views.value)
        runner.close()
        runCurrent()
    }

    @Test fun equalRevisionGivesBothBatchCallbacksThePublishedView() = runTest {
        val binding = RevisionBinding()
        val runner = countingRunner(binding, StandardTestDispatcher(testScheduler))
        val published = runner.views.value

        runner.dispatch { view ->
            assertSame(published, view)
            listOf(Unit)
        }
        var afterCalled = false
        runner.send(build = { view ->
            assertSame(published, view)
            listOf(Unit)
        }, after = { before, after ->
            assertSame(published, before)
            assertSame(published, after)
            afterCalled = true
        })
        runCurrent()

        assertTrue(afterCalled)
        assertEquals(1, binding.made.size)
        assertSame(published, runner.views.value)
    }

    @Test fun languageChangeMakesOneViewWithAnEqualRevision() = runTest {
        val binding = RevisionBinding()
        val language = MutableStateFlow("en")
        val runner = countingRunner(binding, StandardTestDispatcher(testScheduler), language)
        runCurrent()

        language.value = "fr"
        runCurrent()
        runner.send(Unit)
        runCurrent()

        assertEquals(listOf(CountedView("en", 0), CountedView("fr", 0)), binding.made)
        assertSame(binding.made.last(), runner.views.value)
    }

    @Test fun replacementMakesAViewWithAnEqualRevision() = runTest {
        val binding = RevisionBinding()
        val runner = countingRunner(binding, StandardTestDispatcher(testScheduler))
        val replacement = RevisionBinding()

        runner.replace({ _, _, _ -> error("Unexpected request") }) { replacement to listOf(Unit) }
        runner.send(Unit)
        runCurrent()

        assertEquals(1, binding.made.size)
        assertEquals(CountedView("en", 1), replacement.made.single())
        assertSame(replacement.made.single(), runner.views.value)
    }

    @Test fun changeDuringViewMakesAnotherViewOnTheNextEvent() = runTest {
        val binding = object : RevisionBinding() {
            override fun view(language: String): CountedView {
                val view = super.view(language)
                if (made.size == 2) revision++
                return view
            }
        }
        val runner = countingRunner(binding, StandardTestDispatcher(testScheduler))
        binding.revision++

        repeat(3) {
            runner.send(Unit)
            runCurrent()
        }

        assertEquals(listOf(CountedView("en", 0), CountedView("en", 1), CountedView("en", 2)), binding.made)
        assertSame(binding.made.last(), runner.views.value)
    }

    @Test fun libraryKeepsTheViewUntilTheModelRevisionChanges() = runTest {
        val track = LibraryModel().use { seed ->
            val fixture = File(requireNotNull(System.getProperty("musicindex.iphoneLibrary")))
            seed.update(LibraryEvent.Load(fixture.readBytes(), null))
            seed.view("en").singleTracks.first()
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val binding = LibraryBinding(LibraryModel(), LibraryFiles(temporary.newFolder()))
        val runner = ListRunner(binding, { _, _, _ -> error("Unexpected request") }, { testScheduler.currentTime },
            backgroundScope, dispatcher, dispatcher, MutableStateFlow("en"))
        try {
            val revision = runner.read(binding::viewRevision)
            val published = runner.views.value

            runner.send(LibraryEvent.RemoveTrack(track.trackGuid))
            runCurrent()
            assertEquals(revision, runner.read(binding::viewRevision))
            assertSame(published, runner.views.value)

            runner.send(LibraryEvent.AddTrack(track))
            runCurrent()
            assertNotEquals(revision, runner.read(binding::viewRevision))
            assertNotSame(published, runner.views.value)
            assertEquals(listOf(track.trackGuid), runner.views.value.singleTracks.map { it.trackGuid })
        } finally {
            runner.close()
            runCurrent()
        }
    }

    @Test fun languageChangePublishesAViewWithoutAnEventOrRequest() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val language = MutableStateFlow("en")
        val tags = mutableListOf<String>()
        val original = SearchListBinding(list())
        val binding = object : ListBinding<SearchListEvent, SearchListView> by original {
            override fun view(language: String): SearchListView {
                tags.add(language)
                return original.view(language).copy(filter = FilterState.TooManyExclusions(language))
            }

            override fun update(event: SearchListEvent): List<ListEffect> =
                error("A language change must not send an event")
        }
        val runner = ListRunner(binding, { _, _, _ -> error("A language change must not send a request") },
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language)
        runCurrent()
        assertEquals(listOf("en"), tags)
        assertEquals(FilterState.TooManyExclusions("en"), runner.views.value.filter)

        language.value = "fr"
        runCurrent()

        assertEquals(listOf("en", "fr"), tags)
        assertEquals(FilterState.TooManyExclusions("fr"), runner.views.value.filter)
        runner.close()
        runCurrent()
    }

    @Test fun sendsEffectUrlsAndPublishesTheCaseRows() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val steps = searchCaseSteps("one page of each request gives the rows of each scope")
        val effects = steps.getJSONObject(0).getJSONArray("effects")
        val responses = (1 until steps.length()).associate { index ->
            val event = steps.getJSONObject(index).getJSONObject("event")
            event.getLong("request") to event.getJSONObject("body").toString().toByteArray()
        }
        val urls = mutableListOf<String>()
        val runner = ListRunner(SearchListBinding(list()), { url, body, _ ->
            assertNull(body)
            urls.add(url)
            val request = (0 until effects.length()).first { effects.getJSONObject(it).getString("url") == url } + 1L
            HttpResult(200, responses.getValue(request))
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runner.send(SearchListEvent.Open("rain"))
        runCurrent()
        assertEquals((0 until effects.length()).map { effects.getJSONObject(it).getString("url") }, urls)
        val expected = steps.getJSONObject(steps.length() - 1).getJSONObject("view")
        runner.views.value.scopes.forEach { scope ->
            val rows = expected.optJSONObject(scope.scope.name.lowercase())?.optJSONArray("rows")
            assertEquals(if (rows == null) emptyList<String>() else (0 until rows.length()).map { rows.getString(it) }, scope.rows.map { it.id })
        }
        runner.close()
        runCurrent()
    }

    @Test fun pauseDefersOpenAndLoadUntilResume() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var calls = 0
        val runner = ListRunner(SearchListBinding(list()), { _, _, _ -> calls++; HttpResult(200, empty) },
            { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runner.send(SearchListEvent.AppPaused)
        runner.send(SearchListEvent.Open("rain"))
        runner.send(SearchListEvent.LoadMore(SearchListScope.TRACKS))
        runCurrent()
        assertEquals(0, calls)
        runner.send(SearchListEvent.AppResumed(0u))
        runCurrent()
        assertEquals(3, calls)
        runner.send(SearchListEvent.AppPaused)
        runner.send(SearchListEvent.Open("snow"))
        runCurrent()
        assertEquals(3, calls)
        runner.send(SearchListEvent.AppResumed(0u))
        runCurrent()
        assertEquals(6, calls)
        runner.close()
        runCurrent()
    }

    @Test fun pauseDefersAnAvailableNextPage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val steps = searchCaseSteps("a new page adds rows, and the IDs of the earlier rows do not change")
        val page = steps.getJSONObject(3).getJSONObject("event").body()
        var calls = 0
        val runner = ListRunner(SearchListBinding(list()), { url, _, _ ->
            calls++
            HttpResult(200, if (url.contains("type=feed") && calls <= 3) page else empty)
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runner.send(SearchListEvent.Open("rain"))
        runCurrent()
        assertEquals(3, calls)
        assertTrue(runner.views.value.scopes.first().canLoadMore)
        runner.send(SearchListEvent.AppPaused)
        runner.send(SearchListEvent.LoadMore(SearchListScope.RELEASES))
        runCurrent()
        assertEquals(3, calls)
        runner.send(SearchListEvent.AppResumed(0u))
        runCurrent()
        assertEquals(4, calls)
        runner.close()
        runCurrent()
    }

    @Test fun retryAfterUsesTheWakeTime() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var calls = 0
        val runner = ListRunner(SearchListBinding(list()), { url, _, _ ->
            calls++
            if (calls <= 3 && url.contains("type=feed")) HttpResult(429, empty, "5") else HttpResult(200, empty)
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runner.send(SearchListEvent.Open("rain"))
        runCurrent()
        assertEquals(3, calls)
        assertTrue(runner.views.value.scopes.first().state is ListState.Paused)
        advanceTimeBy(4999)
        runCurrent()
        assertEquals(3, calls)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(4, calls)
        assertEquals(ListState.Idle, runner.views.value.scopes.first().state)
        runner.close()
        runCurrent()
    }

    @Test fun ioFailureBecomesNetworkFailed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val runner = ListRunner(SearchListBinding(list()), { _, _, _ -> throw IOException("offline") },
            { 0 }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runner.send(SearchListEvent.Open("rain"))
        runCurrent()
        assertTrue(runner.views.value.scopes.all { it.state is ListState.Failed })
        runner.close()
        runCurrent()
    }

    @Test fun closedAbortsRequestsAndIgnoresALateResponse() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val started = CountDownLatch(3)
        val aborted = CountDownLatch(3)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(3)
        val runner = ListRunner(SearchListBinding(list()), { _, _, abort ->
            abort.register { aborted.countDown(); release.countDown() }
            started.countDown()
            try { release.await(5, TimeUnit.SECONDS) } catch (_: InterruptedException) { }
            finished.countDown()
            HttpResult(200, empty)
        }, { 0 }, backgroundScope, dispatcher, Dispatchers.IO, language = MutableStateFlow("en"))
        try {
            runner.send(SearchListEvent.Open("rain"))
            runCurrent()
            assertTrue(started.await(5, TimeUnit.SECONDS))
            runner.send(SearchListEvent.Closed)
            runCurrent()
            assertTrue(aborted.await(5, TimeUnit.SECONDS))
            val closed = runner.views.value
            assertTrue(finished.await(5, TimeUnit.SECONDS))
            runner.send(SearchListEvent.Response(1u, 200u, null, empty, 0u))
            runCurrent()
            assertEquals(closed, runner.views.value)
            assertTrue(closed.scopes.all { it.rows.isEmpty() && it.state == ListState.Idle })
        } finally {
            release.countDown()
            runner.close()
            runCurrent()
        }
    }
    @Test fun canceledRequestDoesNotReportNetworkFailed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val source = NodeOptionsBinding(NodeOptionsRead("https://node.example"))
        var failures = 0
        val binding = object : ListBinding<NodeOptionsEvent, NodeOptionsView> by source {
            override fun networkFailed(request: ULong): NodeOptionsEvent {
                failures++
                return source.networkFailed(request)
            }
        }
        val runner = ListRunner(binding, { _, _, abort ->
            abort.register { release.countDown() }
            started.countDown()
            try {
                release.await(5, TimeUnit.SECONDS)
            } finally {
                finished.countDown()
            }
            throw IOException("The request was canceled.")
        }, { 0 }, backgroundScope, dispatcher, Dispatchers.IO, MutableStateFlow("en"))
        try {
            runner.send(NodeOptionsEvent.Open)
            runCurrent()
            assertTrue("musicindex ADR 0125 R-API-4", started.await(5, TimeUnit.SECONDS))
            runner.send(NodeOptionsEvent.Closed)
            runCurrent()
            assertTrue("musicindex ADR 0125 R-API-4", finished.await(5, TimeUnit.SECONDS))
            runCurrent()
            assertEquals("musicindex ADR 0125 R-API-4", 0, failures)
            assertEquals("musicindex ADR 0125 R-API-4", NodeOptionsState.Idle, runner.views.value.state)
        } finally {
            release.countDown()
            runner.close()
        }
    }

    @Test fun recentFeedsCasesRunThroughTheTransport() = runTest {
        var list: RecentFeedsList? = null
        var kept: SinglesPage? = null
        replayCases("musicindex.recentFeedsCases", { RecentFeedsBinding(RecentFeedsList(it).also { made -> list = made }) }, ::recentEvent,
            afterStep = { step, view, language -> kept = checkSingles(requireNotNull(list), step, view, kept, language) }) { view ->
            JSONObject().put("rows", org.json.JSONArray(view.rows.map { row ->
                JSONObject().put("id", row.id).put("feed_guid", row.feedGuid).put("title", row.title)
                    .put("image_url", row.imageUrl ?: JSONObject.NULL).put("release_date", row.releaseDate ?: JSONObject.NULL)
                    .put("lines", JSONArray(row.lines.map { it.json() }))
                    .put("confirmed_publisher", publisher(row.confirmedPublisher))
                    .put("unconfirmed_publisher", publisher(row.unconfirmedPublisher))
                    .put("newest_item_at", row.newestItemAt ?: JSONObject.NULL).put("kind", row.kind?.name?.lowercase() ?: JSONObject.NULL)
            })).put("state", stateJson(view.state)).put("has_more", view.hasMore).put("can_load_more", view.canLoadMore)
                .put("row_ids", JSONArray(view.rows.map { it.id })).put("items", JSONArray(view.items.map(::recentItem)))
                .put("release_filters", JSONArray(view.releaseFilters.map {
                    JSONObject().put("filter", it.filter.name.lowercase()).put("label", it.label).put("selected", it.selected)
                })).put("filter_no_row", view.filter == FilterState.NoRow).put("sections", sections(view.sections))
                .apply { view.note?.let { put("note", it) } }
                .put("marks", JSONArray(view.rows.map { it.isExplicit })).put("explicit_unknown", view.explicitUnknown)
                .put("layout", layoutText(view.layout)).put("menu", view.menu?.let(::menuJson) ?: JSONObject.NULL)
                .put("section_lists", JSONArray(view.sections.map(::sectionControls)))
        }
    }

    private fun layoutText(layout: ListLayout): String = when (layout) {
        ListLayout.ROWS -> "Rows"
        ListLayout.TILES -> "Tiles"
    }

    private fun sortText(sort: ListSort): String = when (sort) {
        ListSort.A_TO_Z -> "AToZ"
        ListSort.Z_TO_A -> "ZToA"
        ListSort.NEWEST -> "Newest"
        ListSort.OLDEST -> "Oldest"
        ListSort.PAGE_ORDER -> "PageOrder"
        ListSort.PAGE_ORDER_REVERSED -> "PageOrderReversed"
    }

    private fun menuJson(menu: ListMenu) = caseObject(
        "sort_title" to menu.sortTitle, "view_title" to menu.viewTitle, "sort_name" to menu.sortName,
        "layout" to layoutText(menu.layout), "accessible_name" to menu.accessibleName,
        "sorts" to JSONArray(menu.sorts.map { caseObject(
            "sort" to sortText(it.sort), "label" to it.label, "checked" to it.checked,
        ) }),
        "layouts" to JSONArray(menu.layouts.map { caseObject(
            "layout" to layoutText(it.layout), "label" to it.label, "checked" to it.checked,
        ) }),
    )

    private fun arrangementJson(order: List<UInt>, layout: ListLayout, menu: ListMenu?) = caseObject(
        "order" to JSONArray(order.map { it.toLong() }), "layout" to layoutText(layout), "menu" to menu?.let(::menuJson),
    )

    private fun sectionControls(section: ReleaseSection) = arrangementJson(section.rows, section.layout, section.menu)

    private fun listSelections(event: JSONObject) = readListSelections(
        event.nullableString("saved_json")?.toByteArray(),
        ListLayout.valueOf(event.optString("browse_layout", "Tiles").uppercase()),
    )

    private fun sections(sections: List<ReleaseSection>) = JSONArray(sections.map { section ->
        JSONObject().put("kind", section.kind.name.lowercase()).put("title", section.title)
            .put("count", section.count?.toLong() ?: JSONObject.NULL).put("rows", JSONArray(section.rows.map { it.toLong() }))
    })

    private fun recentItem(item: RecentFeedItem): JSONObject = when (item) {
        is RecentFeedItem.Release -> JSONObject().put("row", item.row.toLong())
        is RecentFeedItem.Singles -> item.group.let { group ->
            JSONObject().put("id", group.id).put("artist", group.artist).put("rows", JSONArray(group.rows.map { it.toLong() }))
                .put("newest_date", group.newestDate).put("oldest_date", group.oldestDate).put("open", group.open)
                .put("count_text", group.countText).put("cover_image_urls", JSONArray(group.coverImageUrls))
                .put("target", singlesTarget(group.target))
        }
    }

    private fun singlesTarget(target: SearchListRowTarget): JSONObject = when (target) {
        is SearchListRowTarget.ArtistPublisher -> JSONObject().put("feed_guid", target.feedGuid).put("name", target.name)
        is SearchListRowTarget.ArtistName -> JSONObject().put("artist_key", target.artistKey).put("name", target.name)
        is SearchListRowTarget.Search -> JSONObject().put("query", target.query)
        else -> error("Unexpected target $target")
    }

    private fun singlesPage(page: SinglesPage?): Any = page?.let {
        JSONObject().put("artist", it.artist).put("newest_date", it.newestDate).put("oldest_date", it.oldestDate)
            .put("rows", JSONArray(it.rows.map { row -> row.id })).put("play_label", it.playLabel).put("all_label", it.allLabel)
            .put("all_target", singlesTarget(it.allTarget))
    } ?: JSONObject.NULL

    /** Runs the group page and label checks of one step (musicindex ADR 0169). Gives the page that the step keeps. */
    private fun checkSingles(list: RecentFeedsList, step: JSONObject, view: RecentFeedsView, kept: SinglesPage?, language: String): SinglesPage? {
        var page = kept
        fun checks(key: String) = step.optJSONArray(key)?.let { values -> List(values.length()) { values.getJSONObject(it) } }.orEmpty()
        checks("pages").forEach { check ->
            val actual = list.singlesPage(check.getString("id"), if (check.isNull("count")) null else check.getInt("count").toUInt(), language)
            assertEquals(jsonValue(check.get("expected")), jsonValue(singlesPage(actual)))
            if (check.optBoolean("keep")) page = actual
        }
        if (step.has("kept_page")) assertEquals(jsonValue(step.get("kept_page")), jsonValue(singlesPage(page)))
        checks("group_labels").forEach { check ->
            val group = view.items.filterIsInstance<RecentFeedItem.Singles>().single { it.group.id == check.getString("id") }.group
            assertEquals(check.getString("expected"), singlesGroupLabel(group, check.getString("dates"), language))
        }
        return page
    }

    @Test fun singlesSpanCases() {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.recentFeedsCases"))).readText()).getJSONArray("span_cases")
        fun day(value: JSONObject) = SpanDay(value.getInt("year"), value.getInt("month").toUInt(), value.getInt("day").toUInt(),
            value.getString("month_day_text"), value.getString("date_text"))
        for (index in 0 until cases.length()) {
            val case = cases.getJSONObject(index)
            assertEquals(case.getString("name"), case.getString("expected"),
                singlesSpanText(day(case.getJSONObject("oldest")), day(case.getJSONObject("newest")), case.getString("language")))
        }
    }

    @Test fun recentTracksCasesRunThroughTheTransport() = runTest {
        replayCases("musicindex.recentTracksCases", { RecentTracksBinding(RecentTracksList(it)) }, ::tracksEvent) { view ->
            JSONObject().put("filter", when (view.filter) {
                FilterState.Off -> "off"
                FilterState.Full -> "full"
                is FilterState.Partial -> "partial"
                FilterState.NoRow -> "no_row"
                is FilterState.TooManyExclusions -> "too_many_exclusions"
            }).put("rows", org.json.JSONArray(view.rows.map { row ->
                val target = row.target as SearchListRowTarget.Release
                JSONObject().put("id", row.id).put("feed_guid", row.feedGuid).put("track_guid", row.trackGuid)
                    .put("title", row.title).put("image_url", row.imageUrl ?: JSONObject.NULL)
                    .put("lines", JSONArray(row.lines.map { it.json() }))
                    .put("target", JSONObject().put("kind", "release").put("feed_guid", target.feedGuid).put("title", target.title))
            })).put("state", stateJson(view.state)).put("has_more", view.hasMore).put("can_load_more", view.canLoadMore)
        }
    }

    private fun tracksEvent(event: JSONObject): RecentTracksEvent = when (event.getString("type")) {
        "filter" -> RecentTracksEvent.Filter(caseFilter(event))
        "open" -> RecentTracksEvent.Open
        "load_more" -> RecentTracksEvent.LoadMore
        "response" -> RecentTracksEvent.Response(event.getLong("request").toULong(), event.getInt("status").toUShort(),
            event.nullableString("retry_after"), event.body(), event.optLong("now_ms").toULong())
        "network_failed" -> RecentTracksEvent.NetworkFailed(event.getLong("request").toULong())
        "clock" -> RecentTracksEvent.Clock(event.getLong("now_ms").toULong())
        "closed" -> RecentTracksEvent.Closed
        "app_paused" -> RecentTracksEvent.AppPaused
        "app_resumed" -> RecentTracksEvent.AppResumed(event.getLong("now_ms").toULong())
        else -> error(event.toString())
    }

    @Test fun artistBrowseCasesRunThroughTheTransport() = runTest {
        replayCases("musicindex.artistBrowseCases", { ArtistBrowseBinding(ArtistBrowseList(it, nodeOptions(0u, byteArrayOf()))) },
            ::browseEvent,
            caseBinding = { base, case ->
                case.checkKeys("name", "owner", "source", "steps", "group", "artist_newest", "sort", "browse_agreed_role_other_than")
                val options = nodeOptions(0u, byteArrayOf()).copy(
                    sort = case.optBoolean("sort", true),
                    artistNewest = case.getBoolean("artist_newest"),
                    browseAgreedRoleOtherThan = case.optBoolean("browse_agreed_role_other_than"),
                )
                val list = when (case.optString("group", "artists")) {
                    "backstage" -> ArtistBrowseList.backstage(base, options)
                    "artists" -> ArtistBrowseList(base, options)
                    else -> error("Unknown browse group.")
                }
                ArtistBrowseBinding(list)
            }) { view ->
            JSONObject().put("filter", when (view.filter) {
                FilterState.Off -> "off"
                FilterState.Full -> "full"
                else -> error("Unexpected filter state")
            }).put("sort", view.sort.name.lowercase()).put("layout", layoutText(view.layout))
                .put("menu", view.menu?.let(::menuJson) ?: JSONObject.NULL).put("row_ids", JSONArray(view.rows.map { it.id }))
                .put("rows", org.json.JSONArray(view.rows.map { row ->
                    JSONObject().put("id", row.id).put("name", row.name).put("image_url", row.imageUrl ?: JSONObject.NULL)
                        .put("cover_image_urls", JSONArray(row.coverImageUrls))
                        .put("dot", row.dot.name.lowercase())
                        .put("lines", JSONArray(row.lines.map { it.json() }))
                        .put("link_state", row.linkState?.name?.lowercase() ?: JSONObject.NULL)
                        .put("heading", row.heading ?: JSONObject.NULL).put("target", when (val target = row.target) {
                            is SearchListRowTarget.ArtistName -> JSONObject().put("kind", "artist_name")
                                .put("artist_key", target.artistKey).put("name", target.name)
                            is SearchListRowTarget.ArtistPublisher -> JSONObject().put("kind", "artist_publisher")
                                .put("feed_guid", target.feedGuid).put("name", target.name)
                            is SearchListRowTarget.Curator -> JSONObject().put("kind", "curator")
                                .put("feed_guid", target.feedGuid).put("name", target.name)
                            else -> error("Unexpected artist target")
                        })
                })).put("state", stateJson(view.state)).put("has_more", view.hasMore).put("can_load_more", view.canLoadMore)
                .put("groups", org.json.JSONArray(view.groups.map {
                    JSONObject().put("id", it.id).put("letter", it.letter).put("first_row", it.firstRow.toLong())
                        .put("rows", it.rows.toLong())
                })).put("shows_letter_rail", view.showsLetterRail)
                .put("earlier_state", stateJson(view.earlierState)).put("has_earlier", view.hasEarlier)
                .put("can_load_earlier", view.canLoadEarlier).put("jump", view.jump?.let {
                    JSONObject().put("number", it.number.toLong()).put("row_id", it.rowId)
                } ?: JSONObject.NULL)
                .put("marks", JSONArray(view.rows.map { it.isExplicit })).put("explicit_unknown", view.explicitUnknown)
        }
    }

    private fun browseEvent(event: JSONObject): ArtistBrowseEvent = when (event.checkKeys(
        "type", "text", "show_explicit", "capabilities", "browse_layout", "saved_json", "letter", "request", "status",
        "retry_after", "body", "body_text", "now_ms",
    ).getString("type")) {
        "open" -> ArtistBrowseEvent.Open
        "filter" -> ArtistBrowseEvent.Filter(caseFilter(event))
        "lists" -> ArtistBrowseEvent.Lists(listSelections(event))
        "jump" -> ArtistBrowseEvent.Jump(event.getString("letter"))
        "load_more" -> ArtistBrowseEvent.LoadMore
        "load_earlier" -> ArtistBrowseEvent.LoadEarlier
        "response" -> ArtistBrowseEvent.Response(event.getLong("request").toULong(), event.getInt("status").toUShort(),
            event.nullableString("retry_after"), event.body(), event.optLong("now_ms").toULong())
        "network_failed" -> ArtistBrowseEvent.NetworkFailed(event.getLong("request").toULong())
        "clock" -> ArtistBrowseEvent.Clock(event.getLong("now_ms").toULong())
        "closed" -> ArtistBrowseEvent.Closed
        "app_paused" -> ArtistBrowseEvent.AppPaused
        "app_resumed" -> ArtistBrowseEvent.AppResumed(event.getLong("now_ms").toULong())
        else -> error(event.toString())
    }

    @Test fun artistNamesCasesRunThroughTheTransport() = runTest {
        replayCases("musicindex.artistNamesCases", { ArtistNamesBinding(ArtistNamesList(it)) }, ::artistEvent,
            caseBinding = { base, case -> ArtistNamesBinding(when (val list = case.nullableString("list")) {
                null -> ArtistNamesList(base)
                "releases" -> ArtistNamesList.releases(base)
                "hosts" -> ArtistNamesList.hosts(base)
                else -> error("Unknown names list $list")
            }) }) { view ->
            JSONObject().put("rows", org.json.JSONArray(view.rows.map { row ->
                JSONObject().put("id", row.id).put("name", row.name)
                    .put("feed_guid", row.feedGuid ?: JSONObject.NULL).put("image_url", row.imageUrl ?: JSONObject.NULL)
            })).put("state", stateJson(view.state))
                .put("marks", JSONArray(view.rows.map { it.isExplicit })).put("explicit_unknown", view.explicitUnknown)
        }
    }

    @Test fun feedPageCasesRunThroughTheTransport() = runTest {
        var unixSeconds = 0L
        lateinit var binding: FeedPageBinding
        replayCases("musicindex.feedPageCases",
            { FeedPageBinding(FeedPage(it)) { unixSeconds }.also { binding = it } },
            { feedEvent(it, binding) }, beforeEvent = { unixSeconds = it.optLong("unix_secs") },
            afterStep = { step, _, _ -> checkPageButtons(step, binding) }, viewJson = ::feedView)
    }

    private fun checkPageButtons(step: JSONObject, binding: FeedPageBinding) {
        val buttons = step.optJSONArray("page_buttons") ?: return
        repeat(buttons.length()) { index ->
            val expected = buttons.getJSONObject(index)
            val language = expected.getString("language")
            val view = binding.view(language)
            val button = pageButton(PageButtonState.Release(LibraryItemState.NotInLibrary,
                PageLibrary(false, view.canAddRelease), view.addReleaseReason, 0u), language)
            val reason = expected.nullableString("reason")
            assertEquals(reason, view.addReleaseReason)
            assertEquals(reason, button.reason)
            assertEquals(expected.nullableString("hint"), button.hint)
            assertEquals(expected.getString("action"), button.action.name.lowercase())
        }
    }

    private fun feedView(view: FeedPageView): JSONObject {
        val header = view.header?.let { value ->
            JSONObject().put("kind", value.kind.name.lowercase()).put("title", value.title)
                .put("image_url", value.imageUrl ?: JSONObject.NULL).put("type_word", value.typeWord ?: JSONObject.NULL)
                .put("metadata_line", value.metadataLine?.let { JSONObject().put("words", it.words) } ?: JSONObject.NULL)
                .put("description", value.description ?: JSONObject.NULL)
                .put("subtitle", value.subtitle?.let { subtitle ->
                    caseObject("text" to subtitle.text, "is_fallback" to subtitle.isFallback,
                        "state" to subtitle.state?.name?.lowercase(), "link" to subtitle.link?.let(::targetJson))
                } ?: JSONObject.NULL)
                .put("funding_links", org.json.JSONArray(value.fundingLinks.map { JSONObject().put("url", it.url) }))
                .put("actions", JSONObject().put("play", value.actions.play.name.lowercase())
                    .put("right", value.actions.right?.name?.lowercase() ?: JSONObject.NULL)
                    .put("menu", org.json.JSONArray(value.actions.menu.map { it.name.lowercase() })))
        }
        val explicit = JSONObject().put("withheld", view.isWithheld)
            .put("note", view.explicitNote ?: JSONObject.NULL)
            .put("unknown", view.explicitUnknown).put("hidden_count", view.hiddenCount.toLong())
            .put("header_mark", view.header?.isExplicit ?: JSONObject.NULL)
            .put("release_mark", view.release?.isExplicit ?: JSONObject.NULL)
            .put("has_information", view.header?.information != null)
            .put("row_marks", org.json.JSONArray(view.rows.map { it.isExplicit }))
            .put("item_marks", org.json.JSONArray(view.rows.mapNotNull { it.item?.isExplicit }))
            .put("row_blocks", JSONArray(view.rows.map { it.playBlock?.name?.lowercase() ?: JSONObject.NULL }))
            .put("queue_at_rows", JSONArray(view.rows.map { pageQueue(view.rows, it.id)?.start?.toLong() ?: JSONObject.NULL }))
            .put("release_add", view.release?.let { release ->
                try {
                    val added = libraryAddItems(LibraryAddTarget.ReleaseFeed(release.feedGuid, view.group), view)
                    (added as? LibraryAddItems.Release)?.release?.tracks?.let { tracks ->
                        JSONObject().put("tracks", JSONArray(tracks.map { listOf(it.trackGuid, it.isExplicit) }))
                    }
                } catch (_: LibraryAddException.HiddenTracks) {
                    JSONObject().put("error", "hidden_tracks")
                } catch (_: LibraryAddException) {
                    null
                }
            } ?: JSONObject.NULL)
            .put("queue", pageQueue(view.rows, null)?.let { queue ->
                org.json.JSONArray(queue.items.map { it.trackGuid })
            } ?: JSONObject.NULL)
        fun works(rows: List<PageWork>) = org.json.JSONArray(rows.map {
            JSONObject().put("feed_guid", it.feedGuid).put("kind", it.kind?.name?.lowercase() ?: JSONObject.NULL)
                .put("line", it.line?.json() ?: JSONObject.NULL)
        })
        return JSONObject().put("state", stateJson(view.state)).put("can_play", view.canPlay)
            .put("has_live_item", view.hasLiveItem)
            .put("live_row", view.liveRow?.let(::feedLiveRowJson) ?: JSONObject.NULL)
            .put("kind", view.kind?.name?.lowercase() ?: JSONObject.NULL)
            .put("can_add_release", view.canAddRelease).put("header", header ?: JSONObject.NULL)
            .put("release", view.release?.let { JSONObject().put("track_count", it.trackCount.toLong()) } ?: JSONObject.NULL)
            .put("footer", view.footer?.let { JSONObject() } ?: JSONObject.NULL)
            .put("works", view.works?.let { JSONObject().put("listed", works(it.listed)).put("claims", works(it.claims))
                .put("sections", sections(it.sections)) }
                ?: JSONObject.NULL)
            .put("explicit", explicit)
            .put("complete_tracks", view.completeTracks)
            .put("episodes", view.episodes?.let { arrangementJson(it.order, it.layout, it.menu) } ?: JSONObject.NULL)
            .put("section_lists", view.works?.let { JSONArray(it.sections.map(::sectionControls)) } ?: JSONObject.NULL)
            .put("artist_play", view.works?.let { works ->
                val releases = works.listed.map { row ->
                    ArtistRelease(row.newestItemAt, listOf(FeedPageItem(
                        group = view.group, feedGuid = row.feedGuid, trackGuid = row.feedGuid, title = row.title,
                        artist = "", imageUrl = null, audioUrl = "https://audio.example/track.mp3",
                        durationSecs = null, candidates = emptyList(), versions = emptyList(), isExplicit = false,
                    )))
                }
                JSONArray(artistPlayItems(releases).map { it.trackGuid })
            } ?: JSONObject.NULL)
            .put("rows", org.json.JSONArray(view.rows.map { row ->
                JSONObject().put("id", row.id.toLong()).put("title", row.title).put("pending", row.pending)
                    .put("queue_index", row.queueIndex?.toLong() ?: JSONObject.NULL)
                    .put("item", row.item?.let { JSONObject().put("track_guid", it.trackGuid) } ?: JSONObject.NULL)
            }))
    }

    private fun feedLiveRowJson(row: FeedLiveRow): JSONObject {
        val state = when (val value = row.state) {
            StationRowState.LiveNow -> JSONObject().put("type", "live_now")
            is StationRowState.Next -> JSONObject().put("type", "next").put("start_unix", value.startUnix)
            StationRowState.Stream -> JSONObject().put("type", "stream")
            StationRowState.OffAir -> JSONObject().put("type", "off_air")
        }
        fun candidates(values: List<MediaCandidate>) = JSONArray(values.map {
            JSONObject().put("kind", it.kind.name.lowercase()).put("mimeType", it.mimeType ?: JSONObject.NULL)
                .put("sources", JSONArray(it.sources))
        })
        val playItem = row.playItem?.let { item ->
            JSONObject().put("group", if (item.group == MediumGroup.MUSIC) "music" else "podcast")
                .put("status", item.status).put("added", item.added).put("id", item.id)
                .put("section", item.section.name.lowercase()).put("feed_guid", item.feedGuid)
                .put("title", item.title).put("feed_title", item.feedTitle ?: JSONObject.NULL)
                .put("image_url", item.imageUrl ?: JSONObject.NULL)
                .put("scheduled_start", item.scheduledStart ?: JSONObject.NULL)
                .put("scheduled_end", item.scheduledEnd ?: JSONObject.NULL).put("stream_url", item.streamUrl)
                .put("candidates", candidates(item.candidates)).put("versions", candidates(item.versions))
                .put("live_values", JSONArray(item.liveValues.map { tag ->
                    JSONObject().put("uri", tag.uri).put("protocol", tag.protocol)
                })).put("shows_live_dot", item.showsLiveDot).put("can_play", item.canPlay)
                .put("is_explicit", item.isExplicit)
        }
        return JSONObject().put("state", state).put("live_item_guid", row.liveItemGuid).put("title", row.title)
            .put("candidates", candidates(row.candidates)).put("play_item", playItem ?: JSONObject.NULL)
    }

    private fun feedEvent(event: JSONObject, binding: FeedPageBinding): FeedPageEvent = when (event.getString("type")) {
        "explicit_items" -> {
            val feeds = event.getJSONArray("feed_guids")
            val tracks = event.getJSONObject("tracks")
            FeedPageEvent.ExplicitItems(show = event.getBoolean("show"), saved = SavedItems(
                feedGuids = List(feeds.length()) { feeds.getString(it) },
                tracks = tracks.keys().asSequence().associateWith { key ->
                    val entries = tracks.getJSONArray(key)
                    List(entries.length()) { entries.getString(it) }
                },
            ))
        }
        "lists" -> FeedPageEvent.Lists(listSelections(event))
        "node_options" -> FeedPageEvent.NodeOptions(nodeOptions(200u, event.getJSONObject("body").toString().toByteArray()))
        "open" -> FeedPageEvent.Open(when (event.getString("kind")) {
            "release" -> FeedPageKind.RELEASE
            "public_playlist" -> FeedPageKind.PUBLIC_PLAYLIST
            "artist" -> FeedPageKind.ARTIST_PUBLISHER
            "curator" -> FeedPageKind.CURATOR
            else -> error("Unknown feed page kind")
        },
            event.getString("feed_guid"), event.nullableString("track_guid"), group(event) ?: MediumGroup.MUSIC)
        "response" -> binding.response(event.getLong("request").toULong(), event.getInt("status").toUShort(),
            event.nullableString("retry_after"), event.body(), event.optLong("now_ms").toULong())
        "network_failed" -> FeedPageEvent.NetworkFailed(event.getLong("request").toULong())
        "clock" -> binding.clock(event.getLong("now_ms").toULong())
        "closed" -> FeedPageEvent.Closed
        "app_paused" -> FeedPageEvent.AppPaused
        "app_resumed" -> binding.resumed(event.getLong("now_ms").toULong())
        else -> error(event.toString())
    }

    @Test fun batchRetryAfterUsesTheTimerAndKeepsTheBody() = runTest {
        val data = JSONObject(File(requireNotNull(System.getProperty("musicindex.feedPageCases"))).readText())
        val cases = data.getJSONArray("cases")
        val steps = (0 until cases.length()).map { cases.getJSONObject(it) }
            .single { it.getString("name") == "batch-429" }.getJSONArray("steps")
        val dispatcher = StandardTestDispatcher(testScheduler)
        val posts = mutableListOf<Pair<String, String?>>()
        val binding = FeedPageBinding(FeedPage(data.getString("base_url")))
        val runner = ListRunner(binding, { url, body, _ ->
            if (body == null) HttpResult(200, steps.getJSONObject(2).getJSONObject("event").body())
            else {
                posts.add(url to body)
                if (posts.size == 1) HttpResult(429, byteArrayOf(), "1")
                else HttpResult(200, steps.getJSONObject(5).getJSONObject("event").body())
            }
        }, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language = MutableStateFlow("en"))
        runner.send(feedEvent(steps.getJSONObject(0).getJSONObject("event"), binding))
        runner.send(feedEvent(steps.getJSONObject(1).getJSONObject("event"), binding))
        runCurrent()
        assertEquals(1, posts.size)
        assertEquals(ListState.Paused(1000u), runner.views.value.state)
        advanceTimeBy(999)
        runCurrent()
        assertEquals(1, posts.size)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, posts.size)
        assertEquals(posts.first(), posts.last())
        assertNotNull(posts.first().second)
        assertEquals(ListState.Idle, runner.views.value.state)
        runner.close()
        runCurrent()
    }

    private fun checkNeeds(binding: ListBinding<*, *>, step: JSONObject, context: String) {
        val checks = step.optJSONArray("needs") ?: return
        for (index in 0 until checks.length()) {
            val check = checks.getJSONObject(index)
            when (binding) {
                is SearchListBinding -> check.checkKeys("edge", "scope", "row", "rows", "expected")
                is ArtistBrowseBinding -> check.checkKeys("edge", "row", "expected")
            }
            val edge = ListEdge(check.nullableString("row"))
            val scope = check.optString("scope").takeIf { it.isNotEmpty() }?.let {
                SearchListScope.valueOf(it.uppercase())
            }
            val start = check.getString("edge") == "start"
            val need = RowNeed(if (start) null else edge, if (start) edge else null, scope, check.optInt("rows"))
            val actual = binding.next(need)
            val expected = if (!check.getBoolean("expected")) null else when (binding) {
                is SearchListBinding -> SearchListEvent.LoadMore(requireNotNull(scope))
                is RecentFeedsBinding -> RecentFeedsEvent.LoadMore
                is RecentTracksBinding -> RecentTracksEvent.LoadMore
                is ArtistBrowseBinding -> if (start) ArtistBrowseEvent.LoadEarlier else ArtistBrowseEvent.LoadMore
                else -> error("Unexpected binding")
            }
            assertEquals("$context needs $index", expected, actual)
        }
    }

    private fun searchCaseSteps(name: String): org.json.JSONArray {
        val data = JSONObject(File(requireNotNull(System.getProperty("musicindex.searchCases"))).readText())
        val cases = data.getJSONArray("cases")
        return (0 until cases.length()).asSequence().map(cases::getJSONObject)
            .single { it.getString("name") == name }.getJSONArray("steps")
    }

    @Test fun searchCasesUseTheBinding() {
        val data = JSONObject(File(requireNotNull(System.getProperty("musicindex.searchCases"))).readText())
        val cases = data.getJSONArray("cases")
        for (index in 0 until cases.length()) {
            val case = cases.getJSONObject(index).checkKeys("name", "owner", "source", "base_url", "options", "steps", "expected_rows")
            val given = (case.optJSONObject("options") ?: JSONObject()).checkKeys(
                "send_exclusions_only", "search_medium", "search_role_filter", "playlist_links", "podcasts",
                "search_agreed_role_other_than",
            )
            val defaults = SearchListOptions(
                SearchPlanOptions(given.optBoolean("send_exclusions_only"), given.optBoolean("search_medium"),
                    given.optBoolean("search_role_filter")),
                given.optBoolean("playlist_links"),
                searchAgreedRoleOtherThan = given.optBoolean("search_agreed_role_other_than"),
            )
            val options = if (given.has("podcasts")) defaults.copy(podcasts = given.getBoolean("podcasts")) else defaults
            val expectedRows = case.optJSONObject("expected_rows") ?: JSONObject()
            val seen = mutableSetOf<String>()
            SearchList(case.optString("base_url", data.getString("base_url")), options).use { list ->
                val binding = SearchListBinding(list)
                val steps = case.getJSONArray("steps")
                for (stepIndex in 0 until steps.length()) {
                    val step = steps.getJSONObject(stepIndex).checkKeys("event", "effects", "view", "needs", "publishers", "all", "sort")
                    val context = "${case.getString("name")} step $stepIndex"
                    val effects = binding.update(searchEvent(step.getJSONObject("event")))
                    assertEquals(context, jsonValue(step.getJSONArray("effects")), jsonValue(JSONArray(effects.map(::searchEffect))))
                    checkNeeds(binding, step, context)
                    val view = list.view("en")
                    checkSearchView(view, step, options.podcasts, context)
                    val rows = view.scopes.flatMap { it.rows } + view.publishers +
                        view.all.releases + view.all.tracks + view.all.publishers + view.all.podcasts.orEmpty()
                    for (row in rows) {
                        val expected = expectedRows.optJSONObject(row.id) ?: continue
                        if (!expected.has("cover_image_urls")) expected.put("cover_image_urls", JSONArray())
                        checkSearchRowLines("$context row ${row.id}", expected, row.lines)
                        expected.withoutOldRowText("feed_title", "type_word", "hollow", "subtitle",
                            "subtitle_is_fallback", "pub_date", "duration_secs")
                        val actual = searchRow(row)
                        if (expected.has("lines")) actual.put("lines", JSONArray(row.lines.map { it.json() }))
                        assertEquals("$context row ${row.id}", jsonValue(expected), jsonValue(actual))
                        seen.add(row.id)
                    }
                }
            }
            assertEquals(case.getString("name"), expectedRows.keys().asSequence().toSet(), seen)
        }
    }

    private fun checkSearchRowLines(context: String, expected: JSONObject, lines: List<RowLine>) {
        val parts = lines.flatMap { it.parts }
        when (expected.getString("entity")) {
            "track" -> if (expected.nullableString("type_word") == "Episode") {
                assertEquals(context, expected.nullableString("feed_title"), parts.filterIsInstance<RowPart.FeedName>().single().text)
            } else if (expected.has("duration_secs")) {
                val duration = if (expected.isNull("duration_secs")) null else RowPart.Duration(expected.getLong("duration_secs"))
                assertEquals(context, listOfNotNull(duration), parts.filterIsInstance<RowPart.Duration>())
                assertEquals(context, listOf(RowPart.Credit(expected.getString("subtitle"), expected.getBoolean("subtitle_is_fallback"))),
                    parts.filterIsInstance<RowPart.Credit>())
            }
            "feed" -> if (expected.has("subtitle")) {
                val credit = expected.nullableString("subtitle")?.let { RowPart.Credit(it, expected.getBoolean("subtitle_is_fallback")) }
                assertEquals(context, listOfNotNull(credit), parts.filterIsInstance<RowPart.Credit>())
            }
        }
    }

    private fun checkSearchView(view: SearchListView, step: JSONObject, podcasts: Boolean, context: String) {
        val scopes = step.getJSONObject("view").checkKeys(*SearchListScope.entries.map { it.name.lowercase() }.toTypedArray())
        val showsPodcasts = podcasts && !(scopes.has("podcasts") && scopes.isNull("podcasts"))
        assertEquals(context, SearchListScope.entries.filter { showsPodcasts || it != SearchListScope.PODCASTS },
            view.scopes.map { it.scope })
        for (scope in view.scopes) {
            val expected = scopes.optJSONObject(scope.scope.name.lowercase()) ?: JSONObject()
            expected.checkKeys("rows", "state", "has_more", "can_load_more", "note")
            assertRows(context, expected.optJSONArray("rows"), scope.rows)
            assertEquals(context, jsonValue(expected.opt("state") ?: "idle"), jsonValue(stateJson(scope.state)))
            assertEquals(context, expected.optBoolean("has_more"), scope.hasMore)
            assertEquals(context, expected.optBoolean("can_load_more"), scope.canLoadMore)
            assertEquals(context, jsonValue(expected.optJSONObject("note")), jsonValue(scope.note?.let {
                caseObject("title" to it.title, "text" to it.text)
            }))
        }
        val all = (step.optJSONObject("all") ?: JSONObject()).checkKeys("releases", "tracks", "publishers", "podcasts", "note")
        assertRows(context, all.optJSONArray("releases"), view.all.releases)
        assertRows(context, all.optJSONArray("tracks"), view.all.tracks)
        assertRows(context, all.optJSONArray("publishers"), view.all.publishers)
        val podcastsRows = when {
            all.has("podcasts") -> all.optJSONArray("podcasts")
            showsPodcasts -> JSONArray()
            else -> null
        }
        assertEquals(context, jsonValue(podcastsRows), view.all.podcasts?.map { it.id })
        assertEquals(context, jsonValue(all.optJSONObject("note")), jsonValue(view.all.note?.let {
            caseObject("title" to it.title, "text" to it.text)
        }))
        assertRows(context, step.optJSONArray("publishers"), view.publishers)
        assertEquals(context, step.optString("sort", "relevance"), view.sort.name.lowercase())
    }

    private fun assertRows(context: String, expected: JSONArray?, rows: List<SearchListRow>) {
        assertEquals(context, jsonValue(expected ?: JSONArray()), rows.map { it.id })
    }

    private fun searchEffect(effect: ListEffect): JSONObject = when (effect) {
        is ListEffect.Send -> caseObject("type" to "send", "request" to effect.request.toLong(), "url" to effect.url)
            .apply { effect.body?.let { put("body", JSONObject(it)) } }
        is ListEffect.WakeAt -> caseObject("type" to "wake_at", "at_ms" to effect.atMs.toLong())
    }

    private fun targetJson(value: SearchListRowTarget): JSONObject = when (value) {
        is SearchListRowTarget.Release -> caseObject("kind" to "release", "feed_guid" to value.feedGuid, "title" to value.title)
        is SearchListRowTarget.Track -> caseObject("kind" to "track", "feed_guid" to value.feedGuid,
            "track_guid" to value.trackGuid, "title" to value.title)
        is SearchListRowTarget.Playlist -> caseObject("kind" to "playlist", "feed_guid" to value.feedGuid, "title" to value.title)
        is SearchListRowTarget.Curator -> caseObject("kind" to "curator", "feed_guid" to value.feedGuid, "name" to value.name)
        is SearchListRowTarget.ArtistPublisher ->
            caseObject("kind" to "artist_publisher", "feed_guid" to value.feedGuid, "name" to value.name)
        is SearchListRowTarget.ArtistName ->
            caseObject("kind" to "artist_name", "artist_key" to value.artistKey, "name" to value.name)
        is SearchListRowTarget.Show -> caseObject("kind" to "show", "feed_guid" to value.feedGuid, "title" to value.title)
        is SearchListRowTarget.Episode -> caseObject("kind" to "episode", "feed_guid" to value.feedGuid,
            "track_guid" to value.trackGuid, "title" to value.title)
        is SearchListRowTarget.Search -> caseObject("kind" to "search", "query" to value.query)
    }

    private fun searchRow(row: SearchListRow): JSONObject {
        return caseObject(
            "entity" to row.entity.name.lowercase(), "entity_id" to row.entityId, "feed_guid" to row.feedGuid,
            "title" to row.title, "dot" to row.dot.name.lowercase(),
            "image_url" to row.imageUrl, "target" to targetJson(row.target),
            "cover_image_urls" to JSONArray(row.coverImageUrls), "link_state" to row.linkState?.name?.lowercase(),
        )
    }

    private fun caseObject(vararg fields: Pair<String, Any?>) = JSONObject().apply {
        fields.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
    }

    private fun JSONObject.checkKeys(vararg keys: String): JSONObject = apply {
        val unknown = this.keys().asSequence().toSet() - keys.toSet()
        check(unknown.isEmpty()) { "Unknown case fields $unknown." }
    }

    private fun searchEvent(event: JSONObject): SearchListEvent = when (event.checkKeys(
        "type", "text", "scope", "request", "status", "retry_after", "body", "body_text", "now_ms", "sort", "capabilities",
    ).getString("type")) {
        "filter" -> SearchListEvent.Filter(caseFilter(event))
        "open" -> SearchListEvent.Open(event.getString("text"))
        "load_more" -> SearchListEvent.LoadMore(SearchListScope.valueOf(event.getString("scope").uppercase()))
        "sort" -> SearchListEvent.Sort(SearchListSort.valueOf(event.getString("sort").uppercase()))
        "response" -> SearchListEvent.Response(event.getLong("request").toULong(), event.getInt("status").toUShort(),
            event.nullableString("retry_after"), event.body(), event.getLong("now_ms").toULong())
        "network_failed" -> SearchListEvent.NetworkFailed(event.getLong("request").toULong())
        "clock" -> SearchListEvent.Clock(event.getLong("now_ms").toULong())
        "closed" -> SearchListEvent.Closed
        "app_paused" -> SearchListEvent.AppPaused
        "app_resumed" -> SearchListEvent.AppResumed(event.getLong("now_ms").toULong())
        else -> error(event.toString())
    }

    private fun caseFilter(event: JSONObject): ListFilter? = if (event.isNull("text")) null else ListFilter(
        text = event.getString("text"), showExplicit = event.optBoolean("show_explicit", false),
        fields = nodeOptions(200u, event.getJSONObject("capabilities").toString().toByteArray()).filterFields)

    private fun publisher(link: PublisherLink?): Any = link?.let {
        JSONObject().put("feed_guid", it.feedGuid).put("title", it.title ?: JSONObject.NULL)
            .put("role", it.role ?: JSONObject.NULL).put("role_agreement", it.roleAgreement ?: JSONObject.NULL)
            .put("is_explicit", it.isExplicit)
    } ?: JSONObject.NULL

    private fun stateJson(state: ListState): Any = when (state) {
        ListState.Idle -> "idle"
        ListState.Loading -> "loading"
        is ListState.Paused -> "paused:${state.untilMs}"
        is ListState.Failed -> caseObject("type" to "failed", "text" to state.text, "failure" to state.failure.name.lowercase())
    }

    private fun JSONObject.nullableString(key: String): String? = if (isNull(key)) null else getString(key)
    private fun JSONObject.body(): ByteArray = (if (has("body_text")) getString("body_text") else getJSONObject("body").toString()).toByteArray()

    private fun group(value: JSONObject): MediumGroup? = when (value.nullableString("group")) {
        null -> null
        "music" -> MediumGroup.MUSIC
        "podcast" -> MediumGroup.PODCAST
        else -> error("Unknown medium group")
    }

    private fun recentEvent(event: JSONObject): RecentFeedsEvent = when (event.getString("type")) {
        "lists" -> RecentFeedsEvent.Lists(listSelections(event))
        "node_options" -> RecentFeedsEvent.NodeOptions(nodeOptions(200u, event.body()))
        "filter" -> RecentFeedsEvent.Filter(caseFilter(event))
        "open" -> {
            val q = event.getJSONObject("query")
            RecentFeedsEvent.Open(RecentFeedsQuery(q.nullableString("artist_key"), q.nullableString("medium"),
                if (q.isNull("limit")) null else q.getInt("limit").toUInt(), group(q), when (q.nullableString("releases")) {
                    null -> null
                    "all" -> ReleaseFilter.ALL
                    "albums_and_eps" -> ReleaseFilter.ALBUMS_AND_EPS
                    "singles" -> ReleaseFilter.SINGLES
                    else -> error("Unknown release filter")
                }))
        }
        "load_more" -> RecentFeedsEvent.LoadMore
        "response" -> RecentFeedsEvent.Response(event.getLong("request").toULong(), event.getInt("status").toUShort(),
            event.nullableString("retry_after"), event.body(), event.optLong("now_ms").toULong())
        "network_failed" -> RecentFeedsEvent.NetworkFailed(event.getLong("request").toULong())
        "clock" -> RecentFeedsEvent.Clock(event.getLong("now_ms").toULong())
        "closed" -> RecentFeedsEvent.Closed
        "app_paused" -> RecentFeedsEvent.AppPaused
        "app_resumed" -> RecentFeedsEvent.AppResumed(event.getLong("now_ms").toULong())
        else -> error(event.toString())
    }

    private fun artistEvent(event: JSONObject): ArtistNamesEvent = when (event.getString("type")) {
        "filter" -> ArtistNamesEvent.Filter(caseFilter(event))
        "open" -> ArtistNamesEvent.Open(event.getString("prefix"))
        "response" -> ArtistNamesEvent.Response(event.getLong("request").toULong(), event.getInt("status").toUShort(),
            event.nullableString("retry_after"), event.body(), event.optLong("now_ms").toULong())
        "network_failed" -> ArtistNamesEvent.NetworkFailed(event.getLong("request").toULong())
        "clock" -> ArtistNamesEvent.Clock(event.getLong("now_ms").toULong())
        "closed" -> ArtistNamesEvent.Closed
        "app_paused" -> ArtistNamesEvent.AppPaused
        "app_resumed" -> ArtistNamesEvent.AppResumed(event.getLong("now_ms").toULong())
        else -> error(event.toString())
    }

    private class Request(val url: String, val body: String?) {
        val answer = java.util.concurrent.CompletableFuture<HttpResult>()
        val started = CountDownLatch(1)
        val assigned = java.util.concurrent.atomic.AtomicBoolean(false)
        @Volatile var aborted = false
    }

    private fun assertSubset(context: String, expected: Any?, actual: Any?) {
        when (expected) {
            is JSONObject -> {
                assertTrue(context, actual is JSONObject)
                val fields = actual as JSONObject
                expected.keys().forEach { key -> assertSubset("$context.$key", expected.get(key), fields.get(key)) }
            }
            is org.json.JSONArray -> {
                assertTrue(context, actual is org.json.JSONArray)
                val rows = actual as org.json.JSONArray
                assertEquals(context, expected.length(), rows.length())
                for (index in 0 until rows.length()) assertSubset("$context[$index]", expected.get(index), rows.get(index))
            }
            else -> assertEquals(context, jsonValue(expected), jsonValue(actual))
        }
    }

    private fun <E, V> TestScope.replayCases(
        property: String,
        binding: (String) -> ListBinding<E, V>,
        eventFrom: (JSONObject) -> E,
        caseBinding: ((String, JSONObject) -> ListBinding<E, V>)? = null,
        beforeEvent: (JSONObject) -> Unit = {},
        afterStep: (JSONObject, V, String) -> Unit = { _, _, _ -> },
        viewJson: (V) -> JSONObject,
    ) {
        val data = JSONObject(File(requireNotNull(System.getProperty(property))).readText())
        val cases = data.getJSONArray("cases")
        for (caseIndex in 0 until cases.length()) {
            val case = cases.getJSONObject(caseIndex)
            val requests = java.util.concurrent.ConcurrentHashMap<ULong, Request>()
            val effects = mutableListOf<ListEffect>()
            val updates = java.util.concurrent.atomic.AtomicInteger(0)
            val original = caseBinding?.invoke(data.getString("base_url"), case) ?: binding(data.getString("base_url"))
            val recording = object : ListBinding<E, V> by original {
                override fun update(event: E): List<ListEffect> {
                    val result = original.update(event)
                    effects.addAll(result)
                    result.forEach { if (it is ListEffect.Send) requests[it.request] = Request(it.url, it.body) }
                    updates.incrementAndGet()
                    // The case file supplies each clock event. The timer test checks WakeAt.
                    return result.filterIsInstance<ListEffect.Send>()
                }
            }
            var now = 0L
            val language = MutableStateFlow("en")
            val dispatcher = StandardTestDispatcher(testScheduler)
            val urls = java.util.Collections.synchronizedList(mutableListOf<String>())
            val runner = ListRunner(recording, { url, body, abort ->
                val request = requests.values.first { it.url == url && it.body == body && it.assigned.compareAndSet(false, true) }
                abort.register { request.aborted = true }
                urls.add(url)
                assertEquals(request.body, body)
                request.started.countDown()
                try { request.answer.get(5, TimeUnit.SECONDS) } catch (error: java.util.concurrent.ExecutionException) {
                    throw error.cause!!
                }
            }, { now }, backgroundScope, dispatcher, Dispatchers.IO, language = language)
            fun settle(predicate: () -> Boolean) {
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                do {
                    runCurrent()
                    if (predicate()) return
                    Thread.sleep(1)
                } while (System.nanoTime() < deadline)
                fail("${case.getString("name")}: event did not finish")
            }
            try {
                val steps = case.getJSONArray("steps")
                for (index in 0 until steps.length()) {
                    val step = steps.getJSONObject(index)
                    if (original is ArtistBrowseBinding) step.checkKeys("event", "effects", "view", "needs")
                    val event = step.getJSONObject("event")
                    val context = "${case.getString("name")} step $index"
                    beforeEvent(event)
                    if (event.has("now_ms")) now = event.getLong("now_ms")
                    effects.clear()
                    urls.clear()
                    val previous = updates.get()
                    language.value = step.optString("language", "en")
                    val kind = event.getString("type")
                    val request = if (event.has("request")) requests[event.getLong("request").toULong()] else null
                    if (request != null && !request.aborted && !request.answer.isDone && (kind == "response" || kind == "network_failed")) {
                        if (kind == "response") request.answer.complete(HttpResult(event.getInt("status"), event.body(), event.nullableString("retry_after")))
                        else request.answer.completeExceptionally(IOException("offline"))
                    } else runner.send(eventFrom(event))
                    settle { updates.get() > previous }
                    val sends = effects.filterIsInstance<ListEffect.Send>()
                    settle { sends.all { requests.getValue(it.request).started.count == 0L } }
                    val expectedEffects = step.getJSONArray("effects")
                    val expectedSends = (0 until expectedEffects.length()).map { expectedEffects.getJSONObject(it) }
                        .filter { it.getString("type") == "send" }
                    val expectedUrls = expectedSends.map { it.getString("url") }
                    assertEquals(context, expectedSends.size, sends.size)
                    expectedSends.zip(sends).forEach { (expectedSend, send) ->
                        val expectedBody = if (expectedSend.isNull("body")) null else expectedSend.get("body")
                        val actualBody = send.body?.let { JSONObject(it) }
                        assertEquals(context, jsonValue(expectedBody), jsonValue(actualBody))
                    }
                    assertEquals(context, expectedUrls, sends.map { it.url })
                    assertEquals(context, expectedUrls.sorted(), urls.toList().sorted())
                    afterStep(step, runner.views.value, language.value)
                    val subset = step.optJSONObject("expect")
                    if (subset != null && original is FeedPageBinding) {
                        if (subset.has("live_row")) {
                            val expectedWakes = (0 until expectedEffects.length()).map { expectedEffects.getJSONObject(it) }
                                .filter { it.getString("type") == "wake_at" }.map { it.getLong("at_ms") }
                            val actualWakes = effects.filterIsInstance<ListEffect.WakeAt>().map { it.atMs.toLong() }
                            assertEquals(context, expectedWakes, actualWakes)
                        }
                        assertSubset(context, subset, viewJson(runner.views.value))
                        continue
                    }
                    val expected = step.getJSONObject("view").let { view ->
                        if (original is ArtistBrowseBinding) view.optJSONArray("rows")?.let { rows ->
                            for (rowIndex in 0 until rows.length()) {
                                val row = rows.getJSONObject(rowIndex)
                                if (!row.has("cover_image_urls")) row.put("cover_image_urls", JSONArray())
                            }
                        }
                        if (property != "musicindex.feedPageCases") view else {
                            JSONObject().put("state", view.get("state")).put("can_play", view.getBoolean("can_play"))
                                .put("can_add_release", view.getBoolean("can_add_release"))
                                .put("rows", org.json.JSONArray((0 until view.getJSONArray("rows").length()).map { rowIndex ->
                                    val row = view.getJSONArray("rows").getJSONObject(rowIndex)
                                    JSONObject().put("id", row.getLong("id")).put("title", row.getString("title"))
                                        .put("pending", row.getBoolean("pending"))
                                }))
                        }
                    }
                    checkNeeds(original, step, context)
                    val actual = viewJson(runner.views.value)
                    // Only some cases give these keys. A case with row_ids gives no rows.
                    for (key in listOf("marks", "explicit_unknown", "rows", "row_ids", "items", "release_filters", "filter_no_row",
                        "sections", "layout", "menu", "section_lists")) if (!expected.has(key)) actual.remove(key)
                    if (original is RecentFeedsBinding) expected.optJSONArray("rows")?.let { rows ->
                        for (rowIndex in 0 until rows.length()) for (key in listOf("newest_item_at", "kind")) {
                            if (!rows.getJSONObject(rowIndex).has(key)) actual.getJSONArray("rows").optJSONObject(rowIndex)?.remove(key)
                        }
                    }
                    checkBrowseRowLines(case.getString("name"), context, original, expected, actual)
                    if (original is FeedPageBinding) assertSubset(context, expected, actual)
                    else assertEquals(context, jsonValue(expected), jsonValue(actual))
                }
            } finally {
                runner.close()
                runCurrent()
                requests.values.forEach { it.answer.complete(HttpResult(200, empty)) }
            }
        }
    }

    private fun checkBrowseRowLines(
        name: String, context: String, binding: ListBinding<*, *>, expected: JSONObject, actual: JSONObject,
    ) {
        if (binding !is RecentFeedsBinding && binding !is RecentTracksBinding && binding !is ArtistBrowseBinding) return
        val rows = expected.optJSONArray("rows") ?: return
        val actualRows = actual.getJSONArray("rows")
        assertEquals(context, rows.length(), actualRows.length())
        for (index in 0 until rows.length()) {
            val row = rows.getJSONObject(index)
            val result = actualRows.getJSONObject(index)
            val lines = result.getJSONArray("lines")
            if (row.has("lines")) {
                assertEquals(context, jsonValue(row.getJSONArray("lines")), jsonValue(lines))
            }
            when (binding) {
                is RecentFeedsBinding -> {
                    if (row.has("subtitle") && (name == "Credit lines use the medium and source" ||
                            name == "Playlist and publisher rows get no Unknown artist")) {
                        val credit = row.nullableString("subtitle")
                        assertEquals(context, listOfNotNull(credit), lineParts(lines, "credit").map { it.getString("text") })
                    }
                    if (name == "A release row gets the type word of release_type_word") {
                        row.nullableString("type_word")?.let { type ->
                            assertEquals(context, listOf(type), lineParts(lines, "type").map { it.getString("word") })
                        }
                    }
                    row.withoutOldRowText("type_word", "subtitle", "subtitle_is_fallback")
                }
                is ArtistBrowseBinding -> {
                    row.nullableString("subtitle")?.let { subtitle ->
                        val count = subtitle.substringAfterLast(" · ").takeIf {
                            it.endsWith(" release") || it.endsWith(" releases")
                        }
                        assertEquals(context, listOfNotNull(count), lineParts(lines, "count").map { it.getString("text") })
                    }
                    if (row.has("hollow") && row.nullableString("link_state") !in listOf(null, "name")) {
                        val dot = lines.getJSONObject(0).getJSONObject("dot")
                        assertEquals(context, row.getBoolean("hollow"), dot.getBoolean("hollow"))
                    }
                    row.withoutOldRowText("hollow", "subtitle")
                }
                is RecentTracksBinding -> {
                    if (!row.has("lines") && row.has("subtitle")) {
                        val credit = RowPart.Credit(row.getString("subtitle").removePrefix("Track · "),
                            row.getBoolean("subtitle_is_fallback"))
                        val duration = row.optLong("duration_secs").takeIf { it > 0 }?.let { RowPart.Duration(it) }
                        val expectedLine = RowLine(null, listOfNotNull(credit, duration))
                        assertEquals(context, jsonValue(JSONArray(listOf(expectedLine.json()))), jsonValue(lines))
                    }
                    row.withoutOldRowText("subtitle", "subtitle_is_fallback", "duration_secs")
                }
            }
            if (!row.has("lines")) result.remove("lines")
        }
    }

    private fun lineParts(lines: JSONArray, type: String): List<JSONObject> =
        (0 until lines.length()).flatMap { index ->
            val parts = lines.getJSONObject(index).getJSONArray("parts")
            (0 until parts.length()).map { parts.getJSONObject(it) }.filter { it.getString("type") == type }
        }

}
