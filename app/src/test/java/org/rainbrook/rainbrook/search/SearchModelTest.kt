package org.rainbrook.rainbrook.search

import androidx.lifecycle.*
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.navigation.Page
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.*

internal fun testSearchModel(store: ViewModelStore, lifecycle: Lifecycle,
    selections: StateFlow<ListSelections> = MutableStateFlow(readListSelections(null, ListLayout.ROWS)),
    http: ListHttp): SearchModel {
    val main = Dispatchers.Main
    val scope = CoroutineScope(main)
    val clock = System::currentTimeMillis
    val language = MutableStateFlow("en")
    val options = NodeOptionsModel(defaultNode(), http, clock, scope, main, main, language)
    store.put("search-options", object : ViewModel() {
        override fun onCleared() {
            options.close()
            scope.cancel()
        }
    })
    options.open()
    return SearchModel(http, clock, main, main, lifecycle, language = language, optionsModel = options, selections = selections)
        .also { store.put("search", it) }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SearchModelTest {
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private val empty = """{"data":[],"pagination":{"has_more":false,"cursor":null,"limit":200},"meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray()
    private val base = defaultNode()

    private fun TestScope.withModel(
        started: Boolean = true,
        onLibrarySearch: (String) -> Unit = {},
        savedFilter: StateFlow<String> = MutableStateFlow(""),
        index: String = base,
        showExplicit: StateFlow<Boolean> = MutableStateFlow(false),
        selections: MutableStateFlow<ListSelections> = MutableStateFlow(readListSelections(null, ListLayout.ROWS)),
        get: (String) -> HttpResult = { HttpResult(200, empty) },
        fieldNames: (LibraryNameField, String) -> Flow<List<LibraryNameRow>> = { _, _ -> flowOf(emptyList()) },
        check: TestScope.(SearchModel, Owner) -> Unit,
    ) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(if (started) Lifecycle.Event.ON_START else Lifecycle.Event.ON_CREATE)
        val store = ViewModelStore()
        val http: ListHttp = { url, _, _ -> get(url) }
        val language = MutableStateFlow("en")
        val options = NodeOptionsModel(index, http, { testScheduler.currentTime }, backgroundScope, dispatcher, dispatcher, language)
        options.open()
        val model = SearchModel(http, { testScheduler.currentTime }, dispatcher, dispatcher,
            owner.lifecycle, onLibrarySearch, savedFilter, index, fieldNames, language, options, showExplicit, selections)
        store.put("search", model)
        try { check(model, owner) } finally {
            store.clear()
            options.close()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun browseTabStaysSelectedAcrossASearchAndOpensOnlyOnce() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { urls.add(it); HttpResult(200, empty) }) { model, _ ->
            assertEquals(listOf(BrowseTab.RELEASES, BrowseTab.ARTISTS, BrowseTab.PODCASTS, BrowseTab.BACKSTAGE), model.browseTabs.value)
            assertEquals(BrowseTab.RELEASES, model.browseTab.value)
            runCurrent()
            assertTrue(urls.none { it.contains("/artist-names") })
            model.selectBrowse(BrowseTab.ARTISTS)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/artist-names") })
            model.submit("rain")
            model.onText("   ")
            model.selectBrowse(BrowseTab.RELEASES)
            model.selectBrowse(BrowseTab.ARTISTS)
            runCurrent()
            assertEquals(BrowseTab.ARTISTS, model.browseTab.value)
            assertEquals(1, urls.count { it.contains("/artist-names") })
        }
    }

    @Test fun backstageOpensItsOwnListOnFirstSelection() = runTest {
        val urls = mutableListOf<String>()
        val publishers = """
            {"data":[
                {"feed_guid":"artist","title":"Artist","sort_name":"artist","feed_url":"https://feeds.example/artist",
                 "raw_medium":"publisher","copy_count":0,"created_at":0,"updated_at":0,"explicit":false,
                 "agreed_roles":["artist"],"two_way_link_count":1},
                {"feed_guid":"studio","title":"Studio One","sort_name":"studio one","feed_url":"https://feeds.example/studio",
                 "raw_medium":"publisher","copy_count":0,"created_at":0,"updated_at":0,"explicit":false,
                 "agreed_roles":["studio"],"two_way_link_count":1}
            ],"pagination":{"has_more":false,"limit":200},"meta":{"api_version":"1","node_pubkey":"node"}}
        """.trimIndent().toByteArray()
        withModel(get = { url ->
            urls.add(url)
            HttpResult(200, if (url.contains("/feeds/by-name")) publishers else empty)
        }) { model, _ ->
            runCurrent()
            assertTrue(urls.none { it.contains("/feeds/by-name") })
            model.selectBrowse(BrowseTab.BACKSTAGE)
            runCurrent()
            val request = urls.single { it.contains("/feeds/by-name") }
            assertEquals("$base/v1/feeds/by-name", request.substringBefore('?'))
            assertTrue("include=link_facts" in request.substringAfter('?').split('&'))
            val backstage = requireNotNull(model.artistBrowser(BrowseTab.BACKSTAGE))
            val row = backstage.views.value!!.rows.single()
            assertEquals("Studio One", row.name)
            assertEquals(RowDotColor.NEUTRAL, row.dot)
            model.selectBrowse(BrowseTab.RELEASES)
            model.selectBrowse(BrowseTab.BACKSTAGE)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/feeds/by-name") })
        }
    }

    /** The binding keeps the agreed value "record label" as one role (Stophammer ADR 0126 item 14). */
    @Test fun anAgreedRoleOfTwoWordsIsOneNeutralRole() = runTest {
        withPublisherPages({ publisherPage(null, "two-words" to "record label", "one-word" to "label") }) { model, _ ->
            model.needRows(SearchListScope.BACKSTAGE, null, 0)
            model.submit("rain")
            runCurrent()
            val rows = model.views.value.scopes.first { it.scope == SearchListScope.BACKSTAGE }.rows.associateBy { it.title }
            val label = rows.getValue("two-words")
            assertEquals(RowDotColor.NEUTRAL, label.dot)
            assertEquals(listOf(RowPart.Type("Record label")), label.lines.flatMap { it.parts }.filterIsInstance<RowPart.Type>())
            assertEquals(RowDotColor.LABEL, rows.getValue("one-word").dot)
        }
    }

    @Test fun backstageBrowseUsesTheNodeFilterOnlyWhenListed() = runTest {
        for (supportsFilter in listOf(false, true)) {
            val urls = mutableListOf<String>()
            val options = if (supportsFilter) backstageBrowseOptions else "{}".toByteArray()
            withModel(get = { url ->
                urls.add(url)
                HttpResult(200, if (url == nodeOptionsUrl(base)) options else empty)
            }) { model, _ ->
                model.selectBrowse(BrowseTab.BACKSTAGE)
                runCurrent()
                val request = urls.single { it.substringBefore('?') == "$base/v1/feeds/by-name" }
                assertEquals(supportsFilter, "agreed_role_other_than=artist" in request.substringAfter('?').split('&'))
                assertEquals(ListSort.A_TO_Z, model.artistBrowser(BrowseTab.BACKSTAGE)?.views?.value?.sort)
            }
        }
    }

    @Test fun backstageCuratorRowOpensTheCuratorPage() = runTest {
        val publishers = """
            {"data":[
                {"feed_guid":"curator","title":"Curator","sort_name":"curator","feed_url":"https://feeds.example/curator",
                 "raw_medium":"publisher","copy_count":0,"created_at":0,"updated_at":0,"explicit":false,
                 "agreed_roles":["curator"],"two_way_link_count":1,"two_way_playlist_link_count":1}
            ],"pagination":{"has_more":false},"meta":{"api_version":"1","node_pubkey":"node"}}
        """.trimIndent().toByteArray()
        withModel(get = { url -> HttpResult(200, when (url.substringBefore('?')) {
            nodeOptionsUrl(base) -> backstageBrowseOptions
            "$base/v1/feeds/by-name" -> publishers
            else -> empty
        }) }) { model, _ ->
            model.selectBrowse(BrowseTab.BACKSTAGE)
            runCurrent()
            val row = requireNotNull(model.artistBrowser(BrowseTab.BACKSTAGE)?.views?.value).rows.single()
            assertEquals(RowDotColor.CURATOR, row.dot)
            assertEquals(Page.Curator("curator", row.name), row.target.page())
        }
    }

    private val backstageBrowseOptions =
        """{"list_filters":{"feeds/by-name":{"publisher":["agreed_role_other_than"]}}}""".toByteArray()

    @Test fun browseAndSearchRequestsKeepTheIndexPath() = runTest {
        val index = "https://example.org/mi"
        val urls = mutableListOf<String>()
        withModel(index = index, get = { url -> urls.add(url); HttpResult(200, empty) }) { model, _ ->
            runCurrent()
            assertEquals("$index/v1/feeds/recent", urls.map { it.substringBefore('?') }.single { it.endsWith("/feeds/recent") })

            for ((tab, path) in listOf(BrowseTab.ARTISTS to "artist-names", BrowseTab.BACKSTAGE to "feeds/by-name")) {
                urls.clear()
                model.selectBrowse(tab)
                runCurrent()
                assertEquals("$index/v1/$path", urls.single().substringBefore('?'))
            }

            urls.clear()
            model.submit("rain")
            runCurrent()
            val searches = urls.map { it.substringBefore('?') }
            assertEquals(3, searches.count { it == "$index/v1/search" })
            assertEquals(1, searches.count { it == "$index/podcast/v1/search" })
            assertEquals(4, searches.size)
        }
    }

    private val tracksOptions = """{"capabilities":["recent_tracks"]}""".toByteArray()

    @Test fun tracksRequireTheCapability() = runTest {
        assertEquals(BrowseTab.RELEASES, shownBrowseTab(BrowseTab.TRACKS, browseTabs(null)))
        for (failed in listOf(false, true)) {
            val urls = mutableListOf<String>()
            withModel(get = { url ->
                urls.add(url)
                if (failed && url == nodeOptionsUrl(base)) throw IOException("offline")
                HttpResult(200, empty)
            }) { model, _ ->
                model.selectBrowse(BrowseTab.TRACKS)
                runCurrent()
                model.selectBrowse(BrowseTab.TRACKS)
                runCurrent()
                assertEquals(listOf(BrowseTab.RELEASES, BrowseTab.ARTISTS, BrowseTab.PODCASTS, BrowseTab.BACKSTAGE), model.browseTabs.value)
                assertEquals(BrowseTab.RELEASES, model.browseTab.value)
                assertTrue(urls.none { it.contains("/recent-tracks") })
            }
        }
    }

    @Test fun tracksOpenOnlyOnSelectionAndStaySelectedAcrossSearch() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { url ->
            urls.add(url)
            HttpResult(200, if (url == nodeOptionsUrl(base)) tracksOptions else empty)
        }) { model, _ ->
            runCurrent()
            assertEquals(listOf(BrowseTab.RELEASES, BrowseTab.ARTISTS, BrowseTab.TRACKS, BrowseTab.PODCASTS,
                BrowseTab.BACKSTAGE), model.browseTabs.value)
            assertTrue(urls.none { it.contains("/recent-tracks") })
            model.selectBrowse(BrowseTab.TRACKS)
            runCurrent()
            model.submit("rain")
            model.onText("")
            assertEquals(BrowseTab.TRACKS, model.browseTab.value)
            model.selectBrowse(BrowseTab.RELEASES)
            model.selectBrowse(BrowseTab.TRACKS)
            runCurrent()
            assertEquals(BrowseTab.TRACKS, model.browseTab.value)
            assertEquals(1, urls.count { it.contains("/recent-tracks") })
        }
    }

    @Test fun tracksApplyChangedFiltersAndPauseWithTheProcess() = runTest {
        val saved = MutableStateFlow("-host:wavlake.com")
        val urls = mutableListOf<String>()
        withModel(started = false, savedFilter = saved, get = { url ->
            urls.add(url)
            HttpResult(200, if (url == nodeOptionsUrl(base)) tracksOptions else empty)
        }) { model, owner ->
            runCurrent()
            model.selectBrowse(BrowseTab.TRACKS)
            runCurrent()
            assertTrue(model.tracks.value.filter is FilterState.Partial)
            assertTrue(urls.none { it.contains("/recent-tracks") })
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/recent-tracks") })
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            saved.value = ""
            runCurrent()
            assertEquals(FilterState.Off, model.tracks.value.filter)
            assertEquals(1, urls.count { it.contains("/recent-tracks") })
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(2, urls.count { it.contains("/recent-tracks") })
            saved.value = ""
            runCurrent()
            assertEquals(2, urls.count { it.contains("/recent-tracks") })
        }
    }

    @Test fun trackRowNeedLoadsThreePagesAndRetriesOnlyTheFailedPage() = runTest {
        for (fails in listOf(false, true)) {
            val requests = mutableListOf<Int>()
            var fail = fails
            withModel(get = { url ->
                when {
                    url == nodeOptionsUrl(base) -> HttpResult(200, tracksOptions)
                    !url.contains("/recent-tracks") -> HttpResult(200, empty)
                    else -> {
                        val page = Regex("cursor=(\\d+)").find(url)?.groupValues?.get(1)?.toInt() ?: 1
                        requests.add(page)
                        if (page == 2 && fail) throw IOException("offline")
                        HttpResult(200, JSONObject().put("data", JSONArray(listOf(JSONObject()
                            .put("feed_guid", "feed").put("track_guid", "track-$page").put("title", "Track $page")
                            .put("feed_title", "Release").put("created_at", 1).put("track_artist", "Artist"))))
                            .put("pagination", JSONObject().put("has_more", page < 3)
                                .put("cursor", if (page < 3) (page + 1).toString() else JSONObject.NULL))
                            .put("meta", JSONObject().put("api_version", "v1").put("node_pubkey", "node"))
                            .toString().toByteArray())
                    }
                }
            }) { model, _ ->
                runCurrent()
                model.selectBrowse(BrowseTab.TRACKS)
                runCurrent()
                assertEquals(listOf(1), requests)
                val first = model.needTrackRows(model.tracks.value.rows.last().id)
                runCurrent()
                assertEquals("musicindex ADR 0125 R-API-4", if (fails) listOf(1, 2, 2) else listOf(1, 2), requests)
                var second = model.needTrackRows(model.tracks.value.rows.last().id)
                model.releaseTrackRows(first)
                runCurrent()
                if (fails) {
                    assertEquals("musicindex ADR 0125 R-API-4", ReadFailure.TRANSPORT,
                        (model.tracks.value.state as? ListState.Failed)?.failure)
                    assertEquals(listOf(1, 2, 2), requests)
                    fail = false
                    model.retryTracks()
                    runCurrent()
                    model.releaseTrackRows(second)
                    second = model.needTrackRows(model.tracks.value.rows.last().id)
                    runCurrent()
                }
                assertEquals(if (fails) listOf(1, 2, 2, 2, 3) else listOf(1, 2, 3), requests)
                assertEquals(3, model.tracks.value.rows.size)
                assertFalse(model.tracks.value.canLoadMore)
                model.releaseTrackRows(second)
            }
        }
    }

    @Test fun releaseAndPodcastBrowseSendSavedSortBeforeTheirFirstRequest() = runTest {
        val urls = mutableListOf<String>()
        val selections = MutableStateFlow(readListSelections(null, ListLayout.ROWS)
            .selectSort(PhoneList.BROWSE_RELEASES, ListSort.OLDEST)
            .selectSort(PhoneList.BROWSE_PODCASTS, ListSort.Z_TO_A))
        withModel(selections = selections, get = { url ->
            urls.add(url)
            HttpResult(200, if (url == nodeOptionsUrl(base)) """{"capabilities":["sort"]}""".toByteArray() else empty)
        }) { model, _ ->
            model.selectBrowse(BrowseTab.PODCASTS)
            runCurrent()
            assertTrue(urls.single { it.contains("/feeds/recent") }.contains("reverse=true"))
            assertTrue(urls.single { it.contains("/feeds/by-name") }.contains("reverse=true"))
            val before = urls.size
            selections.value = selections.value.selectLayout(PhoneList.BROWSE_RELEASES, ListLayout.TILES)
            runCurrent()
            assertEquals(ListLayout.TILES, model.recent.value.layout)
            assertEquals(ListLayout.ROWS, model.podcasts.value.layout)
            assertEquals(before, urls.size)
            selections.value = selections.value.selectSort(PhoneList.BROWSE_RELEASES, ListSort.A_TO_Z)
            runCurrent()
            assertEquals(before + 1, urls.size)
            assertTrue(urls.last().contains("/feeds/by-name"))
            assertFalse(urls.last().contains("reverse=true"))
        }
    }

    @Test fun artistsWaitForOptionsAndPauseWithTheProcess() = runTest {
        val urls = mutableListOf<String>()
        val options = """{"capabilities":["sort","artist_newest","artist_role_filter","artist_row_release_artist"]}"""
        val names = """
            {"data":[{"kind":"name","key":"a","name":"A","sort_name":"a","release_count":1},
                     {"kind":"name","key":"b","name":"B","sort_name":"b","release_count":1}],
             "pagination":{"has_more":false,"cursor":null},"meta":{"api_version":"1","node_pubkey":"node"}}
        """.trimIndent()
        val selections = MutableStateFlow(readListSelections(null, ListLayout.ROWS))
        withModel(started = false, selections = selections, get = { url ->
            urls.add(url)
            HttpResult(200, when {
                url == nodeOptionsUrl(base) -> options.toByteArray()
                url.contains("/artist-names") -> names.toByteArray()
                else -> empty
            })
        }) { model, owner ->
            val artists = requireNotNull(model.artistBrowser(BrowseTab.ARTISTS))
            model.selectBrowse(BrowseTab.ARTISTS)
            assertNull(artists.views.value)
            runCurrent()
            assertEquals(listOf(nodeOptionsUrl(base)), urls)
            assertEquals(ListSort.A_TO_Z, artists.views.value!!.sort)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/artist-names") })
            assertEquals(listOf(ListSort.A_TO_Z, ListSort.Z_TO_A, ListSort.NEWEST, ListSort.OLDEST),
                artists.views.value!!.menu?.groups?.first()?.entries?.map { (it.choice as ListMenuChoice.Sort).sort })
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            selections.value = selections.value.selectSort(PhoneList.BROWSE_ARTISTS, ListSort.NEWEST)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/artist-names") })
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(2, urls.count { it.contains("/artist-names") })
        }
    }

    @Test fun artistSavedFilterChangesOnceAndAppliesBeforeOpen() = runTest {
        val saved = MutableStateFlow("-host:wavlake.com")
        val urls = mutableListOf<String>()
        withModel(savedFilter = saved, get = { urls.add(it); HttpResult(200, empty) }) { model, _ ->
            val artists = requireNotNull(model.artistBrowser(BrowseTab.ARTISTS))
            model.selectBrowse(BrowseTab.ARTISTS)
            runCurrent()
            assertTrue(artists.views.value!!.filter is FilterState.Partial)
            assertEquals(ListSort.A_TO_Z, artists.views.value!!.sort)
            assertNull(artists.views.value!!.menu)
            assertEquals(1, urls.count { it.contains("/artist-names") })
            saved.value = ""
            runCurrent()
            assertEquals(FilterState.Off, artists.views.value!!.filter)
            assertEquals(2, urls.count { it.contains("/artist-names") })
            saved.value = ""
            runCurrent()
            assertEquals(2, urls.count { it.contains("/artist-names") })
        }
    }

    @Test fun recentRowsContinueAcrossEmptyPagesAndStopAfterFailureUntilRetry() = runTest {
        val urls = mutableListOf<String>()
        val page = """{"data":[],"pagination":{"has_more":true,"cursor":"next","limit":200},"meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray()
        var fail = true
        withModel(get = { url ->
            urls.add(url)
            if (url.contains("cursor=next")) {
                if (fail) throw IOException("offline") else HttpResult(200, empty)
            } else HttpResult(200, if (url.contains("/feeds/recent")) page else empty)
        }) { model, _ ->
            runCurrent()
            val need = model.needRecentRows(null)
            runCurrent()
            assertEquals("musicindex ADR 0125 R-API-4", 3, urls.count { it.contains("/feeds/recent") })
            assertEquals("musicindex ADR 0125 R-API-4", ReadFailure.TRANSPORT,
                (model.recent.value.state as? ListState.Failed)?.failure)
            runCurrent()
            assertEquals("musicindex ADR 0125 R-API-4", 3, urls.count { it.contains("/feeds/recent") })
            fail = false
            model.retryRecent()
            runCurrent()
            assertEquals(4, urls.count { it.contains("/feeds/recent") })
            assertEquals(3, urls.count { it.contains("cursor=next") })
            assertFalse(model.recent.value.canLoadMore)
            model.releaseRecentRows(need)
        }
    }

    /** musicindex ADR 0169 R-SINGLES-4 and R-SINGLES-6: the kind goes to the query, and a group gives its page. */
    @Test fun theKindRowOpensTheListAgainAndAGroupGivesItsPage() = runTest {
        val urls = mutableListOf<String>()
        val options = """{"list_filters":{"feeds/recent":{"feed":["kind","tracks","min_tracks","not_explicit"]}}}""".toByteArray()
        val rows = listOf("a", "b", "c").joinToString(",") { """{"feed_guid":"$it","title":"Single $it","feed_url":"https://feed.example/$it",
            "copy_count":0,"created_at":0,"updated_at":0,"explicit":false,"episode_count":1,"newest_item_at":100,"release_artist":"Ada"}""" }
        val page = """{"data":[$rows],"pagination":{"has_more":false,"cursor":null},"meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray()
        withModel(get = { url ->
            urls.add(url)
            HttpResult(200, when {
                url.endsWith("/v1/node/capabilities") -> options
                url.contains("/feeds/recent") -> page
                else -> empty
            })
        }) { model, _ ->
            runCurrent()
            fun recent() = urls.filter { it.contains("/feeds/recent") }
            assertEquals(listOf("All", "Albums and EPs", "Singles"), model.recent.value.releaseFilters.map { it.label })
            assertFalse(recent().single().contains("tracks="))
            val group = (model.recent.value.items.single() as RecentFeedItem.Singles).group
            var opened: SinglesPage? = null
            backgroundScope.launch { opened = model.singlesPage(group.id, "en") }
            runCurrent()
            assertEquals(listOf("a", "b", "c"), opened!!.rows.map { it.feedGuid })
            assertEquals("Play 3 Singles", opened!!.playLabel)
            model.selectReleases(ReleaseFilter.ALL)
            runCurrent()
            assertEquals(1, recent().size)
            model.selectReleases(ReleaseFilter.SINGLES)
            runCurrent()
            assertEquals(2, recent().size)
            assertTrue(recent().last().contains("tracks=1"))
            assertEquals(ReleaseFilter.SINGLES, model.recent.value.releaseFilters.single { it.selected }.filter)
        }
    }

    @Test fun sendsLibrarySearchTextForTypingSubmitAndClear() = runTest {
        val texts = mutableListOf<String>()
        withModel(onLibrarySearch = { texts.add(it) }) { model, _ ->
            model.onText("  artist:Beyonce  ")
            model.onText("")
            model.submit("Beyonce")
            model.onText("   ")
            assertEquals(listOf("  artist:Beyonce  ", "", "Beyonce", "   "), texts)
        }
    }

    @Test fun typingSubmitAndClearFollowTheOpenLifecycle() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { urls.add(it); HttpResult(200, empty) }) { model, _ ->
            model.onText("")
            runCurrent()
            assertEquals(2, urls.size)
            assertEquals(nodeOptionsUrl(base), urls.first())
            model.onText("rain")
            advanceTimeBy(499)
            runCurrent()
            assertEquals(2, urls.size)
            assertTrue(model.typingDelay.value)
            model.onText("snow")
            advanceTimeBy(499)
            assertEquals(2, urls.size)
            advanceTimeBy(1)
            runCurrent()
            assertEquals(6, urls.size)
            assertTrue(urls.drop(2).all { it.contains("q=snow") })
            assertEquals("snow", model.openedText.value)
            assertFalse(model.typingDelay.value)
            model.onText(" snow ")
            advanceTimeBy(500)
            runCurrent()
            assertEquals(6, urls.size)
            model.submit("rain")
            runCurrent()
            assertEquals(10, urls.size)
            model.onText("")
            runCurrent()
            assertNull(model.openedText.value)
            assertTrue(model.views.value.scopes.all { it.rows.isEmpty() && it.state == ListState.Idle })
            model.onText("pending")
            model.onText("")
            advanceTimeBy(500)
            runCurrent()
            assertEquals(10, urls.size)
        }
    }

    @Test fun processLifecyclePausesAllListsAndRecentOpensOnlyOnce() = runTest {
        val urls = mutableListOf<String>()
        withModel(started = false, get = { urls.add(it); HttpResult(200, empty) }) { model, owner ->
            model.submit("rain")
            model.onText("artist:ab")
            advanceTimeBy(500)
            runCurrent()
            assertEquals(listOf(nodeOptionsUrl(base)), urls)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/feeds/recent") })
            assertEquals(1, urls.count { it.contains("/artist-names") })
            val count = urls.size
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            model.submit("snow")
            runCurrent()
            assertEquals(count, urls.size)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            runCurrent()
            assertEquals(count + 4, urls.size)
            assertEquals(1, urls.count { it.contains("/feeds/recent") })
        }
    }

    @Test fun nodeOptionsSetTheSearchPlan() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { url ->
            urls.add(url)
            HttpResult(200, if (url == nodeOptionsUrl(base)) """{"capabilities":["search_medium"]}""".toByteArray() else empty)
        }) { model, _ ->
            assertNull(model.options.value)
            model.submit("content:music")
            runCurrent()
            assertEquals(nodeOptionsUrl(base), urls.first())
            assertTrue(model.options.value!!.list.plan.searchMedium)
            assertTrue(urls.any { it.contains("/search?") })
        }
    }

    /** musicindex ADR 0149 R-PODSEARCH-1 items 1 to 6. */
    @Test fun podcastsGiveAShowAndAnEpisodeAfterTheMusicScopes() = runTest {
        withModel(get = { url ->
            HttpResult(200, if (PodcastSearchCase.isPodcast(url)) PodcastSearchCase.body else empty)
        }) { model, _ ->
            model.submit(PodcastSearchCase.TEXT)
            runCurrent()
            val view = model.views.value
            assertEquals(listOf(SearchListScope.RELEASES, SearchListScope.TRACKS, SearchListScope.ARTISTS,
                SearchListScope.BACKSTAGE, SearchListScope.PODCASTS), view.scopes.map { it.scope })
            val rows = view.scopes.first { it.scope == SearchListScope.PODCASTS }.rows
            val types = rows.map { row -> row.lines.flatMap { it.parts }.filterIsInstance<RowPart.Type>().single().word }
            assertEquals(listOf("Show", "Episode"), types)
            assertEquals(SearchListRowTarget.Show("s1", PodcastSearchCase.SHOW), rows[0].target)
            assertEquals(SearchListRowTarget.Episode("s1", "e1", "Ho-Ho-Homegrown Hits"), rows[1].target)
            assertEquals(rows, view.all.podcasts)
            assertEquals(AllSection.Index(org.rainbrook.rainbrook.R.string.scope_podcasts, rows),
                allSections(emptyList(), view.all).last())
            // R-PODSEARCH-1 item 5: a show page and an episode page in the group podcast.
            assertEquals(Page.Podcast("s1", null, PodcastSearchCase.SHOW), rows[0].target.page())
            assertEquals(Page.Podcast("s1", "e1", "Ho-Ho-Homegrown Hits"), rows[1].target.page())
        }
    }

    /** musicindex ADR 0149 R-PODSEARCH-2: after a 404 the scope Podcasts stays with the note and no list error. */
    @Test fun aPodcast404KeepsTheScopeWithTheNote() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { url ->
            urls.add(url)
            if (PodcastSearchCase.isPodcast(url)) HttpResult(404, ByteArray(0)) else HttpResult(200, empty)
        }) { model, _ ->
            model.submit("rain")
            runCurrent()
            assertEquals(1, urls.count(PodcastSearchCase::isPodcast))
            val scopes = model.views.value.scopes
            assertEquals(listOf(SearchListScope.RELEASES, SearchListScope.TRACKS, SearchListScope.ARTISTS,
                SearchListScope.BACKSTAGE, SearchListScope.PODCASTS), scopes.map { it.scope })
            val podcasts = scopes.last()
            assertEquals(ListState.Idle, podcasts.state)
            assertTrue(podcasts.rows.isEmpty())
            assertEquals("This index has no podcasts.", podcasts.note?.title)
            assertNull(model.views.value.all.podcasts)
            model.submit("snow")
            runCurrent()
            assertEquals(1, urls.count(PodcastSearchCase::isPodcast))
        }
    }

    /** musicindex ADR 0149 R-PODSEARCH-4: the browse tab Podcasts opens on its first selection only. */
    @Test fun podcastsBrowseTabReadsTheShowsOnSelection() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { url ->
            urls.add(url)
            if (url.contains("/podcast/v1/feeds/recent")) HttpResult(404, ByteArray(0)) else HttpResult(200, empty)
        }) { model, _ ->
            runCurrent()
            assertTrue(urls.none { it.contains("/podcast/") })
            model.selectBrowse(BrowseTab.PODCASTS)
            runCurrent()
            model.selectBrowse(BrowseTab.RELEASES)
            model.selectBrowse(BrowseTab.PODCASTS)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/podcast/v1/feeds/recent") })
            assertEquals(ListState.Idle, model.podcasts.value.state)
            assertEquals("This index has no podcasts.", model.podcasts.value.note)
        }
    }

    /** musicindex ADR 0149 R-PODSEARCH-2 item 2. */
    @Test fun aPodcastFailureStaysInThePodcastScope() = runTest {
        withModel(get = { url ->
            if (PodcastSearchCase.isPodcast(url)) HttpResult(500, ByteArray(0)) else HttpResult(200, empty)
        }) { model, _ ->
            model.submit("rain")
            runCurrent()
            val scopes = model.views.value.scopes
            assertTrue(scopes.first { it.scope == SearchListScope.PODCASTS }.state is ListState.Failed)
            assertTrue(scopes.filter { it.scope != SearchListScope.PODCASTS }.all { it.state == ListState.Idle })
        }
    }

    @Test fun explicitFilterAppliesToTheFirstRecentRequestWithNoSavedText() = runTest {
        val urls = mutableListOf<String>()
        val show = MutableStateFlow(false)
        val options = """{"list_filters":{"feeds/recent":{"feed":["not_explicit"]}}}""".toByteArray()
        withModel(showExplicit = show, get = { url ->
            urls.add(url)
            HttpResult(200, if (url == nodeOptionsUrl(base)) options else empty)
        }) { _, _ ->
            runCurrent()
            val first = urls.filter { it.contains("/feeds/recent") }
            assertEquals(1, first.size)
            assertTrue(first.single().contains("not_explicit=true"))
            show.value = true
            runCurrent()
            val recent = urls.filter { it.contains("/feeds/recent") }
            assertEquals(2, recent.size)
            assertFalse(recent.last().contains("not_explicit"))
        }
    }

    @Test fun savedFilterAppliesBeforeSearchAndReopensAllListsWhenCleared() = runTest {
        val urls = mutableListOf<String>()
        val saved = MutableStateFlow("-host:wavlake.com")
        val capabilities = """{"search_filters":{"feed":["not_host"],"track":["not_host"],"publisher":["not_host"]}}""".toByteArray()
        withModel(savedFilter = saved, get = { url ->
            urls.add(url)
            HttpResult(200, if (url == nodeOptionsUrl(base)) capabilities else empty)
        }) { model, _ ->
            model.submit("rain")
            runCurrent()
            val searches = urls.filter { it.contains("/search?") }
            assertEquals(4, searches.size)
            assertTrue(searches.all { it.contains("not_host=wavlake.com") })
            assertEquals(1, urls.count { it.contains("/feeds/recent") })
            assertTrue(model.recent.value.filter is FilterState.Partial)
            assertTrue(model.views.value.all.filter == FilterState.Full)
            model.onText("artist:ab")
            advanceTimeBy(500)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/artist-names") })
            assertTrue(model.names.value?.second?.filter is FilterState.Partial)
            val count = urls.size
            saved.value = ""
            runCurrent()
            val reopened = urls.drop(count)
            assertEquals(4, reopened.count { it.contains("/search?") })
            assertEquals(1, reopened.count { it.contains("/feeds/recent") })
            assertEquals(1, reopened.count { it.contains("/artist-names") })
            assertTrue(reopened.none { it.contains("not_host") })
            assertEquals(FilterState.Off, model.recent.value.filter)
            assertEquals(FilterState.Off, model.names.value?.second?.filter)
            assertEquals(FilterState.Off, model.views.value.all.filter)
            val clearedCount = urls.size
            saved.value = ""
            runCurrent()
            assertEquals(clearedCount, urls.size)
        }
    }

    @Test fun queuedOpensKeepTheirOrderUntilOptionsArrive() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        var first = true
        var held: Runnable? = null
        val io = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
                if (first) {
                    first = false
                    held = block
                } else dispatcher.dispatch(context, block)
            }
        }
        val urls = mutableListOf<String>()
        val store = ViewModelStore()
        val http: ListHttp = { url, _, _ -> urls.add(url); HttpResult(200, empty) }
        val language = MutableStateFlow("en")
        val options = NodeOptionsModel(base, http, { testScheduler.currentTime }, backgroundScope, dispatcher, io, language)
        options.open()
        val model = SearchModel(http, { testScheduler.currentTime }, dispatcher, io, owner.lifecycle,
            language = language, optionsModel = options)
        store.put("search", model)
        try {
            runCurrent()
            assertNotNull(held)
            model.onText("rain")
            advanceTimeBy(500)
            runCurrent()
            model.submit("snow")
            runCurrent()
            assertNull(model.options.value)
            assertTrue(urls.isEmpty())
            dispatcher.dispatch(kotlin.coroutines.EmptyCoroutineContext, held!!)
            runCurrent()
            assertEquals(nodeOptionsUrl(base), urls.first())
            val searches = urls.filter { it.contains("/search?") }
            assertEquals(8, searches.size)
            assertTrue(searches.take(4).all { it.contains("q=rain") })
            assertTrue(searches.drop(4).all { it.contains("q=snow") })
        } finally {
            store.clear()
            options.close()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun fieldEditsUseTheCursorAndAnInvalidChoiceChangesNothing() = runTest {
        withModel { model, _ ->
            runCurrent()
            model.onText("rain ar kind:album", 7)
            val row = model.fields.value.rows.first { it is SearchFieldListRow.Field && it.field.token == "artist:" }
            val edit = model.applyRow(SearchFieldChoice.Row(row))!!
            assertEquals("rain artist: kind:album", edit.text)
            assertEquals(12u, edit.cursor)
            assertEquals(fieldListRows(edit.text, 12u, SearchLibrary.ABSENT, model.options.value!!.list.plan, "en"), model.fields.value)
            model.onText("\"rain storm\"", 5)
            val before = model.fields.value
            assertNull(before.edit)
            assertNull(model.applyRow(SearchFieldChoice.Name("No range")))
            assertEquals("\"rain storm\"", model.text.value)
            assertEquals(before, model.fields.value)
        }
    }

    @Test fun namesWaitForTheLastChangeAndCloseOutsideArtist() = runTest {
        val urls = mutableListOf<String>()
        withModel(get = { urls.add(it); HttpResult(200, empty) }) { model, _ ->
            runCurrent()
            model.onText("artist:a")
            advanceTimeBy(499)
            runCurrent()
            assertFalse(urls.any { it.contains("/artist-names") })
            model.onText("artist:ab")
            advanceTimeBy(499)
            runCurrent()
            assertFalse(urls.any { it.contains("/artist-names") })
            advanceTimeBy(1)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/artist-names") })
            assertEquals("ab", model.names.value?.first?.prefix)
            // A selection or composition change gives the same text and cursor. The names list stays open.
            model.onText("artist:ab", 9)
            advanceTimeBy(600)
            runCurrent()
            assertEquals(1, urls.count { it.contains("/artist-names") })
            assertEquals("ab", model.names.value?.first?.prefix)
            model.onText("release:ab")
            runCurrent()
            assertNull(model.names.value?.first?.prefix)
        }
    }

    @Test fun textChangesRetryFailedNamesAfterTheTypingPause() = runTest {
        val requests = mutableListOf<String>()
        withModel(get = { url ->
            if ("/artist-names" in url) {
                requests.add(url)
                if (requests.size <= 2) HttpResult(500, ByteArray(0)) else HttpResult(200, empty)
            } else HttpResult(200, empty)
        }) { model, _ ->
            val quoted = "artist:\"ra\""
            model.onText(quoted)
            advanceTimeBy(500)
            runCurrent()
            val failed = requireNotNull(model.names.value)
            assertTrue(failed.second.state is ListState.Failed)
            assertEquals(1, requests.size)

            model.onText(quoted, quoted.lastIndex)
            advanceTimeBy(500)
            runCurrent()
            assertEquals(failed, model.names.value)
            assertEquals(1, requests.size)

            model.onText("artist:ra")
            assertEquals(failed.first, model.fields.value.names)
            assertNull(model.names.value)
            advanceTimeBy(499)
            runCurrent()
            assertEquals(1, requests.size)
            advanceTimeBy(1)
            runCurrent()
            assertEquals(listOf(requests.first(), requests.first()), requests)
            assertTrue(model.names.value?.second?.state is ListState.Failed)

            model.onText("artist:ram")
            assertNull(model.names.value)
            advanceTimeBy(500)
            runCurrent()
            val succeeded = requireNotNull(model.names.value)
            assertEquals("ram", succeeded.first.prefix)
            assertEquals(ListState.Idle, succeeded.second.state)
            assertEquals(3, requests.size)
            assertNotEquals(requests.first(), requests.last())

            model.onText("artist:\"ram")
            assertEquals(succeeded.first, model.fields.value.names)
            advanceTimeBy(500)
            runCurrent()
            assertEquals(succeeded, model.names.value)
            assertEquals(3, requests.size)
        }
    }

    @Test fun reconnectRetriesOnlyFailedVisibleScopesOnce() = runTest {
        val requests = mutableListOf<String>()
        var offline = true
        withModel(get = { url ->
            if (url.contains("/search?")) {
                requests.add(url)
                if (offline && url.contains("type=track")) throw IOException("Network failed")
            }
            HttpResult(200, empty)
        }) { model, _ ->
            val available = MutableStateFlow(true)
            backgroundScope.launch { model.retryWhenNetworkReturns(available) { null } }
            runCurrent()
            available.value = false
            model.submit("rain")
            runCurrent()
            val trackRequests = requests.filter { it.contains("type=track") }
            val failed = trackRequests.first()
            assertEquals("musicindex ADR 0125 R-API-4", listOf(failed, failed), trackRequests)
            val trackState = model.views.value.scopes.single { it.scope == SearchListScope.TRACKS }.state
            assertEquals("musicindex ADR 0125 R-API-4", ReadFailure.TRANSPORT, (trackState as? ListState.Failed)?.failure)
            requests.clear()
            offline = false
            available.value = true
            runCurrent()
            assertEquals(listOf(failed), requests)
            available.value = false
            runCurrent()
            available.value = true
            runCurrent()
            assertEquals(listOf(failed), requests)
        }
    }

    @Test fun theNetworkReturnSendsNoSearchAgainAfterAnHttpAnswer() = runTest {
        val requests = mutableListOf<String>()
        var status = 500
        withModel(get = { url ->
            requests += url
            if (url.contains("type=track")) HttpResult(status, empty) else HttpResult(200, empty)
        }) { model, _ ->
            val available = MutableStateFlow(false)
            backgroundScope.launch { model.retryWhenNetworkReturns(available) { null } }
            model.submit("rain")
            runCurrent()
            val rule = "musicindex ADR 0125 R-API-4 item 1"
            val state = model.views.value.scopes.single { it.scope == SearchListScope.TRACKS }.state
            assertEquals(rule, ReadFailure.ANSWER, (state as? ListState.Failed)?.failure)
            requests.clear()
            available.value = true
            runCurrent()
            assertEquals(rule, emptyList<String>(), requests)
            status = 200
            model.retryFailed(null)
            runCurrent()
            assertEquals("Try Again sends each failed search", 1, requests.size)
        }
    }

    @Test fun theNetworkReturnReadsTheNodeOptionsOneTimeAfterATransportError() = runTest {
        val requests = mutableListOf<String>()
        var offline = true
        withModel(get = { url ->
            requests += url
            if (offline) throw IOException("offline")
            HttpResult(200, empty)
        }) { model, _ ->
            val available = MutableStateFlow(false)
            backgroundScope.launch { model.retryWhenNetworkReturns(available) { null } }
            model.submit("rain")
            runCurrent()
            assertEquals("musicindex ADR 0125 R-API-4", List(2) { nodeOptionsUrl(base) }, requests)
            requests.clear()
            offline = false
            available.value = true
            runCurrent()
            assertEquals(1, requests.count { it == nodeOptionsUrl(base) })
            assertEquals(4, requests.count { it.contains("/search?") })
        }
    }

    @Test fun releaseNamesUseTheSavedFilterAndApplyTheRow() = runTest {
        val urls = mutableListOf<String>()
        val capabilities = """{"list_filters":{"feeds/by-name":{"feed":["not_host"]}}}""".toByteArray()
        val release = """{"data":[{"feed_guid":"release","title":"Ab Album","sort_name":"ab album","feed_url":"https://feeds.example/album","raw_medium":"music","copy_count":0,"created_at":0,"updated_at":0,"explicit":false,"episode_count":1}],"pagination":{"has_more":false},"meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray()
        withModel(savedFilter = MutableStateFlow("-host:example.com"), get = { url ->
            urls.add(url)
            HttpResult(200, when (url.substringBefore('?')) {
                nodeOptionsUrl(base) -> capabilities
                "$base/v1/feeds/by-name" -> release
                else -> empty
            })
        }) { model, _ ->
            runCurrent()
            model.onText("release:ab")
            advanceTimeBy(499)
            runCurrent()
            assertTrue(urls.none { it.contains("/feeds/by-name") })
            advanceTimeBy(1)
            runCurrent()
            val url = urls.single { it.contains("/feeds/by-name") }
            assertTrue(url, "from=ab" in url)
            assertTrue(url, "not_host=example.com" in url)
            val row = fieldPanelRows(model.fields.value, model.names.value, "Music Index").single { it.title == "Ab Album" }
            assertEquals("Music Index", row.detail)
            assertEquals("release:\"Ab Album\"", model.applyRow(row.choice)?.text?.trimEnd())
        }
    }

    @Test fun libraryNamesShowDuringTheTypingPauseAndAfterANodeFailure() = runTest {
        val requests = mutableListOf<Pair<LibraryNameField, String>>()
        val urls = mutableListOf<String>()
        val library = MutableStateFlow(listOf("Alpha", "Beta"))
        withModel(get = { url ->
            urls.add(url)
            if ("/feeds/by-name" in url) HttpResult(500, ByteArray(0)) else HttpResult(200, empty)
        }, fieldNames = { field, prefix ->
            requests.add(field to prefix)
            library.map { names -> names.filter { it.startsWith(prefix, ignoreCase = true) }
                .map { LibraryNameRow(id = "Library:${it.lowercase()}", name = it, isExplicit = false) } }
        }) { model, _ ->
            model.onText("release:a")
            runCurrent()
            assertTrue(model.typingDelay.value)
            assertTrue(urls.none { "/feeds/by-name" in it })
            assertEquals("Alpha", model.libraryNames.value?.second?.single()?.name)

            advanceTimeBy(501)
            runCurrent()
            assertTrue(urls.any { "/feeds/by-name" in it })
            assertEquals("Alpha", model.libraryNames.value?.second?.single()?.name)

            model.onText("artist:b")
            assertNull(model.libraryNames.value)
            runCurrent()
            assertEquals("Beta", model.libraryNames.value?.second?.single()?.name)
            library.value = listOf("Bravo")
            runCurrent()
            assertEquals("Bravo", model.libraryNames.value?.second?.single()?.name)

            model.onText("host:b")
            runCurrent()
            assertNull(model.libraryNames.value)
            assertEquals(listOf(LibraryNameField.RELEASE to "a", LibraryNameField.ARTIST to "b"), requests)
        }
    }

    @Test fun hostNamesRequireTheCapabilityAndApplyTheRow() = runTest {
        for (supported in listOf(false, true)) {
            val urls = mutableListOf<String>()
            val capabilities = if (supported) """{"capabilities":["host_list"]}""" else "{}"
            val hosts = """{"data":[{"host":"ab.example.com","feed_count":8}],"pagination":{"has_more":false},"meta":{"api_version":"1","node_pubkey":"node"}}"""
            withModel(savedFilter = MutableStateFlow("-host:example.com"), get = { url ->
                urls.add(url)
                HttpResult(200, when (url.substringBefore('?')) {
                    nodeOptionsUrl(base) -> capabilities.toByteArray()
                    "$base/v1/hosts" -> hosts.toByteArray()
                    else -> empty
                })
            }) { model, _ ->
                model.onText("host:ab")
                advanceTimeBy(501)
                runCurrent()
                val requests = urls.filter { it.substringBefore('?') == "$base/v1/hosts" }
                assertEquals(if (supported) 1 else 0, requests.size)
                if (supported) {
                    val url = requests.single()
                    assertTrue(url, "from=ab" in url)
                    assertFalse(url, "not_host" in url)
                    val row = fieldPanelRows(model.fields.value, model.names.value, "Music Index").single { it.title == "ab.example.com" }
                    assertEquals("host:ab.example.com", model.applyRow(row.choice)?.text?.trimEnd())
                }
            }
        }
    }

    /** One page of publisher results for Artists and Backstage. */
    private fun publisherPage(cursor: Int?, vararg rows: Pair<String, String>) = HttpResult(200, JSONObject()
        .put("data", JSONArray(rows.map { (id, role) -> JSONObject().put("entity_type", "publisher").put("entity_id", id)
            .put("title", id).put("rank", -1.0).put("quality_score", 1)
            .put("two_way_link_count", 1).put("agreed_roles", JSONArray(listOf(role))) }))
        .put("pagination", JSONObject().put("has_more", cursor != null).put("cursor", cursor?.toString() ?: JSONObject.NULL))
        .put("meta", JSONObject().put("api_version", "v1").put("node_pubkey", "node"))
        .toString().toByteArray())

    private fun SearchModel.rowCount(scope: SearchListScope) = views.value.scopes.first { it.scope == scope }.rows.size

    /** Runs a search whose publisher pages come from `pages`. `requests` gets the index of each page request. */
    private fun TestScope.withPublisherPages(pages: (Int) -> HttpResult, check: TestScope.(SearchModel, List<Int>) -> Unit) {
        val requests = mutableListOf<Int>()
        withModel(get = { url ->
            if (!url.contains("type=publisher")) HttpResult(200, empty) else {
                val page = Regex("cursor=(\\d+)").find(url)?.groupValues?.get(1)?.toInt() ?: 1
                requests.add(page)
                pages(page)
            }
        }) { model, _ -> check(model, requests) }
    }

    @Test fun twoPagesWithNoVisibleRowLoadTheThirdPage() = runTest {
        withPublisherPages({ page -> when (page) {
            1, 2 -> publisherPage(page + 1, "label-$page" to "label")
            else -> publisherPage(page + 1, "artist-$page" to "artist")
        } }) { model, requests ->
            model.needRows(SearchListScope.ARTISTS, null, 0)
            model.submit("rain")
            runCurrent()
            assertEquals(listOf(1, 2, 3), requests)
            assertEquals(1, model.rowCount(SearchListScope.ARTISTS))
        }
    }

    @Test fun aPageWithNoNewVisibleRowDoesNotStopAListWithRows() = runTest {
        withPublisherPages({ page -> when (page) {
            1 -> publisherPage(2, "artist-1" to "artist")
            4 -> publisherPage(null, "artist-4" to "artist")
            else -> publisherPage(page + 1, "label-$page" to "label")
        } }) { model, requests ->
            model.submit("rain")
            runCurrent()
            assertEquals(listOf(1), requests)
            model.needRows(SearchListScope.ARTISTS, model.views.value.scopes.first { it.scope == SearchListScope.ARTISTS }.rows.last().id, 1)
            runCurrent()
            assertEquals(listOf(1, 2, 3, 4), requests)
            assertEquals(2, model.rowCount(SearchListScope.ARTISTS))
        }
    }

    @Test fun theEndOfTheListStopsTheLoads() = runTest {
        withPublisherPages({ page -> publisherPage(if (page < 3) page + 1 else null, "label-$page" to "label") }) { model, requests ->
            model.needRows(SearchListScope.ARTISTS, null, 0)
            model.submit("rain")
            runCurrent()
            assertEquals(listOf(1, 2, 3), requests)
        }
    }

    @Test fun aFailedPageStopsTheLoads() = runTest {
        withPublisherPages({ page ->
            if (page == 2) HttpResult(500, ByteArray(0)) else publisherPage(page + 1, "label-$page" to "label")
        }) { model, requests ->
            model.needRows(SearchListScope.ARTISTS, null, 0)
            model.submit("rain")
            runCurrent()
            assertEquals(listOf(1, 2), requests)
            val part = model.views.value.scopes.first { it.scope == SearchListScope.ARTISTS }
            assertTrue(part.state is ListState.Failed && part.canLoadMore)
            // A new need, as when the tab shows again, does not send the failed request again.
            model.needRows(SearchListScope.ARTISTS, null, 0)
            advanceTimeBy(60_000)
            runCurrent()
            assertEquals(listOf(1, 2), requests)
            model.retryFailed(SearchListScope.ARTISTS)
            runCurrent()
            assertEquals(listOf(1, 2, 2), requests)
        }
    }

    @Test fun aReleasedNeedStopsTheLoadsButNotTheNeedOfASecondTab() = runTest {
        withPublisherPages({ page -> publisherPage(if (page < 4) page + 1 else null, "label-$page" to "label") }) { model, requests ->
            val artists = model.needRows(SearchListScope.ARTISTS, null, 0)
            model.releaseRows(artists)
            model.submit("rain")
            runCurrent()
            assertEquals(listOf(1), requests)
            // Compose can remove the old tab after the new tab shows.
            model.needRows(SearchListScope.BACKSTAGE, model.views.value.scopes.first { it.scope == SearchListScope.BACKSTAGE }.rows.last().id, 1)
            model.releaseRows(artists)
            runCurrent()
            assertEquals(listOf(1, 2), requests)
            assertEquals(2, model.rowCount(SearchListScope.BACKSTAGE))
        }
    }
}
