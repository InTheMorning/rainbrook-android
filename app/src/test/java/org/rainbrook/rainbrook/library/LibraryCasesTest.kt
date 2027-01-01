// Runs the shared Library cases through the Kotlin binding.
// Uses ffi/tests/kotlin/library/LibraryCases.kt of musicindex-lib at 6f415fa.
package org.rainbrook.rainbrook.library

import java.io.File
import org.junit.Test
import org.junit.Assert.*
import org.json.JSONArray
import org.json.JSONObject
import org.rainbrook.rainbrook.ui.json
import org.rainbrook.rainbrook.ui.withoutOldRowText
import uniffi.musicindex_ffi.*
import org.rainbrook.rainbrook.search.catalogFilter

private fun JSONObject.optional(key: String): Any? = if (isNull(key)) null else get(key)
private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
private fun kind(value: String): FollowKind = when (value) {
    "release" -> FollowKind.RELEASE
    "artistName" -> FollowKind.ARTIST_NAME
    "artistPublisher" -> FollowKind.ARTIST_PUBLISHER
    "playlist" -> FollowKind.PLAYLIST
    "curator" -> FollowKind.CURATOR
    else -> error("Unknown follow kind: $value")
}
private fun kindText(value: FollowKind): String = when (value) {
    FollowKind.RELEASE -> "release"
    FollowKind.ARTIST_NAME -> "artistName"
    FollowKind.ARTIST_PUBLISHER -> "artistPublisher"
    FollowKind.PLAYLIST -> "playlist"
    FollowKind.CURATOR -> "curator"
}
// A case record with no candidates reads as one candidate from its audio address, as the stored record of the crate
// reads (musicindex-lib api/src/library/stored.rs).
private fun media(v: JSONObject, key: String): List<MediaCandidate>? =
    v.optJSONArray(key)?.objects()?.map { c ->
        MediaCandidate(
            kind = MediaCandidateKind.valueOf(c.getString("kind").uppercase()),
            mimeType = (c.optional("mimeType") ?: c.optional("mime_type")) as? String,
            sources = c.getJSONArray("sources").objectsOfStrings(),
            title = c.optional("title") as? String,
            bitrate = (c.optional("bitrate") as? Number)?.toLong(),
            height = (c.optional("height") as? Number)?.toLong(),
            lang = c.optional("lang") as? String,
            codecs = c.optional("codecs") as? String,
            rel = c.optional("rel") as? String,
        )
    }

private fun JSONArray.objectsOfStrings(): List<String> = List(length()) { getString(it) }

private fun candidates(v: JSONObject): List<MediaCandidate> = media(v, "candidates")
    ?: mediaCandidates(ItemMedia(MediaEnclosureInput(v.optString("audioURL", v.optString("audio_url")), null), emptyList()), null)

private fun obj(v: List<MediaCandidate>): JSONArray = JSONArray(v.map { c ->
    JSONObject().put("kind", c.kind.name.lowercase()).put("mimeType", c.mimeType ?: JSONObject.NULL)
        .put("sources", JSONArray(c.sources)).put("title", c.title).put("bitrate", c.bitrate)
        .put("height", c.height).put("lang", c.lang).put("codecs", c.codecs).put("rel", c.rel)
})
private fun follow(v: JSONObject) = Follow(kind(v.getString("kind")), v.getString("key"), v.getString("name"))
private fun obj(v: Follow): JSONObject = JSONObject().put("kind", kindText(v.kind)).put("key", v.key).put("name", v.name)
private fun opaque(v: Any?): String? = when (v) {
    null -> null
    is String -> JSONObject.quote(v)
    else -> v.toString()
}
private fun parsed(v: String?): Any? = v?.let { org.json.JSONTokener(it).nextValue() }
private fun libraryPublisher(v: JSONObject) = LibraryPublisher(
    publisherFeedGuid = v.optional("publisher_feed_guid") as? String,
    remoteFeedTitle = v.optional("remote_feed_title") as? String,
    direction = v.optional("direction") as? String,
    musicFeedGuid = v.optional("music_feed_guid") as? String,
    remoteReleaseArtist = v.optional("remote_release_artist") as? String,
    remoteReleaseArtistSource = v.optional("remote_release_artist_source") as? String,
    twoWayValidated = v.optional("two_way_validated") as? Boolean,
    roleAgreement = v.optional("role_agreement") as? String,
    publisherRel = v.optional("publisher_rel") as? String,
    musicRel = v.optional("music_rel") as? String,
)
private fun obj(v: LibraryPublisher): JSONObject = JSONObject().apply {
    put("publisher_feed_guid", v.publisherFeedGuid)
    put("remote_feed_title", v.remoteFeedTitle)
    put("direction", v.direction)
    put("music_feed_guid", v.musicFeedGuid)
    put("remote_release_artist", v.remoteReleaseArtist)
    put("remote_release_artist_source", v.remoteReleaseArtistSource)
    put("two_way_validated", v.twoWayValidated)
    put("role_agreement", v.roleAgreement)
    put("publisher_rel", v.publisherRel)
    put("music_rel", v.musicRel)
}
private fun libraryArtistInputs(v: JSONObject) = LibraryArtistInputs(
    releaseArtist = v.optional("releaseArtist") as? String,
    releaseArtistSource = v.optional("releaseArtistSource") as? String,
    publishers = v.getJSONArray("publishers").objects().map(::libraryPublisher),
)
private fun obj(v: LibraryArtistInputs): JSONObject = JSONObject().apply {
    put("releaseArtist", v.releaseArtist)
    put("releaseArtistSource", v.releaseArtistSource)
    put("publishers", JSONArray(v.publishers.map(::obj)))
}
// A stored record of the group music has no "group" key (musicindex-lib api-task-050).
private fun group(v: JSONObject) = if (v.optional("group") == "podcast") MediumGroup.PODCAST else MediumGroup.MUSIC
private fun JSONObject.putGroup(v: MediumGroup) { if (v == MediumGroup.PODCAST) put("group", "podcast") }
private fun libraryTrack(v: JSONObject) = LibraryTrack(
    group = group(v),
    feedGuid = v.getString("feedGuid"),
    trackGuid = v.getString("trackGuid"),
    title = v.getString("title"),
    artist = v.getString("artist"),
    artistInputs = (v.optional("artistInputs") as? JSONObject)?.let(::libraryArtistInputs),
    releaseTitle = v.getString("releaseTitle"),
    typeWord = v.getString("typeWord"),
    releaseKind = v.optional("releaseKind") as? String,
    trackCount = (v.optional("trackCount") as? Number)?.toLong(),
    source = opaque(v.optional("source")),
    medium = v.optional("medium") as? String,
    podcastGuid = v.optional("podcastGuid") as? String,
    valueBlocks = opaque(v.optional("valueBlocks")),
    releaseDate = (v.optional("releaseDate") as? Number)?.toLong(),
    artworkUrl = v.optional("artworkURL") as? String,
    durationSeconds = (v.optional("durationSeconds") as? Number)?.toLong(),
    audioUrl = v.getString("audioURL"),
    candidates = candidates(v),
    match = v.optional("match") as? String,
    itemGuid = v.optional("itemGuid") as? String,
    channelValueBlocks = opaque(v.optional("channelValueBlocks")),
    pubDate = (v.optional("pubDate") as? Number)?.toLong(),
    hasSongs = v.optional("hasSongs") as? Boolean,
    isExplicit = v.optBoolean("isExplicit", v.optBoolean("is_explicit")),
    versions = media(v, "versions").orEmpty(),
)
private fun obj(v: LibraryTrack): JSONObject = JSONObject().apply {
    putGroup(v.group)
    put("feedGuid", v.feedGuid)
    put("trackGuid", v.trackGuid)
    put("title", v.title)
    put("artist", v.artist)
    put("artistInputs", v.artistInputs?.let(::obj))
    put("releaseTitle", v.releaseTitle)
    put("typeWord", v.typeWord)
    put("releaseKind", v.releaseKind)
    put("trackCount", v.trackCount)
    put("source", parsed(v.source))
    put("medium", v.medium)
    put("podcastGuid", v.podcastGuid)
    put("valueBlocks", parsed(v.valueBlocks))
    put("releaseDate", v.releaseDate)
    put("artworkURL", v.artworkUrl)
    put("durationSeconds", v.durationSeconds)
    put("audioURL", v.audioUrl)
    put("candidates", obj(v.candidates))
    if (v.versions.isNotEmpty()) put("versions", obj(v.versions))
    if (v.isExplicit) put("isExplicit", true)
    put("match", v.match)
    put("itemGuid", v.itemGuid)
    put("channelValueBlocks", parsed(v.channelValueBlocks))
    put("pubDate", v.pubDate)
    put("hasSongs", v.hasSongs)
}
private fun libraryRelease(v: JSONObject) = LibraryRelease(
    group = group(v),
    feedGuid = v.getString("feedGuid"),
    title = v.getString("title"),
    artist = v.getString("artist"),
    artistInputs = (v.optional("artistInputs") as? JSONObject)?.let(::libraryArtistInputs),
    typeWord = v.getString("typeWord"),
    releaseKind = v.optional("releaseKind") as? String,
    trackCount = (v.optional("trackCount") as? Number)?.toLong(),
    source = opaque(v.optional("source")),
    medium = v.optional("medium") as? String,
    podcastGuid = v.optional("podcastGuid") as? String,
    valueBlocks = opaque(v.optional("valueBlocks")),
    releaseDate = (v.optional("releaseDate") as? Number)?.toLong(),
    artworkUrl = v.optional("artworkURL") as? String,
    tracks = v.getJSONArray("tracks").objects().map(::libraryTrack),
    isExplicit = v.optBoolean("isExplicit", v.optBoolean("is_explicit")),
)
private fun obj(v: LibraryRelease): JSONObject = JSONObject().apply {
    putGroup(v.group)
    put("feedGuid", v.feedGuid)
    put("title", v.title)
    put("artist", v.artist)
    put("artistInputs", v.artistInputs?.let(::obj))
    put("typeWord", v.typeWord)
    put("releaseKind", v.releaseKind)
    put("trackCount", v.trackCount)
    put("source", parsed(v.source))
    put("medium", v.medium)
    put("podcastGuid", v.podcastGuid)
    put("valueBlocks", parsed(v.valueBlocks))
    put("releaseDate", v.releaseDate)
    put("artworkURL", v.artworkUrl)
    put("tracks", JSONArray(v.tracks.map(::obj)))
    if (v.isExplicit) put("isExplicit", true)
}
private fun bytes(v: JSONObject, key: String, root: File): ByteArray? = when {
    v.has(key + "_fixture") -> File(root, v.getString(key + "_fixture")).readBytes()
    v.has(key + "_text") -> (v.optional(key + "_text") as? String)?.toByteArray()
    v.has(key) -> v.get(key).toString().toByteArray()
    else -> null
}
private fun event(v: JSONObject, root: File): LibraryEvent = when (v.getString("type")) {
    "node_options" -> LibraryEvent.NodeOptions(nodeOptions(200u, v.getJSONObject("body").toString().toByteArray()))
    "read_artist_facts" -> LibraryEvent.ReadArtistFacts(v.getLong("now_ms").toULong(), v.getLong("unix_secs"), v.getBoolean("refresh"))
    "read_public_data" -> LibraryEvent.ReadPublicData(v.getLong("now_ms").toULong(), v.getLong("unix_secs"))
    "filter" -> LibraryEvent.Filter(v.optJSONObject("filter")?.let { value ->
        val fields = value.getJSONObject("fields")
        val search = fields.getJSONObject("search")
        val lists = fields.getJSONObject("lists")
        ListFilter(text = value.getString("text"), showExplicit = value.optBoolean("show_explicit", false), fields = FilterFields(
            search.keys().asSequence().associateWith { key ->
                search.getJSONArray(key).let { a -> (0 until a.length()).map { a.getString(it) } }
            },
            lists.keys().asSequence().associateWith { route ->
                val types = lists.getJSONObject(route)
                types.keys().asSequence().associateWith { key ->
                    types.getJSONArray(key).let { a -> (0 until a.length()).map { a.getString(it) } }
                }
            }))
    })
    "auto_download_podcasts" -> LibraryEvent.AutoDownloadPodcasts(v.getBoolean("on"), v.getLong("now_ms").toULong(), v.getLong("unix_secs"))
    "push_artists" -> LibraryEvent.PushArtists(v.getBoolean("on"), v.getLong("now_ms").toULong(), v.getLong("unix_secs"))
    "read_followed_feeds" -> LibraryEvent.ReadFollowedFeeds(v.getLong("now_ms").toULong(), v.getLong("unix_secs"), v.getBoolean("refresh"))
    "response" -> LibraryEvent.Response(v.getLong("request").toULong(), v.getInt("status").toUShort(), v.optional("retry_after") as? String, v.getJSONObject("body").toString().toByteArray(), v.getLong("now_ms").toULong())
    "network_failed" -> LibraryEvent.NetworkFailed(v.getLong("request").toULong())
    "clock" -> {
        val unixSecs = v.getLong("unix_secs")
        LibraryEvent.Clock(v.getLong("now_ms").toULong(), unixSecs,
            v.optLong("day_start_secs", Math.floorDiv(unixSecs, 86400L) * 86400L))
    }
    "add" -> LibraryEvent.Add(addItems(v.getJSONObject("items")))
    "load" -> LibraryEvent.Load(bytes(v, "library", root), bytes(v, "follows", root))
    "add_release" -> LibraryEvent.AddRelease(libraryRelease(v.getJSONObject("release")))
    "add_track" -> LibraryEvent.AddTrack(libraryTrack(v.getJSONObject("track")))
    "remove_release" -> LibraryEvent.RemoveRelease(v.getString("feed_guid"))
    "remove_track" -> LibraryEvent.RemoveTrack(v.getString("track_guid"))
    "set_artist_inputs" -> LibraryEvent.SetArtistInputs(v.getString("feed_guid"), libraryArtistInputs(v.getJSONObject("inputs")))
    "follow" -> LibraryEvent.Follow(follow(v.getJSONObject("follow")))
    "unfollow" -> LibraryEvent.Unfollow(kind(v.getString("kind")), v.getString("key"))
    "sort" -> LibraryEvent.Sort(libraryList(v.getString("list")), sort(v.getString("sort")))
    "podcast_view" -> LibraryEvent.PodcastView(PodcastView.valueOf(v.getString("view").uppercase()))
    "public_playlists_filter" -> LibraryEvent.PublicPlaylistsFilter(v.getBoolean("on"))
    "search" -> LibraryEvent.Search(v.getString("text"))
    "search_message" -> LibraryEvent.SearchMessage(v.getBoolean("shown"))
    "closed" -> LibraryEvent.Closed
    "app_paused" -> LibraryEvent.AppPaused
    "app_resumed" -> LibraryEvent.AppResumed
    else -> error("Unknown Library event: $v")
}
private fun obj(e: LibraryEffect): JSONObject = when (e) {
    is LibraryEffect.Download -> JSONObject().put("type", "download").put("tracks", JSONArray(e.tracks.map { it.trackGuid }))
    is LibraryEffect.Send -> JSONObject().put("type", "send").put("request", e.request.toLong()).put("url", e.url)
    is LibraryEffect.WakeAt -> JSONObject().put("type", "wake_at").put("at_ms", e.atMs.toLong())
    is LibraryEffect.SaveLibrary -> JSONObject().put("type", "save_library").put("json", JSONObject(String(e.json)))
    is LibraryEffect.SaveFollows -> JSONObject().put("type", "save_follows").put("json", JSONObject(String(e.json)))
}
private fun normalized(v: Any?): Any? = when (v) {
    is JSONObject -> v.keys().asSequence().associateWith { normalized(v.get(it)) }
    is JSONArray -> (0 until v.length()).map { normalized(v.get(it)) }
    is Number -> java.math.BigDecimal(v.toString()).stripTrailingZeros()
    JSONObject.NULL -> null
    else -> v
}
private fun libraryList(s: String): LibraryList = when(s) {
    "Artists" -> LibraryList.ARTISTS; "Releases" -> LibraryList.RELEASES; "Tracks" -> LibraryList.TRACKS; "Playlists" -> LibraryList.PLAYLISTS; else -> error(s)
}
private fun sort(s: String): ListSort = when(s) {
    "Newest" -> ListSort.NEWEST; "Oldest" -> ListSort.OLDEST; "AToZ" -> ListSort.A_TO_Z; "ZToA" -> ListSort.Z_TO_A; else -> error(s)
}
private fun sortText(s: ListSort): String = when(s) {
    ListSort.NEWEST -> "Newest"; ListSort.OLDEST -> "Oldest"; ListSort.A_TO_Z -> "AToZ"; ListSort.Z_TO_A -> "ZToA"
    ListSort.PAGE_ORDER -> "PageOrder"
    ListSort.PAGE_ORDER_REVERSED -> "PageOrderReversed"
}
private fun obj(r: LibraryArtistRow): JSONObject = JSONObject().apply {
    put("id", r.id); put("title", r.title); put("artwork_url", r.artworkUrl ?: JSONObject.NULL)
    put("cover_image_urls", JSONArray(r.coverImageUrls))
    put("is_explicit", r.isExplicit)
    put("kind", when(r.kind) { LibraryArtistKind.STATED -> "Stated"; LibraryArtistKind.INFERRED -> "Inferred"; LibraryArtistKind.NAMES -> "Names"; LibraryArtistKind.OTHER -> "Other"; LibraryArtistKind.NO_ARTIST -> "NoArtist" })
    put("route", when(val route = r.route) {
        null -> JSONObject.NULL
        is LibraryArtistRoute.Name -> JSONObject().put("Name", JSONObject().put("key", route.key).put("name", route.name))
        is LibraryArtistRoute.Publisher -> JSONObject().put("Publisher", JSONObject().put("feed_guid", route.feedGuid).put("name", route.name))
    })
    put("link_state", r.linkState?.name?.lowercase() ?: JSONObject.NULL)
    put("sort_date", r.sortDate ?: JSONObject.NULL)
    put("feed_guids", JSONArray(r.feedGuids)); put("release_ids", JSONArray(r.releaseIds)); put("single_track_ids", JSONArray(r.singleTrackIds))
}
private fun obj(r: LibrarySearchRow): JSONObject = when(r) {
    is LibrarySearchRow.Release -> JSONObject().put("kind", "release").put("id", r.id).put("release", obj(r.release)).put("matched_track", r.matchedTrack ?: JSONObject.NULL)
    is LibrarySearchRow.Track -> JSONObject().put("kind", "track").put("id", r.id).put("track", obj(r.track))
}
private fun obj(v: LibraryListsView): JSONObject = JSONObject().apply {
    put("sorts", JSONArray(v.sorts.map(::sortText))); put("releases", JSONArray(v.releases.map(::obj)))
    put("public_rows", JSONArray(v.publicRows.map(::obj)))
    put("tracks", JSONArray(v.tracks.map(::obj)))
    put("artists", JSONArray(v.artists.map(::obj)))
    put("sections", JSONArray(v.sections.map { rows -> JSONArray(rows.map { JSONObject().put("letter", it.letter).put("ids", JSONArray(it.ids)) }) }))
    put("search", JSONArray(v.search.map(::obj)))
    put("needs_facts", v.needsFacts); put("missing_feed_guids", JSONArray(v.missingFeedGuids))
}
private fun podcasts(model: LibraryModel, view: LibraryView, expected: JSONObject): JSONObject {
    val podcasts = view.lists.podcasts
    val showPages = JSONObject()
    podcasts.shows.forEach { show ->
        showPages.put(show.feedGuid, JSONArray(model.showEpisodes(show.feedGuid).map { it.trackGuid }))
    }
    return JSONObject().put("segments", JSONArray(view.lists.segments.map { it.name.lowercase() }))
        .put("music", JSONObject().put("releases", JSONArray(view.lists.releases.map { it.feedGuid }))
            .put("tracks", JSONArray(view.lists.tracks.map { it.trackGuid }))
            .put("artists", JSONArray(view.lists.artists.map { it.title })))
        .put("views", JSONArray(podcasts.views.map { it.name.lowercase() })).put("view", podcasts.view.name.lowercase())
        .put("shows", JSONArray(podcasts.shows.map { show ->
            JSONObject().put("feed_guid", show.feedGuid).put("title", show.title).put("artist", show.artist)
                .put("artwork_url", show.artworkUrl ?: JSONObject.NULL).put("is_saved_show", show.isSavedShow)
                .put("is_explicit", show.isExplicit).put("episode_count", show.episodeCount.toLong())
        }))
        .put("episodes", JSONArray(podcasts.episodes.map { it.trackGuid })).put("shows_empty", podcasts.showsEmpty)
        .put("episodes_empty", podcasts.episodesEmpty).put("show_pages", showPages)
        .apply {
            expected.optJSONObject("oldest_episode_order")?.let { shows ->
                val selections = readListSelections(null, ListLayout.ROWS).selectSort(PhoneList.EPISODES, ListSort.OLDEST)
                val orders = JSONObject()
                shows.keys().forEach { guid ->
                    val arrangement = libraryEpisodesList(model.showEpisodes(guid), selections, "en")
                    orders.put(guid, JSONArray(arrangement.order.map { it.toLong() }))
                }
                put("oldest_episode_order", orders)
            }
        }
}

private fun newItemCases(): List<JSONObject> =
    JSONObject(File(requireNotNull(System.getProperty("musicindex.newItemsCases"))).readText())
        .getJSONArray("cases").objects()

internal fun newItemsCaseView(name: String): LibraryView =
    replayNewItemsCase(newItemCases().single { it.getString("name") == name })

private fun replayNewItemsCase(case: JSONObject, checkView: (NewView, JSONObject) -> Unit = { _, _ -> }): LibraryView =
    LibraryModel.withBaseUrl("https://node.example").use { model ->
        val name = case.getString("name")
        val root = requireNotNull(File(requireNotNull(System.getProperty("musicindex.libraryCases"))).parentFile)
        if (case.has("library") || case.has("follows")) {
            model.update(LibraryEvent.Load(bytes(case, "library", root), bytes(case, "follows", root)))
        }
        val requests = mutableMapOf<String, ULong>()
        val removed = mutableMapOf<String, LibraryRelease>()
        for ((index, step) in case.getJSONArray("steps").objects().withIndex()) {
            val context = "$name step $index"
            val update = when (step.getString("type")) {
                "read" -> LibraryEvent.ReadFollowedFeeds(step.getLong("now_ms").toULong(),
                    step.getLong("unix_secs"), step.optBoolean("refresh"))
                "response" -> {
                    val url = step.getString("url")
                    val request = checkNotNull(requests.remove(url)) { "$context has no request for $url" }
                    LibraryEvent.Response(request, step.getInt("status").toUShort(),
                        step.optional("retry_after") as? String, step.getJSONObject("body").toString().toByteArray(),
                        step.getLong("now_ms").toULong())
                }
                "explicit_setting" -> LibraryEvent.Filter(ListFilter(step.getBoolean("show_explicit"), "",
                    FilterFields(emptyMap(), mapOf("feeds/by-name" to mapOf("feed" to listOf("not_explicit"))))))
                "played" -> LibraryEvent.Played(step.getString("track_guid"), step.getLong("played_ms").toULong(),
                    (step.optional("duration_ms") as? Number)?.toLong()?.toULong())
                "mark_heard" -> LibraryEvent.MarkHeard(step.getString("row_id"))
                "undo_mark_heard" -> LibraryEvent.UndoMarkHeard(step.getString("row_id"))
                "remove_release" -> {
                    val guid = step.getString("feed_guid")
                    removed[guid] = model.view("en").releases.single { it.feedGuid == guid }
                    LibraryEvent.RemoveRelease(guid)
                }
                "add_release" -> LibraryEvent.AddRelease(removed.getValue(step.getString("feed_guid")))
                "check" -> {
                    checkView(model.view("en").lists.new, step.getJSONObject("new"))
                    continue
                }
                "check_first_segment" -> {
                    check(model.firstSegment()?.name?.lowercase() == step.optional("segment")) { context }
                    continue
                }
                "check_saves" -> continue
                else -> event(step, root)
            }
            for (effect in model.update(update).filterIsInstance<LibraryEffect.Send>()) {
                check(requests.put(effect.url, effect.request) == null) { context }
            }
        }
        check(requests.isEmpty()) { "$name has pending requests: $requests" }
        val view = model.view("en")
        case.optJSONObject("new")?.let { checkView(view.lists.new, it) }
        view
    }

private fun obj(view: NewView): JSONObject = JSONObject()
    .put("count", view.count.toLong()).put("badge_label", view.badgeLabel ?: JSONObject.NULL)
    .put("new_track_guids", JSONArray(view.newTrackGuids))
    .put("sections", JSONArray(view.sections.map { section ->
        JSONObject().put("heading", section.heading.name.lowercase()).put("heading_text", section.headingText)
            .put("rows", JSONArray(section.rows.map { row ->
                val open = row.pageOpen as FeedPageEvent.Open
                JSONObject().put("id", row.id).put("kind", row.kind.name.lowercase()).put("title", row.title)
                    .put("is_explicit", row.isExplicit).put("image_url", row.imageUrl ?: JSONObject.NULL)
                    .put("new_count", row.newCount.toLong()).put("found_at", row.foundAt)
                    .put("accessibility_label", row.accessibilityLabel)
                    .put("page_open", JSONObject().put("kind", open.kind.name.lowercase()).put("feed_guid", open.feedGuid)
                        .put("track_guid", open.trackGuid ?: JSONObject.NULL).put("group", open.group.name.lowercase()))
                    .put("menu", JSONArray(row.menu.map { it.action.name.lowercase() }))
                    .put("lines", JSONArray(row.lines.map { it.json() }))
            }))
    }))

class LibraryCasesTest {
    @Test fun sharedNewItemsCases() {
        for (case in newItemCases()) {
            replayNewItemsCase(case) { view, expected ->
                expected.getJSONArray("sections").objects().forEach { section ->
                    section.getJSONArray("rows").objects().forEach { it.withoutOldRowText("subtitle") }
                }
                val actual = obj(view)
                check(normalized(actual) == normalized(expected)) { "${case.getString("name")}: $actual" }
            }
        }
    }

    @Test fun sharedModelAndAddCases() {
        check(libraryListSorts(LibraryList.ARTISTS).map(::sortText) == listOf("AToZ", "ZToA", "Newest", "Oldest"))
        for (list in listOf(LibraryList.RELEASES, LibraryList.TRACKS)) check(libraryListSorts(list).map(::sortText) == listOf("Newest", "Oldest", "AToZ", "ZToA"))
        val file = File(requireNotNull(System.getProperty("musicindex.libraryCases")))
        val root = requireNotNull(file.parentFile)
        val cases = listOf(file.name, "library-list-cases.json", "library-read-add-cases.json",
            "library-public-cases.json", "library-podcast-cases.json").flatMap { name ->
            JSONObject(File(root, name).readText()).getJSONArray("cases").objects()
        }
        for (c in cases) {
            LibraryModel.withBaseUrl("https://node.example").use { model ->
                for ((index, step) in c.getJSONArray("steps").objects().withIndex()) {
                    val effects = JSONArray(model.update(event(step.getJSONObject("event"), root)).map(::obj))
                    val v = model.view("en")
                    val actual = JSONObject().put("releases", JSONArray(v.releases.map(::obj)))
                        .put("singleTracks", JSONArray(v.singleTracks.map(::obj))).put("follows", JSONArray(v.follows.map(::obj)))
                        .put("allTracks", JSONArray(v.allTracks.map(::obj)))
                    if (step.getJSONObject("view").has("followed_feeds_by_follow")) {
                        actual.put("followed_feeds_by_follow", JSONArray(v.followedFeedsByFollow.map { JSONObject().put("kind", kindText(it.kind)).put("key", it.key).put("feed_guids", JSONArray(it.feedGuids)) }))
                    }
                    if (step.getJSONObject("view").has("followed_feeds")) {
                        actual.put("followed_feeds", JSONArray(v.followedFeeds)).put("followed_feeds_state", state(v.followedFeedsState))
                            .put("followed_feeds_read_at", v.followedFeedsReadAt ?: JSONObject.NULL).put("followed_feeds_is_due", v.followedFeedsIsDue)
                    }
                    if (step.getJSONObject("view").has("has_artist_facts")) {
                        actual.put("has_artist_facts", v.hasArtistFacts).put("artist_facts_read_at", v.artistFactsReadAt ?: JSONObject.NULL)
                            .put("artist_facts_state", state(v.artistFactsState)).put("has_public_data", v.hasPublicData)
                            .put("public_filter", filterState(v.publicFilter))
                    }
                    val expected = step.getJSONObject("view")
                    expected.optJSONObject("podcasts")?.let { actual.put("podcasts", podcasts(model, v, it)) }
                    if (expected.has("artist_push_feeds")) {
                        actual.put("artist_push_feeds", JSONArray(v.artistPushFeeds.map {
                            val group = when (it.group) {
                                MediumGroup.MUSIC -> "music"
                                MediumGroup.PODCAST -> "podcast"
                            }
                            JSONObject().put("feed_guid", it.feedGuid).put("group", group)
                                .put("explicit", it.explicit ?: JSONObject.NULL)
                        }))
                    } else {
                        effects.objects().filter { it.getString("type") == "save_follows" }.forEach { effect ->
                            effect.getJSONObject("json").getJSONArray("follows").objects().forEach { it.remove("pushFeeds") }
                        }
                    }
                    if (expected.has("artist_push_feeds_known")) {
                        actual.put("artist_push_feeds_known", v.artistPushFeedsKnown)
                    }
                    expected.optJSONObject("lists")?.let { lists ->
                        actual.put("lists", obj(v.lists))
                        val publicRows = v.lists.publicRows.associateBy { it.id }
                        lists.getJSONArray("public_rows").objects().forEach { row ->
                            row.optJSONObject("curator")?.let { curator ->
                                val parts = publicRows.getValue(row.getString("id")).lines.flatMap { it.parts }
                                val count = parts.filterIsInstance<RowPart.Count>().singleOrNull()
                                val date = parts.filterIsInstance<RowPart.Date>().singleOrNull()
                                if (curator.has("count")) {
                                    check(count?.value?.toLong() == (curator.optional("count") as? Number)?.toLong())
                                    check(count?.text == curator.optional("count_text"))
                                }
                                if (curator.has("newest_playlist_at")) {
                                    check(date?.unixSecs == (curator.optional("newest_playlist_at") as? Number)?.toLong())
                                }
                                curator.withoutOldRowText("label", "count", "count_text", "newest_playlist_at")
                            }
                        }
                        val artists = v.lists.artists.associateBy { it.id }
                        lists.getJSONArray("artists").objects().forEach { row ->
                            val artist = artists.getValue(row.getString("id"))
                            val dot = artist.lines.firstNotNullOfOrNull { it.dot }
                            when (row.optional("link_state")) {
                                null, "name" -> check(dot == null)
                                else -> check(dot == RowLineDot(RowDotColor.ARTIST, row.optBoolean("hollow", dot?.hollow == true)))
                            }
                            row.withoutOldRowText("type_word", "hollow")
                            if (!row.has("cover_image_urls")) row.put("cover_image_urls", JSONArray())
                            if (!row.has("is_explicit")) row.put("is_explicit", false)
                        }
                    }
                    check(normalized(effects) == normalized(step.getJSONArray("effects"))) { "${c.getString("name")} step $index effects: $effects" }
                    check(normalized(actual) == normalized(expected)) { "${c.getString("name")} step $index view: $actual" }
                    v.releases.forEach { check(model.containsFeed(it.feedGuid)) }
                    v.allTracks.forEach { check(model.containsTrack(it.trackGuid)) }
                    v.follows.forEach { check(model.isFollowed(it.kind, it.key)) }
                    check(!model.containsFeed("absent-guid"))
                    check(!model.containsTrack("absent-guid"))
                    check(!model.isFollowed(FollowKind.CURATOR, "absent-guid"))
                }
            }
        }
        println("Library: ${cases.size} cases passed")
        runAdds(JSONObject(File(requireNotNull(file.parentFile), "library-read-add-cases.json").readText()).getJSONArray("add_cases").objects())
    }

    // The Playlists segment shows the note of a public row as its second line (LibraryRoot).
    // A placeholder release artist gives no note (musicindex ADR 0180 R-CLIENT-3 item 2).
    @Test fun publicPlaylistRowWithPlaceholderArtistHasNoNote() {
        val file = File(requireNotNull(System.getProperty("musicindex.libraryCases")))
        val root = requireNotNull(file.parentFile)
        val case = JSONObject(File(root, "library-public-cases.json").readText()).getJSONArray("cases").objects()
            .single { it.getString("name") == "Public playlist rows get no Unknown artist" }
        LibraryModel.withBaseUrl("https://node.example").use { model ->
            PlaylistsModel().use { playlists ->
                case.getJSONArray("steps").objects().forEach { model.update(event(it.getJSONObject("event"), root)) }
                val view = model.view("en")
                val sections = playlistsSections(playlists.snapshot(), view, view.lists.sorts[LibrarySegment.Playlists.listIndex])
                val notes = sections.publicRows.associate { it.follow.key to it.note }
                assertEquals(mapOf("p2" to null, "p1" to "Real Curator"), notes)
            }
        }
    }

    @Test fun sharedRandomAlbumCases() {
        val file = File(requireNotNull(System.getProperty("musicindex.libraryListCases")))
        val fixture = JSONObject(file.readText()).getJSONObject("random_album")
        val releases = fixture.getJSONArray("releases").objects()
        for (case in fixture.getJSONArray("cases").objects()) {
            val name = case.getString("name")
            val saved = case.getJSONArray("saved").objectsOfStrings()
            val eligible = case.getJSONArray("eligible").objectsOfStrings().toSet()
            val queued = case.getJSONArray("queued").objectsOfStrings()
            LibraryModel().use { model ->
                if (case.optBoolean("load", true)) {
                    val library = JSONObject()
                        .put("releases", JSONArray(releases.filter { it.getString("feedGuid") in saved }))
                        .put("singleTracks", JSONArray())
                    model.update(LibraryEvent.Load(library.toString().encodeToByteArray(), null))
                }
                model.update(LibraryEvent.Filter(catalogFilter("", null, case.optBoolean("show_explicit"))))
                val found = (0 until 200).mapNotNull { seed ->
                    when (val album = model.randomAlbum(queued, seed.toULong())) {
                        is RandomAlbum.Available -> {
                            assertNull(name, case.optional("reason"))
                            if (seed == 0) {
                                assertEquals(name, case.getString("expected"), album.release.feedGuid)
                            }
                            val stored = releases.single { it.getString("feedGuid") == album.release.feedGuid }
                            val trackGuids = case.optJSONArray("expected_tracks")?.objectsOfStrings()
                                ?: stored.getJSONArray("tracks").objects()
                                    .filter { it.optString("audioURL").isNotEmpty() || (it.optJSONArray("candidates")?.length() ?: 0) > 0 }
                                    .map { it.getString("trackGuid") }
                            assertEquals(name, trackGuids, album.release.tracks.map { it.trackGuid })
                            album.release.feedGuid
                        }
                        is RandomAlbum.NotAvailable -> {
                            assertEquals(name, case.getString("reason"), album.reason.name.lowercase())
                            null
                        }
                    }
                }.toSet()
                assertEquals(name, eligible, found)
            }
        }
    }

    @Test fun sharedQueueMoreCases() {
        val file = File(requireNotNull(System.getProperty("musicindex.libraryListCases")))
        val fixture = JSONObject(file.readText()).getJSONObject("queue_more")
        val releases = fixture.getJSONArray("releases").objects()
        fun library(saved: List<String>) = JSONObject()
            .put("releases", JSONArray(releases.filter { it.getString("feedGuid") in saved }))
            .put("singleTracks", JSONArray())
            .toString().encodeToByteArray()
        fun item(value: JSONObject) = QueueItem(
            value.optBoolean("isExplicit"), group(value), value.getString("id"), value.getString("feedGuid"), value.getString("trackGuid"),
            value.getString("title"), value.optional("artist") as? String, null, value.getString("audioURL"),
            emptyList(), emptyList(), null,
        )
        fun JSONObject.words(key: String) = getJSONArray(key).let { array ->
            List(array.length()) { array.getString(it) }
        }
        for (case in fixture.getJSONArray("cases").objects()) {
            val name = case.getString("name")
            LibraryModel().use { model ->
                if (case.optBoolean("load", true)) model.update(LibraryEvent.Load(library(case.words("saved")), null))
                val show = case.optBoolean("show_explicit")
                model.update(LibraryEvent.Filter(catalogFilter("", null, show)))
                PlaybackQueue().use { queue ->
                    queue.update(QueueEvent.ExplicitItems(show, false))
                    queue.update(QueueEvent.StartContext(case.getJSONArray("context").objects().map(::item),
                        case.optInt("context_index").toUInt(), null))
                    queue.update(QueueEvent.AddToQueue(case.getJSONArray("up_next").objects().map(::item)))
                    if (case.optBoolean("play_up_next")) queue.update(QueueEvent.PlayRow(QueueSection.UP_NEXT, 0u))
                    val (actual, artist) = when (val more = model.queueMore(queue, case.optional("album_title") as? String)) {
                        is QueueMore.Album -> more.album to more.artistRelease
                        is QueueMore.Artist -> null to more.release
                        is QueueMore.NotAvailable -> {
                            assertEquals(name, case.getString("reason"), more.reason.name.lowercase())
                            null to null
                        }
                    }
                    assertEquals(name, case.has("reason"), actual == null && artist == null)
                    val expected = case.getJSONObject("expected")
                    val album = expected.optJSONObject("album")
                    assertEquals(name, album == null, actual == null)
                    if (actual != null && album != null) {
                        assertEquals(name, album.getString("feed_guid"), actual.feedGuid)
                        assertEquals(name, album.optional("title"), actual.title)
                        assertEquals(name, album.getBoolean("in_library"), actual.release != null)
                        val release = if (case.optBoolean("read_album")) LibraryModel().use { reader ->
                            reader.update(LibraryEvent.Load(library(listOf(actual.feedGuid)), null))
                            reader.view("en").releases.single()
                        } else actual.release
                        val tracks = release?.let { queueMoreTracks(it.tracks, queue) }.orEmpty()
                        assertEquals(name, expected.words("other_tracks"), tracks.map { it.trackGuid })
                    }
                    assertEquals(name, expected.optional("artist_release"), artist?.feedGuid)
                }
            }
        }
    }

    @Test fun sharedTrackCases() {
        val cases = JSONObject(File(requireNotNull(System.getProperty("musicindex.libraryTrackCases"))).readText()).getJSONArray("cases").objects()
        for (case in cases) {
            val v = case.getJSONObject("release")
            val publishers = v.getJSONArray("publishers").objects().map { p ->
                ReleasePublisherLink(p.getString("feed_guid"), p.optional("remote_feed_title") as? String,
                    p.optional("remote_release_artist") as? String, p.optional("remote_release_artist_source") as? String,
                    p.getBoolean("two_way_validated"), p.optional("role_agreement") as? String,
                    p.optional("publisher_rel") as? String, p.optional("music_rel") as? String)
            }
            val release = FeedPageRelease(feedGuid = v.getString("feed_guid"), title = v.getString("title"),
                releaseDate = (v.optional("release_date") as? Number)?.toLong(), imageUrl = v.optional("image_url") as? String,
                releaseKind = v.optional("release_kind") as? String, trackCount = v.getLong("track_count").toULong(),
                typeWord = v.getString("type_word"), releaseArtist = v.optional("release_artist") as? String,
                releaseArtistSource = v.optional("release_artist_source") as? String, publishers = publishers,
                    isExplicit = v.optBoolean("isExplicit", v.optBoolean("is_explicit")))
            val actual = feedPageLibraryTrack(queueItem(case.getJSONObject("item")), release)
            val expected = case.getJSONObject("expected")
            assertEquals(case.getString("name"), queueItem(expected), FeedPageItem(group = actual.group, feedGuid = actual.feedGuid,
                trackGuid = actual.trackGuid, title = actual.title, artist = actual.artist, imageUrl = actual.imageUrl,
                    audioUrl = actual.audioUrl, candidates = actual.candidates, durationSecs = actual.durationSecs,
                    isExplicit = actual.isExplicit, versions = actual.versions, pubDate = actual.pubDate))
        }
    }

}

private fun state(s: ListState): JSONObject = when(s) {
    ListState.Idle -> JSONObject().put("type", "idle")
    ListState.Loading -> JSONObject().put("type", "loading")
    is ListState.Paused -> JSONObject().put("type", "paused").put("until_ms", s.untilMs.toLong())
    is ListState.Failed -> JSONObject().put("type", "failed").put("text", s.text).put("failure", s.failure.name.lowercase())
}
private fun addItems(v: JSONObject): LibraryAddItems = if (v.getString("type") == "release")
    LibraryAddItems.Release(libraryRelease(v.getJSONObject("release"))) else LibraryAddItems.Tracks(v.getJSONArray("tracks").objects().map(::libraryTrack))
private fun obj(v: LibraryAddItems): JSONObject = when(v) {
    is LibraryAddItems.Release -> JSONObject().put("type", "release").put("release", obj(v.release))
    is LibraryAddItems.Tracks -> JSONObject().put("type", "tracks").put("tracks", JSONArray(v.tracks.map(::obj)))
}
private fun pageOpen(script: JSONObject): FeedPageEvent =
    FeedPageEvent.Open(FeedPageKind.RELEASE, script.getString("feed_guid"), script.optional("track_guid") as? String, group(script))
private fun page(script: JSONObject): FeedPageView = FeedPage("https://node.example").use { page ->
    page.update(FeedPageEvent.ExplicitItems(script.optBoolean("show_explicit"), SavedItems(emptyList(), emptyMap())))
    var effects = page.update(pageOpen(script))
    for (response in script.getJSONArray("responses").objects()) {
        val request = effects.single() as ListEffect.Send
        if (response.has("url")) check(request.url == response.getString("url")) { "Add page request: ${request.url}" }
        val body = response.optJSONObject("body") ?: response
        effects = page.update(FeedPageEvent.Response(request.request, response.optInt("status", 200).toUShort(), null, body.toString().toByteArray(), 0u, 0L))
    }
    val view = page.view("en")
    if (script.has("end_state")) {
        val actual = when (view.state) {
            is ListState.Loading -> "loading"
            is ListState.Paused -> "paused"
            else -> "ended"
        }
        check(actual == script.getString("end_state")) { "Add page state: $actual" }
    } else check(effects.isEmpty())
    if (script.optBoolean("replace_state_with_idle")) view.copy(state = ListState.Idle) else view
}
private fun queueItem(v: JSONObject) = FeedPageItem(group = group(v), feedGuid = v.getString("feed_guid"),
    trackGuid = v.getString("track_guid"), title = v.getString("title"), artist = v.optional("artist") as? String,
    imageUrl = v.optional("image_url") as? String, audioUrl = v.getString("audio_url"), candidates = candidates(v),
        durationSecs = (v.optional("duration_secs") as? Number)?.toLong(),
    isExplicit = v.optBoolean("is_explicit"), versions = media(v, "versions").orEmpty(),
    pubDate = (v.optional("pub_date") as? Number)?.toLong())
private fun runAdds(cases: List<JSONObject>) {
    for (c in cases) {
        val scripts = c.getJSONArray("pages").objects()
        val pages = scripts.filterNot { it.optBoolean("omit_page") }.map(::page)
        // musicindex ADR 0149 R-PODSEARCH-5: the crate gives the opens of the pages that the case reads.
        val opens = scripts.map(::pageOpen)
        val fromTarget = c.optBoolean("pages_from_target")
        val v = c.getJSONObject("target")
        try {
            if (v.getString("type") == "batch") {
                val items = c.getJSONArray("queue").objects().map {
                    LibraryBatchItem(queueItem(it), it.optJSONObject("kept")?.let(::libraryTrack))
                }
                if (fromTarget) check(libraryBatchPageOpens(items) == opens) { "Batch opens: ${c.getString("name")}" }
                val batch = libraryBatchTracks(items, pages)
                val actual = JSONObject().put("type", "batch").put("tracks", JSONArray(batch.tracks.map(::obj)))
                    .put("unused", JSONArray(batch.unused.map { it.trackGuid }))
                check(normalized(actual) == normalized(c.getJSONObject("expected"))) { "Batch: ${c.getString("name")}, result: $actual" }
                continue
            }
            val result = if (v.getString("type") == "queue") {
                val items = c.getJSONArray("queue").objects().map(::queueItem)
                if (fromTarget) check(libraryAddTrackPageOpens(items) == opens) { "Add opens: $c" }
                LibraryAddItems.Tracks(libraryAddTracks(items, pages))
            }
            else {
                val target = when(v.getString("type")) {
                    "release" -> LibraryAddTarget.Release(libraryRelease(v.getJSONObject("release")))
                    "tracks" -> LibraryAddTarget.Tracks(v.getJSONArray("tracks").objects().map(::libraryTrack))
                    "release_feed" -> LibraryAddTarget.ReleaseFeed(v.getString("feed_guid"), group(v))
                    "track" -> LibraryAddTarget.Track(v.getString("feed_guid"), v.getString("track_guid"), group(v))
                    else -> error("Unknown add target")
                }
                if (fromTarget) check(listOfNotNull(libraryAddPageOpen(target)) == opens) { "Add open: $c" }
                libraryAddItems(target, pages.firstOrNull())
            }
            check(!c.has("error"))
            check(normalized(obj(result)) == normalized(c.getJSONObject("expected"))) { "Add case: $c, result: ${obj(result)}" }
        } catch (error: LibraryAddException) {
            val name = when(error) {
                is LibraryAddException.UnplayableRelease -> "unplayable_release"
                is LibraryAddException.UnresolvedTrack -> "unresolved_track"
                is LibraryAddException.HiddenTracks -> "hidden_tracks"
                is LibraryAddException.InvalidJson -> throw error
            }
            check(name == c.getString("error")) { "Add error: $c" }
        }
    }
    println("Library add: ${cases.size} cases passed")
}

private fun obj(v: LibraryCuratorData): JSONObject = JSONObject().apply {
    put("roles", JSONArray(v.roles)); put("feed_guid", v.feedGuid); put("title", v.title)
    put("role", v.role ?: JSONObject.NULL)
}
private fun obj(v: LibraryFollowRow): JSONObject = JSONObject().apply {
    put("id", v.id); put("follow", obj(v.follow)); put("title", v.title); put("sort_name", v.sortName)
    put("sort_date", v.sortDate ?: JSONObject.NULL); put("curator", v.curator?.let(::obj) ?: JSONObject.NULL)
    put("note", v.note ?: JSONObject.NULL); put("artwork_url", v.artworkUrl ?: JSONObject.NULL); put("is_followed", v.isFollowed)
    put("route", JSONObject().put("kind", kindText(v.route.kind)).put("key", v.route.key).put("name", v.route.name))
}
private fun filterState(v: FilterState): JSONObject = when(v) {
    FilterState.Off -> JSONObject().put("type", "off")
    FilterState.Full -> JSONObject().put("type", "full")
    is FilterState.Partial -> JSONObject().put("type", "partial").put("missing", JSONArray(v.missing)).put("note", v.note)
    FilterState.NoRow -> JSONObject().put("type", "no_row")
    is FilterState.TooManyExclusions -> JSONObject().put("type", "too_many_exclusions").put("note", v.note)
}


class LibraryCompatibilityTest {
    @Test fun loadsCurrentIphoneLibraryWithoutLosingIdentities() {
        val bytes = File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes()
        val json = JSONObject(String(bytes))
        LibraryModel().use { model ->
            model.update(LibraryEvent.Load(bytes, null))
            val view = model.view("en")
            assertEquals(json.getJSONArray("releases").objects().map { it.getString("feedGuid") },
                view.releases.map { it.feedGuid })
            assertEquals(json.getJSONArray("singleTracks").objects().map { it.getString("trackGuid") },
                view.singleTracks.map { it.trackGuid })
        }
    }
}
