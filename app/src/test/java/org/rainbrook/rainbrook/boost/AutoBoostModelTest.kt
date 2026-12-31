package org.rainbrook.rainbrook.boost

import org.rainbrook.rainbrook.relay.HttpResult

import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import java.util.concurrent.Executor
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.BuildValues
import org.rainbrook.rainbrook.library.LibraryItem
import org.rainbrook.rainbrook.player.AudioClock
import uniffi.musicindex_ffi.*
import org.rainbrook.rainbrook.search.NodeOptionsModel
import org.rainbrook.rainbrook.search.NodeOptionsOwner

internal fun retryableHistoryPart() = BoostPartResult(
    "Example recipient", BoostPartKind.KEYSEND, 100_000, BoostPaymentResult.FAILED,
    BoostFailure.NotSent, BoostRetryPayment.Keysend("02" + "11".repeat(32), 100_000, emptyList()),
    1, BoostPaymentPath.KEYSEND,
)

internal fun retryableHistoryEntry() = BoostHistoryEntry(
    "C7435EC2-2FDD-4E9A-A59F-4A0A077C333B", 1_761_000_000, BoostEntryKind.MANUAL, "Example song", "Example artist",
    100, "Example message", listOf(retryableHistoryPart()),
)

private class FakeHistory(var entries: List<BoostHistoryEntry> = emptyList()) : BoostHistoryStorage {
    override suspend fun read() = entries
    override fun write(entries: List<BoostHistoryEntry>) {
        this.entries = entries
    }
}

class AutoBoostModelTest {
    @get:Rule val folder = TemporaryFolder(File("build").apply { mkdirs() })
    private var now = 0L
    private val settings = FakeSettings().apply { isEnabled = true; minimumPlaySeconds = 10 }
    private val overrides = FakeOverrides()
    private val limits = FakeLimit()
    private val store by lazy { DailySongRecordStore(folder.root, Executor { it.run() }) }
    private fun model() = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store, {}, scope = CoroutineScope(Dispatchers.Unconfined))
        .also(::playStation)
    /** The station "station" plays, so its override target applies. */
    private fun playStation(model: AutoBoostModel) = model.playingSource(PlayingShowSource(stationId = "station", stationName = "Station"))
    private fun track(block: String = "block") = RelayTrackDisplay("Artist", "Song", null,
        RelayValueIdentity("event", block), null, null, null, emptyList(), null)
    private fun payload(block: String = "block") = requireNotNull(decodeLiveValue(
        """{"title":"Song","eventGuid":"event","blockGuid":"$block","feedGuid":"feed","itemGuid":"item","value":{"destinations":[{"type":"lnaddress","address":"artist@merchant.io","split":100}]}}""".toByteArray()))
    private fun start(model: AutoBoostModel) { model.icyText("first", null); model.icyText("second", track()) }
    private fun complete(model: AutoBoostModel) { model.icyText("third", track("next")) }

    @Test fun manualOverrideRowsNameTheAlbumAndTheStation() {
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store,
            {}, stationName = { "Test Radio" }, scope = CoroutineScope(Dispatchers.Unconfined))
        playStation(model)
        model.selectedTrack(null, false)
        model.payload(payload(), 20.0, 100.0)
        model.hearPayloads(20.0)
        val track = track().copy(album = "Album")
        model.selectedTrack(track, false)
        assertEquals(listOf(BoostOverrideTarget.Release("feed") to "Album", BoostOverrideTarget.Station("station") to "Test Radio"),
            model.manualOverrideTargets(ManualBoostTarget.Station(track)))
    }

    private val node = """{"type":"node","address":"${"02" + "11".repeat(32)}","split":100}"""
    private fun valuePayload(fields: String) = requireNotNull(decodeLiveValue(
        """{"eventGuid":"event",$fields,"value":{"destinations":[$node]}}""".toByteArray()))
    private val showPayload = valuePayload(""""title":"Homegrown Hits","blockGuid":"show","type":"podcast","feedGuid":"show-feed","itemGuid":"show-item"""")
    private fun songPayload(block: String = "song") = valuePayload(
        """"title":"Jeff Across The Street","blockGuid":"$block","feedGuid":"song-feed","itemGuid":"song-item"""")

    /** A model that records the boost record of each payment, with "home HLS" as the selected station of the list. */
    private fun recordingModel(records: MutableList<JSONObject>,
        clock: AudioClock = AudioClock { now },
        fetchPlayFeed: suspend (String) -> HttpResult? = { null }) =
        AutoBoostModel(clock, settings, overrides, limits, store, {},
            walletText = { "wallet" }, stationName = { "home HLS" }, scope = CoroutineScope(Dispatchers.Unconfined),
            fetchPlayFeed = fetchPlayFeed, pay = { payer, _ ->
                records += JSONObject(recordText(payer))
                emptyList()
            })

    /** The boost record of the first keysend payment, as the wallet gets it. */
    private fun recordText(payer: BoostPayer): String {
        val effect = payer.start() as BoostPayerEffect.Pay
        val request = effect.payments.filterIsInstance<NwcRequest.PayKeysend>().first()
        val record = request.tlvRecords.first { it.tlvType == 7629169UL }
        return record.value.chunked(2).map { it.toInt(16).toByte() }.toByteArray().toString(Charsets.UTF_8)
    }

    private suspend fun boost(model: AutoBoostModel, payload: RelayValuePayload) {
        model.sendManualBoost(ManualBoostTarget.OnDemand(payload.title, "Kurtisdrums", payload), 100, "", "")
    }

    // musicindex ADR 0145 R-ABOUT-5 items 9 and 10.
    @Test fun manualBoostRecordHasTheNameOfTheSheetAndNotTheStoredName() = runBlocking {
        settings.senderName = "Stored name"
        val records = mutableListOf<JSONObject>()
        val model = recordingModel(records)
        val target = ManualBoostTarget.OnDemand("Song", "Artist", songPayload())
        for (name in listOf("Changed name", "")) {
            val sheet = org.rainbrook.rainbrook.ui.BoostSheetState(target, "100", settings.senderName)
            sheet.name.edit { replace(0, length, name) }
            sheet.send(model::sendManualBoost)
        }
        assertEquals("Changed name", records.first().getString("sender_name"))
        assertFalse("An empty name row must not send the stored name: ${records.last()}", records.last().has("sender_name"))
        assertEquals("Stored name", settings.senderName)
    }

    // musicindex ADR 0145 R-ABOUT-5 item 6.
    @Test fun autoBoostRecordHasTheStoredName() {
        settings.senderName = "Stored name"
        val records = mutableListOf<JSONObject>()
        val model = recordingModel(records, clock = AudioClock { now }.also { it.playing(true) })
        model.payload(valuePayload(""""title":"Song","blockGuid":"block","feedGuid":"feed","itemGuid":"item""""))
        start(model)
        now += 10_000
        complete(model)
        assertEquals("auto", records.single().getString("action"))
        assertEquals("Stored name", records.single().getString("sender_name"))
    }

    // ADR 0146 §Acceptance Criteria, app item 3.
    @Test fun liveItemNamesItsShowAndNotTheSelectedStation() = runBlocking {
        val records = mutableListOf<JSONObject>()
        val model = recordingModel(records)
        model.playingSource(PlayingShowSource(liveItemTitle = "Homegrown Hits"))
        boost(model, songPayload())
        assertEquals("Jeff Across The Street LIVE on Homegrown Hits", records.single().getString("episode"))
        assertFalse(records.single().toString().contains("home HLS"))
        model.playingSource(PlayingShowSource(stationName = "Test Radio"))
        boost(model, songPayload("second"))
        assertEquals("Jeff Across The Street on Test Radio", records.last().getString("episode"))
    }

    // ADR 0146 §Acceptance Criteria, app item 2.
    @Test fun newStreamRemovesTheKeptShowPayload() = runBlocking {
        val records = mutableListOf<JSONObject>()
        val model = recordingModel(records)
        model.playingSource(PlayingShowSource())
        model.payload(showPayload)
        boost(model, songPayload())
        assertEquals("Jeff Across The Street LIVE on Homegrown Hits", records.last().getString("episode"))
        model.sessionEnded()
        boost(model, songPayload("second"))
        assertEquals("Jeff Across The Street", records.last().getString("episode"))
        model.payload(showPayload)
        model.playingSource(PlayingShowSource(stationName = "Test Radio"))
        boost(model, songPayload("third"))
        assertEquals("Jeff Across The Street on Test Radio", records.last().getString("episode"))
    }

    // ADR 0146 §Acceptance Criteria, app item 4.
    @Test fun livePlayerLinesAndBoostRecordShareOneSongFeedRequest() = runBlocking {
        val records = mutableListOf<JSONObject>()
        val reads = mutableListOf<String>()
        val model = recordingModel(records) { url ->
            val guid = feedGuid(url)
            reads += guid
            playerLineFeed(guid, "Kurtisdrums", "Artist")
        }
        playStation(model)
        model.payload(songPayload())
        model.payload(songPayload("second"))
        val track = track("song").copy(title = "Jeff Across The Street")
        model.selectedTrack(track, false)
        val lines = model.playInfo.value.lines(track.title, track.artist)
        assertEquals(PlayerReleaseRoute("song-feed", track.title, MediumGroup.MUSIC), lines.release)
        val target = requireNotNull(model.manualTarget.value)
        model.sendManualBoost(target, 100, "", "")
        assertEquals("Kurtisdrums", records.single().getString("podcast"))
        assertEquals(listOf("song-feed"), reads)
        model.payload(showPayload)
        model.payload(valuePayload(""""title":"Named","blockGuid":"named","feedGuid":"named-feed","itemGuid":"i","podcastName":"Feed""""))
        assertEquals(listOf("song-feed", "show-feed", "named-feed"), reads)
    }

    private fun feedGuid(url: String) = url.substringAfter("/feeds/").substringBefore("?")

    // musicindex ADR 0149 R-PODSEARCH-5 item 5: the payload group selects the feed group of the title read.
    @Test fun songFeedTitleReadUsesTheGroupOfThePayload() = runBlocking {
        val reads = mutableListOf<String>()
        val model = recordingModel(mutableListOf()) { url -> reads += url.substringBefore("?"); feedAnswer() }
        model.payload(songPayload())
        model.payload(valuePayload(""""title":"Episode","blockGuid":"episode","feedGuid":"podcast-feed","itemGuid":"episode-item","group":"podcast""""))
        model.payload(valuePayload(""""title":"Other","blockGuid":"other","feedGuid":"other-feed","itemGuid":"other-item","group":"video""""))
        assertEquals(listOf("${defaultNode()}/v1/feeds/song-feed", "${defaultNode()}/podcast/v1/feeds/podcast-feed",
            "${defaultNode()}/v1/feeds/other-feed"), reads)
    }

    // musicindex ADR 0149 R-PODSEARCH-5 item 5: the group rule applies also to a dead block.
    @Test fun deadBlockPayloadWithGroupPodcastGivesThePodcastGroup() {
        val body = """{"title":"No V4V track playing","eventGuid":"event","blockGuid":"dead","group":"podcast",""" +
            """"value":{"destinations":[{"type":"lnaddress","address":"no-v4v-track@example.invalid","split":100}]}}"""
        val payload = requireNotNull(decodeLiveValue(body.toByteArray()))
        assertTrue(payload.isDeadBlock)
        assertEquals(MediumGroup.PODCAST, relayPayloadGroup(payload))
        assertEquals(MediumGroup.MUSIC, relayPayloadGroup(payload.copy(group = null)))
    }

    @Test fun manualTargetFollowsHeardPayloadAndValueEnd() {
        val model = model()
        assertNull(model.manualTarget.value)
        model.selectedTrack(track(), false)
        assertNull(model.manualTarget.value)
        model.selectedTrack(null, false)
        model.payload(payload(), 20.0, 100.0)
        assertNull(model.manualTarget.value)
        model.hearPayloads(20.0)
        model.selectedTrack(track(), false)
        assertEquals(ManualBoostTarget.Station(track()), model.manualTarget.value)
        val preview = model.manualPreview(model.manualTarget.value, 100)
        assertEquals(boostManualPreview(100, payload().destinations), preview)
        assertFalse(preview.shares.isEmpty())
        assertEquals(listOf(BoostOverrideTarget.Release("feed"), BoostOverrideTarget.Station("station")),
            model.manualOverrideTargets(requireNotNull(model.manualTarget.value)).map { it.first })
        assertTrue(model.manualPreview(null, 100).shares.isEmpty())
        val opened = org.rainbrook.rainbrook.ui.BoostSheetState(requireNotNull(model.manualTarget.value), "100", "")
        model.selectedTrack(track(), true)
        assertNull(model.manualTarget.value)
        assertEquals(ManualBoostTarget.Station(track()), opened.target)
    }

    @Test fun manualSendReservesCountsOverLimitAndUsesBoostActionAndDefaultAppName() = runBlocking {
        settings.isEnabled = false
        overrides.values = listOf(BoostOverride(BoostOverrideTarget.Station("station"), "Station", BoostOverrideChoice.Never))
        limits.daily = DailyLimit.Sats(1)
        val answer = CompletableDeferred<List<BoostPartResult>>()
        val parts = listOf(BoostPartResult(null, BoostPartKind.KEYSEND, 100_000,
            BoostPaymentResult.CONFIRMED, null, null, 1, BoostPaymentPath.KEYSEND))
        val history = FakeHistory()
        var calls = 0
        val model = AutoBoostModel(AudioClock { now }, settings, overrides, limits, store, {},
            scope = CoroutineScope(Dispatchers.Unconfined), walletText = { "wallet" }, history = history,
            now = { 123L }, pay = { payer, uri ->
                calls++
                assertEquals("wallet", uri)
                val effect = payer.start() as BoostPayerEffect.Pay
                val request = effect.payments.filterIsInstance<NwcRequest.PayKeysend>().first()
                val record = request.tlvRecords.first { it.tlvType == 7629169UL }
                val json = org.json.JSONObject(record.value.chunked(2).map { it.toInt(16).toByte() }.toByteArray().toString(Charsets.UTF_8))
                assertEquals("boost", json.getString("action"))
                assertEquals(boostDefaultAppName(), json.getString("app_name"))
                assertEquals("sheet message", json.getString("message"))
                answer.await()
            })
        playStation(model)
        model.payload(requireNotNull(decodeLiveValue(
            """{"title":"Song","eventGuid":"event","blockGuid":"block","value":{"destinations":[{"type":"node","address":"${"02" + "11".repeat(32)}","split":100}]}}""".toByteArray())))
        model.selectedTrack(track(), false)
        val sent = async(start = CoroutineStart.UNDISPATCHED) { model.sendManualBoost(model.manualTarget.value, 100, "sheet message", "") }
        assertEquals(100L, model.reservedSats)
        assertEquals(1, calls)
        answer.complete(parts)
        val outcome = sent.await()
        val entry = model.history.value.single()
        assertEquals(BoostText.Status(boostResultSummary(parts)), outcome.text)
        assertEquals(outcome.text, model.status.value)
        assertEquals(entry.id, outcome.entryId)
        assertEquals(entry.copy(dateSeconds = 123L, kind = BoostEntryKind.MANUAL, title = "Song", artist = "Artist",
            amountSats = 100, message = "sheet message", parts = parts), entry)
        assertEquals(listOf(entry), history.entries)
        assertEquals(history.entries, boostReadHistory(requireNotNull(boostWriteHistory(history.entries))).entries)
        assertEquals(boostSpentSats(boostResultSummary(parts)), limits.spent)
        assertEquals(0L, model.reservedSats)
    }

    @Test fun openSheetKeepsItsPayloadWhenNinePayloadsArrive() = runBlocking {
        var calls = 0
        val model = AutoBoostModel(AudioClock { now }, settings, overrides, limits, store, {},
            scope = CoroutineScope(Dispatchers.Unconfined), walletText = { "wallet" }, pay = { _, _ -> calls++; emptyList() })
        model.payload(payload())
        model.selectedTrack(track(), false)
        val target = requireNotNull(model.manualTarget.value)
        val sheet = org.rainbrook.rainbrook.ui.BoostSheetState(target, "100", "", payTarget = model.pinnedManualTarget(target))
        for (i in 1..9) model.payload(payload("block$i"))
        val skip = boostDecideManual(100, target, BoostPairing()) as BoostDecision.Skip
        val text = BoostText.Skip(skip.reason).takeIf { boostSkipText(skip.reason, "en") != null }
        assertEquals(ManualBoostOutcome(text, null),
            model.sendManualBoost(target, 100, "", ""))
        assertEquals(0, calls)
        sheet.send(model::sendManualBoost)
        assertEquals(1, calls)
        assertEquals(model.history.value.single().id, sheet.entryId)
        assertEquals(target, sheet.target)
        assertFalse(model.manualPreview(sheet.payTarget, 100).shares.isEmpty())
    }

    @Test fun manualSkipAndMissingWalletPayNothing() = runBlocking {
        var calls = 0
        val history = FakeHistory()
        val model = AutoBoostModel(AudioClock { now }, settings, overrides, limits, store, {},
            scope = CoroutineScope(Dispatchers.Unconfined), history = history, pay = { _, _ -> calls++; emptyList() })
        assertEquals(ManualBoostOutcome(null, null), model.sendManualBoost(null, 100, "", ""))
        model.payload(payload())
        model.selectedTrack(track(), false)
        assertEquals(ManualBoostOutcome(BoostText.NoWallet, null), model.sendManualBoost(model.manualTarget.value, 100, "", ""))
        assertEquals(BoostText.NoWallet, model.status.value)
        assertTrue(model.history.value.isEmpty())
        assertTrue(history.entries.isEmpty())
        assertEquals(0, calls)
        assertEquals(0L, limits.spent)
        assertEquals(0L, model.reservedSats)
    }

    private fun queueTrack(group: MediumGroup = MediumGroup.MUSIC) =
        QueueItem(group = group, id = "item", feedGuid = "F", trackGuid = "T", title = "Queue track", artist = "Queue artist", imageUrl = null,
            audioUrl = "https://example.org/audio.mp3", candidates = emptyList(), durationSeconds = 8.0, isExplicit = false, versions = emptyList())

    private fun play(item: QueueItem = queueTrack(), id: String = "play", seconds: Double = 4.0) =
        CurrentPlay(id, item.id, seconds, item.durationSeconds, false)

    private fun moment(play: CurrentPlay = play()) =
        PlayMoment(play.playId, play.itemId, play.playedSeconds, play.durationSeconds)

    private fun trackValue(playId: String, payable: Boolean = true, title: String = "Queue track",
        splits: String? = null): BoostTrackValue {
        val songs = splits?.let { ""","value_time_splits":$it""" }.orEmpty()
        val route = if (payable) {
            """{"route_type":"node","address":"${"02" + "11".repeat(32)}","recipient_name":"Artist","split":100}"""
        } else ""
        return requireNotNull(boostReadTrackValue(
            """{"data":{"title":"$title","feed_guid":"F","track_guid":"T","payment_routes":[$route]$songs}}""".toByteArray(),
            playId,
        ))
    }

    private fun feedAnswer(body: String = """{"data":{"title":"Release"}}""", status: Int = 200) =
        HttpResult(status, body.toByteArray())

    /** Starts a play with a payable value and the feed answer, and gives the manual target and the override rows. */
    private fun TestScope.playWithFeed(answer: HttpResult): Pair<ManualBoostTarget?, List<Pair<BoostOverrideTarget, String>>> {
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id)) }, fetchPlayFeed = { answer })
        model.startOnDemandPlay("play", queueTrack())
        model.currentPlay(play())
        testScheduler.runCurrent()
        val target = model.manualTarget.value
        val rows = model.manualOverrideTargets(target ?: ManualBoostTarget.OnDemand("", "", requireNotNull(trackValue("play").payload)))
        return target to rows
    }

    @Test fun payloadWithNoPayableDestinationGivesNoManualTarget() = runTest {
        // The lib placeholder title gives a payload with a destination that is not payable.
        val placeholder = "No V4V track playing"
        val unpayable = requireNotNull(trackValue("play", title = placeholder).payload)
        assertFalse(unpayable.isPayable)
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id, title = placeholder)) }, fetchPlayFeed = { feedAnswer() })
        model.startOnDemandPlay("play", queueTrack())
        model.currentPlay(play())
        testScheduler.runCurrent()
        assertNull(model.manualTarget.value)
        assertEquals(emptyList<Pair<BoostOverrideTarget, String>>(),
            model.manualOverrideTargets(ManualBoostTarget.OnDemand("Queue track", "Queue artist", unpayable)))
    }

    @Test fun feedAnswerGivesThePayloadOnlyWithStatus200AndADataObject() = runTest {
        val item = queueTrack()
        val payload = requireNotNull(trackValue("play").payload)
        val (target, rows) = playWithFeed(feedAnswer())
        assertEquals(ManualBoostTarget.OnDemand(item.title, item.artist.orEmpty(), payload), target)
        assertEquals(listOf(boostOnDemandTarget(item.feedGuid) to "Release"), rows)
        assertNull(playWithFeed(feedAnswer("""{"error":"none"}""")).first)
        assertNull(playWithFeed(feedAnswer(status = 404)).first)
    }

    /** Starts a queue play with the feed answer and gives the info menu inputs of the play. */
    private fun TestScope.playInfoWithFeed(answer: HttpResult): PlayInfo {
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id)) }, fetchPlayFeed = { answer })
        model.startOnDemandPlay("play", queueTrack())
        model.currentPlay(play())
        testScheduler.runCurrent()
        return model.playInfo.value
    }

    @Test fun infoMenuInputGivesTheFeedLinksOfA200AnswerAndNoneOfA404() = runTest {
        val body = """{"data":{"title":"Release","feed_url":"https://example.org/feed.xml",
            "source_links":[{"link_type":"website","url":"https://example.org/band","position":0}],
            "source_ids":[{"scheme":"nostr_npub","value":"npub1test","position":0}]}}"""
        val found = playInfoWithFeed(feedAnswer(body))
        assertEquals(TrackSong("F", "T", "Queue track", MediumGroup.MUSIC), found.song)
        assertEquals("F", found.feedGuid)
        assertEquals(emptyList<RelaySupportLink>(), found.supportLinks)
        val feed = requireNotNull(found.feed)
        assertEquals(Triple("https://example.org/band", "npub1test", "https://example.org/feed.xml"),
            Triple(feed.websiteUrl, feed.npub, feed.feedUrl))
        val menu = found.menu("Queue track", null, "en")
        assertTrue(menu.active)
        assertEquals(listOf("Song: Queue track", "Now playing: Queue track"), menu.groups.map { it.title })
        assertEquals(listOf("Listing on musicindex.org", "Website: example.org", "Nostr", "RSS feed", "Copy RSS URL"),
            menu.groups[1].entries.map { it.label })

        val missing = playInfoWithFeed(feedAnswer(status = 404))
        assertNull(missing.feed)
        assertEquals(listOf("Listing on musicindex.org"), missing.menu("Queue track", null, "en").groups[1].entries.map { it.label })
    }

    @Test fun playInfoGivesThePlayTheRelayTrackAndTheValueEndToTheSupportLinkCall() = runTest {
        val calls = mutableListOf<Triple<Boolean, RelayTrackDisplay?, Boolean>>()
        val links = listOf(RelaySupportLink("https://example.org/support", "Support", "Support"))
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store,
            {}, scope = this, readTrack = { _, id -> TrackRead(trackValue(id)) }, fetchPlayFeed = { feedAnswer() },
            supportLinks = { queuePlay, track, valueEnded -> calls += Triple(queuePlay, track, valueEnded); links })
        playStation(model)
        val track = track()
        model.selectedTrack(track, false)
        assertEquals(Triple(false, track, false), calls.last())
        assertEquals(links, model.playInfo.value.supportLinks)
        model.selectedTrack(track, true)
        assertEquals(Triple(false, track, true), calls.last())
        model.startOnDemandPlay("play", queueTrack())
        model.currentPlay(play())
        testScheduler.runCurrent()
        assertEquals(true, calls.last().first)
        assertEquals(links, model.playInfo.value.supportLinks)
    }

    @Test fun stationInfoGivesTheSongOfThePayloadAndTheLinksUntilTheValueEnds() {
        val model = model()
        model.selectedTrack(null, false)
        model.payload(payload(), 20.0, 100.0)
        model.hearPayloads(20.0)
        val link = RelaySupportLink("https://example.org/support", "Support", "Support")
        val track = track().copy(funding = listOf(link))
        model.selectedTrack(track, false)
        val playing = model.playInfo.value
        assertEquals(PlayInfo(TrackSong("feed", "item", "Song", MediumGroup.MUSIC), null, null, listOf(link),
            songFeed = PlayerSongFeed("feed", MediumGroup.MUSIC), isLiveStream = true, trackGuid = "item"), playing)
        assertEquals(listOf("Song: Song", "Support links"), playing.menu("Song", null, "en").groups.map { it.title })
        model.selectedTrack(track, true)
        assertEquals(emptyList<RelaySupportLink>(), model.playInfo.value.supportLinks)
    }

    @Test fun liveSongWithoutRecipientsHasPlayerLinesAndNoManualTarget() = runTest {
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            fetchPlayFeed = { playerLineFeed("feed", "Album", "Artist") })
        playStation(model)
        val song = requireNotNull(decodeLiveValue(
            """{"title":"Song","eventGuid":"event","blockGuid":"block","feedGuid":"feed","itemGuid":"item","value":{"destinations":[]}}""".toByteArray()))
        model.payload(song)
        val track = track()
        model.selectedTrack(track, false)
        testScheduler.runCurrent()

        val info = model.playInfo.value
        assertEquals(PlayerSongFeed("feed", MediumGroup.MUSIC), info.songFeed)
        assertEquals(PlayerReleaseRoute("feed", track.title, MediumGroup.MUSIC), info.lines(track.title, track.artist).release)
        assertNull(model.manualTarget.value)
    }

    /** Two songs can have the same title, so the title alone selects no payload (Rainbrook ADR 0047). */
    @Test fun livePayloadThatMatchesOnlyTheTitleGivesNoPlayerSongAndNoManualTarget() {
        val model = model()
        model.payload(payload())
        val track = track().copy(value = null)
        model.selectedTrack(track, false)

        assertNull(model.playInfo.value.song)
        assertNull(model.playInfo.value.songFeed)
        assertNull(model.manualTarget.value)
    }

    @Test fun liveItemInfoReadsTheFeedOfTheLiveRowGroupAsAQueuePlay() = runTest {
        val feedReads = mutableListOf<String>()
        val body = """{"data":{"title":"Live show","source_links":[{"link_type":"website","url":"https://example.org/show","position":0}]}}"""
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            fetchPlayFeed = { url -> feedReads += url; if ("L404" in url) feedAnswer(status = 404) else feedAnswer(body) })
        model.playingSource(PlayingShowSource(liveItemTitle = "Show", liveFeedGuid = "L", liveGroup = MediumGroup.PODCAST))
        testScheduler.runCurrent()
        val include = "?include=tracks%2Cremote_items%2Cpublisher%2Csource_links%2Csource_ids"
        assertEquals(listOf("${defaultNode()}/podcast/v1/feeds/L$include"), feedReads)
        val live = model.playInfo.value
        assertEquals("L", live.feedGuid)
        assertEquals(MediumGroup.PODCAST, live.group)
        assertEquals("https://example.org/show", live.feed?.websiteUrl)
        assertNull(live.song)
        model.playingSource(PlayingShowSource(liveItemTitle = "Show", liveFeedGuid = "L", liveGroup = MediumGroup.PODCAST))
        testScheduler.runCurrent()
        assertEquals(1, feedReads.size)
        model.playingSource(PlayingShowSource(liveFeedGuid = "L404", liveGroup = MediumGroup.MUSIC))
        testScheduler.runCurrent()
        assertEquals(PlayInfo(null, "L404", null, emptyList(), isLiveStream = true), model.playInfo.value)
        model.playingSource(PlayingShowSource(stationName = "Test Radio"))
        assertEquals(PlayInfo.NONE.copy(isLiveStream = true), model.playInfo.value)
    }

    @Test fun livePlayerLinesUseTheCurrentSongFeedAfterA200Answer() = runTest {
        val requests = mutableListOf<String>()
        val first = CompletableDeferred<HttpResult>()
        val next = CompletableDeferred<HttpResult>()
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            fetchPlayFeed = { url ->
                requests += url
                when {
                    "/feeds/feed?" in url -> first.await()
                    "/feeds/next?" in url -> next.await()
                    else -> feedAnswer(status = 404)
                }
            })
        playStation(model)
        fun select(payload: RelayValuePayload, track: RelayTrackDisplay, time: Double) {
            model.payload(payload, time, 100.0)
            model.hearPayloads(time)
            model.selectedTrack(track, false)
            testScheduler.runCurrent()
        }
        val noRoutes = PlayerLines(null, false, null, false)
        select(payload(), track(), 20.0)
        assertEquals(noRoutes, model.playInfo.value.lines("Song", "Artist"))
        select(payload(), track(), 21.0)
        assertEquals(1, requests.size)
        val nextPayload = payload("next").copy(feedGuid = "next")
        val nextTrack = track("next").copy(title = "Next song")
        select(nextPayload, nextTrack, 22.0)
        first.complete(playerLineFeed("feed", "Album", "Artist"))
        testScheduler.runCurrent()
        assertEquals(noRoutes, model.playInfo.value.lines("Next song", "Artist"))
        next.complete(playerLineFeed("next", "Next album", "Artist"))
        testScheduler.runCurrent()
        val artist = SearchListRowTarget.ArtistName("artist", "Artist")
        val title = SearchListRowTarget.Track("next", "item", "Next song")
        assertEquals(PlayerLines(artist, true, PlayerReleaseRoute("next", "Next song", MediumGroup.MUSIC), true, title, true),
            model.playInfo.value.lines("Next song", "Artist"))
        select(nextPayload, nextTrack, 23.0)
        assertEquals(2, requests.size)
        val missing = payload("missing").copy(feedGuid = "missing")
        select(missing, track("missing"), 24.0)
        assertEquals(noRoutes, model.playInfo.value.lines("Song", "Artist"))
        select(missing, track("missing"), 25.0)
        assertEquals(4, requests.size)
    }

    @Test fun queuePlayerLinesHaveTheReleaseBeforeTheReadAndTheArtistAfterIt() = runTest {
        val answer = CompletableDeferred<HttpResult>()
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id)) }, fetchPlayFeed = { answer.await() })
        val item = queueTrack()
        // The service uses this sequence.
        model.currentPlay(play(item))
        model.startOnDemandPlay("play", item)
        fun lines() = model.playInfo.value.lines(item.title, item.artist)
        val route = PlayerReleaseRoute(item.feedGuid, item.title, item.group)
        val title = SearchListRowTarget.Track(item.feedGuid, item.trackGuid, item.title)
        assertEquals(PlayerLines(null, false, route, false, title), lines())
        assertNull(model.playInfo.value.albumText("Stream album"))
        answer.complete(playerLineFeed(item.feedGuid, "Queue album", "Queue artist"))
        testScheduler.runCurrent()
        assertEquals(PlayerLines(SearchListRowTarget.ArtistName("queue artist", "Queue artist"), false, route, false, title), lines())
        assertEquals("Queue album", model.playInfo.value.albumText("Stream album"))
    }

    @Test fun anEpisodeLinksToItsEpisodeAndShowPages() = runTest {
        val item = queueTrack(MediumGroup.PODCAST)
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id)) },
            fetchPlayFeed = { playerLineFeed(item.feedGuid, "Show", "Host") })
        model.currentPlay(play(item))
        model.startOnDemandPlay("play", item)
        testScheduler.runCurrent()

        val info = model.playInfo.value
        val betweenSongs = info.lines(item.title, item.artist, showingEpisodeSong = false)
        assertEquals(SearchListRowTarget.Episode(item.feedGuid, item.trackGuid, item.title), betweenSongs.title)
        assertEquals(SearchListRowTarget.Show(item.feedGuid, "Show"), betweenSongs.artist)
        assertEquals("Show", betweenSongs.showTitle)
        assertEquals(PlayerReleaseRoute(item.feedGuid, "Show", MediumGroup.PODCAST), betweenSongs.release)
        assertEquals(betweenSongs.copy(title = null, artist = null),
            info.lines(item.title, "Song artist", showingEpisodeSong = true))
    }

    @Test fun aPrivateTrackHasNoTitleRoute() = runTest {
        val item = queueTrack().copy(feedGuid = "private:feed")
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id)) })
        model.currentPlay(play(item))
        model.startOnDemandPlay("play", item)
        assertEquals(item.trackGuid, model.playInfo.value.trackGuid)
        assertNull(model.playInfo.value.lines(item.title, item.artist).title)
    }

    private fun playerLineFeed(guid: String, title: String, artist: String) =
        feedAnswer("""{"data":{"feed_guid":"$guid","title":"$title","release_artist":"$artist"}}""")

    @Test fun theAlbumTextUsesOnlyTheAlbumOfTheCurrentSource() {
        val song = PlayerSongFeed("album", MediumGroup.MUSIC)
        val answer = PlayFeed("Album", null, null, null, song.feedGuid)
        val queue = PlayInfo.NONE.copy(songFeed = song, songFeedAnswer = answer)
        val live = queue.copy(isLiveStream = true)
        assertEquals("Stream album", live.albumText("Stream album"))
        assertNull(live.albumText(null))
        assertNull(live.albumText(""))
        assertNull(live.albumText("   "))
        assertEquals("Album", queue.albumText("Stream album"))
        assertNull(queue.copy(songFeedAnswer = null).albumText(null))
        assertNull(queue.copy(songFeedAnswer = answer.copy(feedGuid = "other")).albumText(null))
        assertNull(queue.copy(songFeedAnswer = answer.copy(title = "")).albumText(null))
        assertNull(queue.copy(songFeed = song.copy(group = MediumGroup.PODCAST)).albumText("Episode album"))
        assertNull(queue.copy(songFeed = song.copy(feedGuid = "private:1"),
            songFeedAnswer = answer.copy(feedGuid = "private:1")).albumText("Private album"))
    }

    @Test fun libraryStateControlUsesTheSongOfTheMenu() = runTest {
        assertEquals(null, PlayInfo.NONE.libraryItem)
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id)) }, fetchPlayFeed = { feedAnswer() })
        model.startOnDemandPlay("play", queueTrack(MediumGroup.PODCAST))
        model.currentPlay(play())
        testScheduler.runCurrent()
        val playing = model.playInfo.value
        assertEquals(LibraryItem.Track("F", "T", MediumGroup.PODCAST), playing.libraryItem)
        assertEquals(playing.song?.itemGuid, playing.libraryItem?.trackGuid)
        val station = model()
        station.selectedTrack(null, false)
        station.payload(payload(), 20.0, 100.0)
        station.hearPayloads(20.0)
        station.selectedTrack(track(), false)
        assertEquals(LibraryItem.Track("feed", "item", MediumGroup.MUSIC), station.playInfo.value.libraryItem)
    }

    @Test fun infoMenuStationGroupComesLastAndNoPlayGivesNoInfo() = runTest {
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this)
        assertEquals(PlayInfo.NONE, model.playInfo.value)
        val station = InfoMenuStation("Test Radio", StationKind.Typed, "https://example.org/stream")
        val menu = playInfoWithFeed(feedAnswer()).menu("Queue track", station, "en")
        assertEquals(listOf("Song: Queue track", "Now playing: Queue track", "Station: Test Radio"), menu.groups.map { it.title })
        assertEquals(listOf("Copy Stream URL", "Edit Station"), menu.groups[2].entries.map { it.label })
    }

    @Test fun queueValueAndFeedReadsUseTheLibUrlsOfTheItemGroup() = runTest {
        val valueReads = mutableListOf<Pair<String, String>>()
        val feedReads = mutableListOf<String>()
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { url, id -> valueReads += url to id; TrackRead(trackValue(id)) },
            fetchPlayFeed = { url -> feedReads += url; feedAnswer() })
        model.startOnDemandPlay("podcast", queueTrack(MediumGroup.PODCAST))
        model.startOnDemandPlay("music", queueTrack())
        model.startOnDemandPlay("music", queueTrack())
        testScheduler.runCurrent()
        assertEquals(listOf(
            "${defaultNode()}/podcast/v1/feeds/F/tracks/T?include=payment_routes%2Cvalue_time_splits%2Clocal_value_time_splits%2Csource_enclosures" to "podcast",
            "${defaultNode()}/v1/feeds/F/tracks/T?include=payment_routes%2Csource_enclosures" to "music",
        ), valueReads)
        val include = "?include=tracks%2Cremote_items%2Cpublisher%2Csource_links%2Csource_ids"
        assertEquals(listOf(
            "${defaultNode()}/podcast/v1/feeds/F$include",
            "${defaultNode()}/v1/feeds/F$include",
        ), feedReads)
    }

    @Test fun privateQueueTrackUsesLibraryValueWithoutARequest() = runTest {
        val bytes = File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes()
        val track = LibraryModel().use { library ->
            library.update(LibraryEvent.Load(bytes, null))
            library.view("en").allTracks.single()
        }
        val item = queueTrack(track.group).copy(feedGuid = track.feedGuid, trackGuid = track.trackGuid)
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, _ -> error("Unexpected value request.") },
            fetchPlayFeed = { error("Unexpected feed request.") },
            libraryTrack = { feedGuid, trackGuid -> track.takeIf { it.feedGuid == feedGuid && it.trackGuid == trackGuid } })
        model.startOnDemandPlay("play", item)
        model.currentPlay(play(item))
        val expected = requireNotNull(privateValuePayload(track, "play"))
        assertEquals(ManualBoostTarget.OnDemand(item.title, item.artist.orEmpty(), expected), model.manualTarget.value)
        assertEquals(listOf(boostOnDemandTarget(item.feedGuid) to track.releaseTitle),
            model.manualOverrideTargets(requireNotNull(model.manualTarget.value)))
    }

    @Test fun missingFeedTitleDiscardsTheTrackPayload() = runTest {
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id)) }, fetchPlayFeed = { null })
        model.startOnDemandPlay("play", queueTrack())
        model.currentPlay(play())
        testScheduler.runCurrent()
        assertNull(model.manualTarget.value)
        model.currentPlay(null)
        model.onDemandMoment(moment(play(seconds = 8.0)))
        testScheduler.runCurrent()
        assertEquals(BoostDecision.Skip(BoostSkipReason.NoPayload), model.newestDecision)
        assertNull(model.status.value)
        assertNull(model.autoBoostLine.value)
        assertTrue(model.history.value.isEmpty())
    }

    @Test fun queueMomentWaitsForValueAndPaysTheOverrideOnce() = runTest {
        val value = CompletableDeferred<BoostTrackValue>()
        val history = FakeHistory()
        val part = retryableHistoryPart().copy(msat = 321_000, result = BoostPaymentResult.CONFIRMED,
            failure = null, retry = null)
        var calls = 0
        overrides.write(listOf(BoostOverride(boostOnDemandTarget("F"), "Release", BoostOverrideChoice.Amount(321))))
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, _ -> TrackRead(value.await()) }, fetchPlayFeed = { feedAnswer() },
            history = history, walletText = { "wallet" }, pay = { payer, _ ->
                calls++
                val effect = payer.start() as BoostPayerEffect.Pay
                assertEquals(321_000UL, effect.payments.filterIsInstance<NwcRequest.PayKeysend>().single().amountMsat)
                listOf(part)
            })
        val item = queueTrack()
        val moment = moment(play(item, seconds = 8.0))
        model.startOnDemandPlay("play", item)
        model.sessionEnded()
        model.onDemandMoment(moment)
        model.onDemandMoment(moment)
        testScheduler.runCurrent()
        assertEquals(0, calls)
        value.complete(trackValue("play"))
        testScheduler.runCurrent()
        model.onDemandMoment(moment)
        testScheduler.runCurrent()
        assertEquals(1, calls)
        assertEquals(321L, limits.spent)
        val entry = history.entries.single()
        assertEquals(entry.copy(kind = BoostEntryKind.AUTO, title = item.title, artist = item.artist,
            amountSats = 321, parts = listOf(part)), entry)
        val result = boostResultSummary(listOf(part))
        assertEquals(BoostText.After(item.title, 321, listOf("Artist"), result), model.autoBoostLine.value)
        assertEquals(autoBoostLineAfter(item.title, 321, listOf("Artist"), result, "en"),
            model.autoBoostLine.value?.text("en"))
        model.currentPlay(play(id = "next"))
        assertNull(model.autoBoostLine.value)
    }

    /** Rainbrook ADR 0047 §Where auto-boost applies and §Overrides item 3: the setting comes before the override. */
    @Test fun anEpisodeWithoutSongsPaysOnlyWhenTheSettingPermitsIt() = runTest {
        overrides.write(listOf(BoostOverride(boostOnDemandTarget("F"), "Release", BoostOverrideChoice.Amount(321))))
        var calls = 0
        fun end(group: MediumGroup, id: String, splits: String? = "[]"): AutoBoostModel {
            val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
                readTrack = { _, play -> TrackRead(trackValue(play, splits = splits)) }, fetchPlayFeed = { feedAnswer() },
                walletText = { "wallet" }, pay = { _, _ -> calls++; emptyList() })
            val item = queueTrack(group)
            model.startOnDemandPlay(id, item)
            model.currentPlay(play(item, id))
            model.onDemandMoment(moment(play(item, id, seconds = 8.0)))
            testScheduler.runCurrent()
            return model
        }
        assertFalse(settings.episodesWithoutSongs)
        val skipped = end(MediumGroup.PODCAST, "off")
        assertEquals(BoostDecision.Skip(BoostSkipReason.OutOfScope), skipped.newestDecision)
        assertEquals(0, calls)
        end(MediumGroup.MUSIC, "music")
        assertEquals(1, calls)
        settings.oncePerSongEachDay = false
        settings.episodesWithoutSongs = true
        end(MediumGroup.PODCAST, "on")
        assertEquals(2, calls)
        val song = """[{"start_time":1,"duration":2,"remote_feed_guid":"R","remote_item_guid":"I"}]"""
        assertNull(end(MediumGroup.PODCAST, "songs", song).newestDecision)
        assertEquals(BoostDecision.Skip(BoostSkipReason.OutOfScope),
            end(MediumGroup.PODCAST, "unknown", null).newestDecision)
        assertEquals(2, calls)
    }

    @Test fun episodeVisitsPayWithTheirOwnBlocksAndTheEpisodeEndAddsNoResult() = runTest {
        val model = episodeModel()
        val item = queueTrack(MediumGroup.PODCAST)
        val play = play(item)
        model.startOnDemandPlay(play.playId, item)
        model.currentPlay(play)
        testScheduler.runCurrent()
        val blocks = mutableListOf<String>()
        repeat(2) { split ->
            model.onSongMoment(play.playId, split.toUInt(), PlayMoment("visit-$split", item.id, 10.0, 10.0))
            blocks += (model.newestDecision as BoostDecision.Pay).payload.blockGuid
            testScheduler.runCurrent()
        }
        assertEquals(2, blocks.distinct().size)
        assertEquals(setOf("First", "Second"), model.history.value.map { it.title }.toSet())
        assertTrue(model.history.value.all { it.artist == "Band" })
        val line = model.autoBoostLine.value
        val status = model.status.value
        model.onDemandMoment(moment(play))
        testScheduler.runCurrent()
        assertEquals(line, model.autoBoostLine.value)
        assertEquals(status, model.status.value)
        assertEquals(2, model.history.value.size)
    }

    @Test fun aLateEpisodeValueSuppressesTheEpisodeEndDecision() = runTest {
        val model = episodeModel()
        model.startOnDemandPlay("play", queueTrack(MediumGroup.PODCAST))
        model.onDemandMoment(moment())
        testScheduler.runCurrent()
        assertNull(model.newestDecision)
        assertNull(model.status.value)
        assertNull(model.autoBoostLine.value)
    }

    @Test fun episodeHeartUsesTheVisitCountAndKeepsTheMarkForTheNextVisit() = runTest {
        val model = episodeModel(wallet = null)
        val play = play(queueTrack(MediumGroup.PODCAST))
        model.startOnDemandPlay(play.playId, queueTrack(MediumGroup.PODCAST))
        val first = CurrentSong(0u, "first", 3.0, 10.0)
        model.currentPlay(play, first)
        testScheduler.runCurrent()
        assertEquals(3.0, model.heart.value.playedSeconds, 0.0)
        assertEquals(true, model.heart.value.hasValue)
        model.onSongMoment(play.playId, 0u, PlayMoment(first.playId, play.itemId, 10.0, 10.0))
        testScheduler.runCurrent()
        assertTrue(model.mark.value)
        model.currentPlay(play, CurrentSong(1u, "second", 0.0, 10.0))
        assertTrue(model.mark.value)
        model.currentPlay(play, null)
        assertTrue(model.mark.value)
        model.currentPlay(play, CurrentSong(0u, "third", 0.0, 10.0))
        assertFalse(model.mark.value)
        model.onDemandMoment(moment(play))
        testScheduler.runCurrent()
    }

    @Test fun aVisitFromThePreviousDayDoesNotPay() = runTest {
        var day = "2026-12-12"
        lateinit var modelVisit: () -> Unit
        val model = episodeModel(episodeLimits = object : SpendingLimitStorage by limits {
            override fun today() = day
        })
        val item = queueTrack(MediumGroup.PODCAST)
        model.startOnDemandPlay("play", item, onSongs = { _ ->
            modelVisit()
        })
        modelVisit = {
            model.onSongMoment("play", 0u, PlayMoment("visit", item.id, 10.0, 10.0))
            day = "2026-12-13"
        }
        testScheduler.runCurrent()
        model.onDemandMoment(moment())
        testScheduler.runCurrent()
        assertNull(model.newestDecision)
        assertTrue(model.history.value.isEmpty())
    }

    @Test fun episodeSheetKeepsItsPositionAndUsesTheEpisodeShow() = runTest {
        val records = mutableListOf<JSONObject>()
        for (show in listOf(""" "Homegrown Hits" """, "null")) {
            var attempts = 0
            val model = episodeModel(show = show, batch = {
                if (++attempts == 1) HttpResult(500, ByteArray(0)) else episodeBatch()
            }, records = records)
            playStation(model)
            model.payload(showPayload)
            val item = queueTrack(MediumGroup.PODCAST)
            model.startOnDemandPlay("play", item)
            model.currentPlay(play(item))
            model.onDemandPosition("play", 12.0)
            testScheduler.runCurrent()
            assertTrue(model.canOpenManual.value)
            val sheet = requireNotNull(model.openEpisodeBoost())
            assertNull(sheet.state.value.target)
            assertTrue(sheet.state.value.loading)
            model.onDemandPosition("play", 32.0)
            testScheduler.runCurrent()
            val target = sheet.state.value.target as ManualBoostTarget.OnDemand
            assertEquals("First", target.title)
            assertEquals(boostManualPreview(100, target.payload.destinations, target.payload.episodePart),
                model.manualPreview(target, 100))
            model.currentPlay(null)
            model.onDemandMoment(moment(play(item)))
            testScheduler.runCurrent()
            assertEquals(target, sheet.state.value.target)
            model.sendManualBoost(target, 100, "", "", sheet.state.value.record)
            sheet.close()
        }
        assertEquals(listOf("First on Homegrown Hits", "First"), records.map { it.getString("episode") })
    }

    private fun TestScope.episodeModel(
        show: String = """ "Homegrown Hits" """,
        wallet: String? = "wallet",
        batch: () -> HttpResult = { episodeBatch() },
        records: MutableList<JSONObject> = mutableListOf(),
        episodeLimits: SpendingLimitStorage = limits,
        fetch: suspend (String) -> HttpResult? = { feedAnswer() },
    ) = AutoBoostModel(AudioClock(), settings, overrides, episodeLimits, store, {}, scope = this,
        indexBase = { "https://node.example" },
        readTrack = { _, id -> TrackRead(episodeValue(id, show)) }, fetchPlayFeed = fetch,
        episodeIo = StandardTestDispatcher(testScheduler),
        episodeHttp = { _, _, _ -> batch() },
        nodeOptions = episodeNodeOptions(),
        walletText = { wallet }, pay = { payer, _ ->
            val effect = payer.start() as BoostPayerEffect.Pay
            val request = effect.payments.filterIsInstance<NwcRequest.PayKeysend>().first()
            val record = request.tlvRecords.first { it.tlvType == 7629169UL }
            records += JSONObject(record.value.chunked(2).map { it.toInt(16).toByte() }.toByteArray().toString(Charsets.UTF_8))
            emptyList()
        })

    private fun TestScope.episodeNodeOptions(): NodeOptionsOwner {
        val base = "https://node.example"
        val dispatcher = StandardTestDispatcher(testScheduler)
        return NodeOptionsOwner(base, MutableStateFlow(base), backgroundScope) { index ->
            NodeOptionsModel(index, { _, _, _ -> episodeOptions() }, { testScheduler.currentTime },
                backgroundScope, dispatcher, dispatcher, MutableStateFlow("en"))
        }.also { it.resume() }
    }

    private fun feedWithUrl(url: String) = feedAnswer("""{"data":{"title":"Release","feed_url":"$url"}}""")

    /** An episode play with the two feed reads: the feed of the show is "F" and the feed of each song is "album". */
    private fun TestScope.episodePlay(
        records: MutableList<JSONObject>,
        show: String = """ "Homegrown Hits" """,
        batch: () -> HttpResult = { episodeBatch() },
        songRead: suspend () -> HttpResult? = { feedWithUrl("https://example.org/album.xml") },
    ): Pair<AutoBoostModel, CurrentPlay> {
        val model = episodeModel(show = show, batch = batch, records = records, fetch = { url ->
            if (feedGuid(url) == "album") songRead() else feedWithUrl("https://example.org/show.xml")
        })
        val item = queueTrack(MediumGroup.PODCAST)
        model.startOnDemandPlay("play", item)
        model.currentPlay(play(item))
        return model to play(item)
    }

    /** The end of the play stops its song reads, so that the test can end. */
    private fun TestScope.endPlay(model: AutoBoostModel, play: CurrentPlay) {
        model.onDemandMoment(moment(play))
        model.currentPlay(null)
        testScheduler.runCurrent()
    }

    @Test fun manualAndAutoBoostOfATrackHaveTheVersionTheFeedUrlAndThePosition() = runTest {
        val records = mutableListOf<JSONObject>()
        val value = CompletableDeferred<Unit>()
        var waits = false
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> if (waits) value.await(); TrackRead(trackValue(id)) },
            fetchPlayFeed = { feedWithUrl("https://example.org/feed.xml") }, walletText = { "wallet" },
            pay = { payer, _ -> records += JSONObject(recordText(payer)); emptyList() })
        val item = queueTrack()
        model.startOnDemandPlay("manual", item, position = 3.0)
        model.currentPlay(play(item, "manual"))
        testScheduler.runCurrent()
        model.onDemandPosition("manual", 42.9)
        openedSheet(model).let { sheet ->
            model.onDemandPosition("manual", 60.0)
            sheet.send(model)
        }
        waits = true
        model.startOnDemandPlay("auto", item)
        model.onDemandPosition("auto", 7.5)
        model.onDemandMoment(moment(play(item, "auto", seconds = 8.0)))
        testScheduler.runCurrent()
        // The auto-boost keeps the position of the boost moment during the wait for the value read.
        model.onDemandPosition("auto", 99.0)
        value.complete(Unit)
        testScheduler.runCurrent()
        assertEquals(listOf("boost", "auto"), records.map { it.getString("action") })
        assertEquals(listOf(42L, 7L), records.map { it.getLong("ts") })
        records.forEach {
            assertEquals("https://example.org/feed.xml", it.getString("url"))
            assertEquals(requireNotNull(BuildValues.current.version), it.getString("app_version"))
        }
    }

    private class OpenedSheet(val target: ManualBoostTarget, val record: OnDemandBoostRecord?) {
        suspend fun send(model: AutoBoostModel) = model.sendManualBoost(target, 100, "", "", record)
    }

    /** The target and the record inputs that a boost sheet keeps from its opening. */
    private fun openedSheet(model: AutoBoostModel, mediaId: String? = null, position: Double? = null): OpenedSheet {
        val target = requireNotNull(model.manualTarget.value)
        return OpenedSheet(model.pinnedManualTarget(target), model.onDemandRecord(target, mediaId, position))
    }

    // Rainbrook ADR 0047 §The payment: a manual boost has the position when the boost sheet opened.
    @Test fun anOpenTrackSheetKeepsItsRecordAfterTheTrackEnds() = runTest {
        val records = mutableListOf<JSONObject>()
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id)) }, fetchPlayFeed = { feedAnswer() },
            walletText = { "wallet" }, pay = { payer, _ -> records += JSONObject(recordText(payer)); emptyList() })
        val item = queueTrack()
        model.startOnDemandPlay("play", item, position = 12.0)
        model.currentPlay(play(item))
        testScheduler.runCurrent()
        val sheet = openedSheet(model)
        // The player position is newer than the last tick, but only for the item of the play.
        val playerSheet = openedSheet(model, "queue:item", 13.5)
        val otherItemSheet = openedSheet(model, "queue:other", 50.0)
        model.onDemandMoment(moment())
        model.startOnDemandPlay("next", item.copy(trackGuid = "other"), position = 20.0)
        model.currentPlay(play(item, "next"))
        testScheduler.runCurrent()
        sheet.send(model)
        playerSheet.send(model)
        otherItemSheet.send(model)
        model.currentPlay(null)
        model.playingSource(PlayingShowSource(stationId = "station", stationName = "Test Radio"))
        sheet.send(model)
        val manual = records.filter { it.getString("action") == "boost" }
        assertEquals(listOf(12L, 13L, 12L, 12L), manual.map { it.optLong("ts", -1) })
        assertEquals(List(4) { "Release" }, manual.map { it.optString("podcast") })
    }

    @Test fun aBoostOfAStationAndOfALiveItemHasNoPosition() = runTest {
        val records = mutableListOf<JSONObject>()
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store, {},
            scope = this, walletText = { "wallet" }, fetchPlayFeed = { url ->
                feedWithUrl("https://example.org/${feedGuid(url)}.xml")
            }, pay = { payer, _ -> records += JSONObject(recordText(payer)); emptyList() })
        // With no station name, the record has no show. Then the crate keeps each position that the app gives.
        model.playingSource(PlayingShowSource(stationId = "station", stationName = ""))
        model.payload(songPayload())
        testScheduler.runCurrent()
        boost(model, songPayload())
        model.payload(valuePayload(""""title":"Auto","blockGuid":"block","feedGuid":"auto-feed","itemGuid":"i""""))
        testScheduler.runCurrent()
        start(model)
        now += 10_000
        complete(model)
        testScheduler.runCurrent()
        // No payload of the live feed arrives, so only the feed read of the live item gives its URL.
        model.playingSource(PlayingShowSource(liveItemTitle = "Show", liveFeedGuid = "live-feed", liveGroup = MediumGroup.MUSIC))
        testScheduler.runCurrent()
        boost(model, valuePayload(""""title":"Live","blockGuid":"live","feedGuid":"live-feed","itemGuid":"i""""))
        assertEquals(listOf("boost", "auto", "boost"), records.map { it.getString("action") })
        assertEquals(listOf("https://example.org/song-feed.xml", "https://example.org/auto-feed.xml",
            "https://example.org/live-feed.xml"), records.map { it.getString("url") })
        assertFalse(records.any { it.has("ts") })
    }

    @Test fun aBoostOfASongInAnEpisodeHasTheFeedUrlOfTheSong() = runTest {
        settings.oncePerSongEachDay = false
        // With no episode title, the record has no show. Then only the app removes the position of the episode.
        for (show in listOf(""" "Homegrown Hits" """, "null")) {
            val records = mutableListOf<JSONObject>()
            val (model, play) = episodePlay(records, show)
            model.onDemandPosition("play", 12.0)
            model.currentPlay(play, CurrentSong(0u, "first", 2.0, 10.0))
            testScheduler.runCurrent()
            val sheet = requireNotNull(model.openEpisodeBoost())
            testScheduler.runCurrent()
            model.sendManualBoost(sheet.state.value.target, 100, "", "", sheet.state.value.record)
            sheet.close()
            model.onSongMoment("play", 0u, PlayMoment("first", play.itemId, 10.0, 10.0))
            testScheduler.runCurrent()
            assertEquals(listOf("boost", "auto"), records.map { it.getString("action") })
            records.forEach {
                assertEquals("https://example.org/album.xml", it.getString("url"))
                assertFalse("A song in an episode has no position: $it", it.has("ts"))
            }
            endPlay(model, play)
        }
    }

    @Test fun aSongBoostOccursWithNoUrlWhenTheFeedReadFailsOrDoesNotEnd() = runTest {
        settings.oncePerSongEachDay = false
        val never = CompletableDeferred<HttpResult?>()
        for (read in listOf<suspend () -> HttpResult?>({ feedAnswer(status = 500) }, { never.await() })) {
            val records = mutableListOf<JSONObject>()
            val (model, play) = episodePlay(records, songRead = read)
            model.currentPlay(play, CurrentSong(0u, "first", 2.0, 10.0))
            testScheduler.runCurrent()
            model.onSongMoment("play", 0u, PlayMoment("first", play.itemId, 10.0, 10.0))
            testScheduler.runCurrent()
            assertEquals("First", records.single().getString("episode").substringBefore(" on "))
            assertFalse(records.single().has("url"))
            endPlay(model, play)
        }
        never.complete(null)
    }

    @Test fun aBoostOfAnUnknownSongHasTheShowUrlAndThePositionOfTheSheet() = runTest {
        val records = mutableListOf<JSONObject>()
        val (model, play) = episodePlay(records, batch = { episodeBatch(secondKnown = false) })
        model.onDemandPosition("play", 32.5)
        model.currentPlay(play, CurrentSong(1u, "second", 2.0, 10.0))
        testScheduler.runCurrent()
        val sheet = requireNotNull(model.openEpisodeBoost())
        testScheduler.runCurrent()
        assertNotNull(sheet.note("en"))
        model.onDemandPosition("play", 36.0)
        model.sendManualBoost(sheet.state.value.target, 100, "", "", sheet.state.value.record)
        assertEquals("https://example.org/show.xml", records.single().getString("url"))
        assertEquals(32L, records.single().getLong("ts"))
        sheet.close()
        endPlay(model, play)
    }

    // musicindex ADR 0124 R-PRIVATE-3 item 2.
    @Test fun aBoostOfAPrivateTrackHasNoUrlAndNoPrivateFeedKey() = runTest {
        val bytes = File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes()
        val stored = LibraryModel().use { library ->
            library.update(LibraryEvent.Load(bytes, null))
            library.view("en").allTracks.single()
        }
        // A private feed can copy the GUID of the public feed of the same show.
        val track = stored.copy(medium = "music", podcastGuid = "song-feed")
        val records = mutableListOf<String>()
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            fetchPlayFeed = { feedWithUrl("https://example.org/public.xml") }, libraryTrack = { _, _ -> track },
            walletText = { "wallet" }, pay = { payer, _ -> records += recordText(payer); emptyList() })
        model.payload(songPayload())
        testScheduler.runCurrent()
        boost(model, songPayload())
        assertEquals("https://example.org/public.xml", JSONObject(records.removeAt(0)).getString("url"))
        val item = queueTrack(track.group).copy(feedGuid = track.feedGuid, trackGuid = track.trackGuid)
        model.startOnDemandPlay("play", item, position = 5.0)
        model.currentPlay(play(item))
        openedSheet(model).send(model)
        model.onDemandMoment(moment(play(item, seconds = 8.0)))
        testScheduler.runCurrent()
        assertEquals(listOf("boost", "auto"), records.map { JSONObject(it).getString("action") })
        assertEquals(listOf(5L, 5L), records.map { JSONObject(it).getLong("ts") })
        assertTrue(track.feedGuid.startsWith("private:"))
        records.forEach {
            assertFalse("A private boost has no URL: $it", JSONObject(it).has("url"))
            assertFalse("The record has a private key: $it", it.contains("private"))
        }
    }

    @Test fun aPrivateKeyGivesNoFeed() = runTest {
        val feeds = BoostFeeds({ _, _ -> null }, this)
        val answer = PlayFeed("Show", null, null, "https://example.org/secret.xml")
        feeds.keep("private:1", answer)
        feeds.keep("public", answer)
        assertNull(feeds.feed("private:1"))
        assertEquals(BoostFeed("public", "https://example.org/secret.xml"), feeds.feed("public"))
    }

    @Test fun aDifferentIndexReadsTheFeedOfALiveSongAgain() = runTest {
        var index = "first"
        val answers = mutableListOf<CompletableDeferred<PlayFeed?>>()
        var changes = 0
        val feeds = BoostFeeds({ _, _ -> CompletableDeferred<PlayFeed?>().also(answers::add).await() }, this,
            { index }) { changes++ }
        val answer = PlayFeed("Album", null, null, null, "feed")
        feeds.payload(payload())
        testScheduler.runCurrent()
        index = "second"
        feeds.payload(payload())
        testScheduler.runCurrent()
        assertEquals(2, answers.size)
        answers[0].complete(answer)
        testScheduler.runCurrent()
        assertNull("The answer of the first index is not correct for the second index.", feeds.answer("feed"))
        assertEquals(0, changes)
        answers[1].complete(answer)
        testScheduler.runCurrent()
        assertEquals(answer, feeds.answer("feed"))
        assertEquals(1, changes)
        index = "third"
        assertNull(feeds.answer("feed"))
    }

    @Test fun aFailedSongFeedReadGivesOneRequestInOneVisit() = runTest {
        var requests = 0
        val (model, play) = episodePlay(mutableListOf(), songRead = { requests++; null })
        val first = CurrentSong(0u, "first", 0.0, 10.0)
        model.currentPlay(play, first)
        testScheduler.runCurrent()
        assertEquals(1, requests)
        repeat(20) { step ->
            model.onDemandPosition("play", 10.0 + step * 0.4)
            model.currentPlay(play, first.copy(playedSeconds = step * 0.4))
            testScheduler.runCurrent()
        }
        assertEquals(1, requests)
        model.currentPlay(play, CurrentSong(1u, "second", 0.0, 10.0))
        testScheduler.runCurrent()
        assertEquals(2, requests)
        endPlay(model, play)
    }

    @Test fun aPrivateItemPaysOnlyWithAMusicMedium() = runTest {
        val bytes = File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes()
        val saved = LibraryModel().use { library ->
            library.update(LibraryEvent.Load(bytes, null))
            library.view("en").allTracks.single()
        }
        settings.oncePerSongEachDay = false
        var calls = 0
        fun end(id: String, stored: LibraryTrack?): AutoBoostModel {
            var library = stored
            val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
                libraryTrack = { _, _ -> library }, walletText = { "wallet" }, pay = { _, _ -> calls++; emptyList() })
            val item = queueTrack(MediumGroup.MUSIC).copy(feedGuid = saved.feedGuid, trackGuid = saved.trackGuid)
            model.startOnDemandPlay(id, item)
            model.currentPlay(play(item, id))
            // The activity can end during the play, and the Library is then empty.
            library = null
            model.onDemandMoment(moment(play(item, id, seconds = 8.0)))
            testScheduler.runCurrent()
            return model
        }
        listOf("podcast", null).forEach { medium ->
            val skipped = end("skip-$medium", saved.copy(medium = medium))
            assertEquals(BoostDecision.Skip(BoostSkipReason.OutOfScope), skipped.newestDecision)
        }
        assertEquals(BoostDecision.Skip(BoostSkipReason.OutOfScope), end("absent", null).newestDecision)
        assertEquals(0, calls)
        end("music", saved.copy(medium = "music"))
        end("musicL", saved.copy(medium = "musicL"))
        assertEquals(2, calls)
        settings.episodesWithoutSongs = true
        end("on", saved.copy(medium = "podcast", hasSongs = false))
        assertEquals(3, calls)
        end("songs", saved.copy(medium = "podcast", hasSongs = true))
        end("unknown", saved.copy(medium = "podcast", hasSongs = null))
        assertEquals(3, calls)
    }

    @Test fun shortQueuePlayShowsTheSkipLine() = runTest {
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id)) }, fetchPlayFeed = { feedAnswer() },
            pay = { _, _ -> error("Unexpected payment.") })
        val item = queueTrack()
        model.startOnDemandPlay("play", item)
        model.onDemandMoment(moment())
        testScheduler.runCurrent()
        val reason = BoostSkipReason.TooShort(8)
        assertEquals(BoostDecision.Skip(reason), model.newestDecision)
        assertEquals(BoostText.Skip(reason), model.status.value)
        assertEquals(BoostText.Titled(item.title, BoostText.Skip(reason)), model.autoBoostLine.value)
    }

    @Test fun queueMomentWithoutAWalletShowsTheResultAndMark() = runTest {
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> TrackRead(trackValue(id)) }, fetchPlayFeed = { feedAnswer() },
            pay = { _, _ -> error("Unexpected payment.") })
        val item = queueTrack()
        model.startOnDemandPlay("play", item)
        model.onDemandMoment(moment(play(item, seconds = 8.0)))
        testScheduler.runCurrent()
        assertEquals(BoostText.Titled(item.title, BoostText.NoWallet), model.autoBoostLine.value)
        assertTrue(model.mark.value)
        assertEquals(0L, model.pulseCount.value)
        assertEquals(0L, limits.spent)
        assertTrue(model.history.value.isEmpty())
    }

    @Test fun queueHeartLineAndManualTargetFollowTheValueRead() = runTest {
        val feed = CompletableDeferred<HttpResult>()
        var valueRead = false
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, {}, scope = this,
            readTrack = { _, id -> valueRead = true; TrackRead(trackValue(id, payable = id == "play")) },
            fetchPlayFeed = { feed.await() })
        playStation(model)
        val item = queueTrack()
        model.startOnDemandPlay("play", item)
        model.currentPlay(play(item))
        testScheduler.runCurrent()
        assertTrue(valueRead)
        assertNull(model.manualTarget.value)
        val amount = AutoBoostAmount.Amount(settings.amountSats)
        assertNull(model.autoBoostLine.value)
        assertEquals(autoBoostHeart(true, amount, null, 4.0, 8.0, false, "en"), model.heart.value.heart("en"))
        assertEquals(autoBoostLineBefore(true, amount, null, 4.0, 8.0, "en"),
            model.autoBoostLine.value?.text("en"))
        feed.complete(feedAnswer())
        testScheduler.runCurrent()
        val payload = requireNotNull(trackValue("play").payload)
        val target = ManualBoostTarget.OnDemand(item.title, item.artist.orEmpty(), payload)
        assertEquals(target, model.manualTarget.value)
        assertEquals(listOf(boostOnDemandTarget(item.feedGuid) to "Release"), model.manualOverrideTargets(target))
        assertEquals(autoBoostHeart(true, amount, true, 4.0, 8.0, false, "en"), model.heart.value.heart("en"))
        assertEquals(autoBoostLineBefore(true, amount, true, 4.0, 8.0, "en"),
            model.autoBoostLine.value?.text("en"))

        model.startOnDemandPlay("no-value", item)
        model.currentPlay(play(item, id = "no-value"))
        testScheduler.runCurrent()
        assertNull(model.manualTarget.value)
        assertEquals(autoBoostHeart(true, amount, false, 4.0, 8.0, false, "en"), model.heart.value.heart("en"))
    }

    @Test fun autoBoostAddsHistoryAfterPaymentAndSkipsAddNothing() = runTest {
        val history = FakeHistory()
        val parts = listOf(retryableHistoryPart().copy(result = BoostPaymentResult.CONFIRMED, failure = null, retry = null))
        var calls = 0
        settings.message = "Auto message"
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store,
            logger = {}, walletText = { "wallet" }, scope = this, history = history,
            pay = { _, _ -> calls++; parts })
        model.payload(payload())
        start(model)
        now += 1_000
        complete(model)
        testScheduler.runCurrent()
        assertTrue(model.newestDecision is BoostDecision.Skip)
        assertEquals(0, calls)
        assertTrue(model.history.value.isEmpty())

        model.sessionEnded()
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        testScheduler.runCurrent()
        assertEquals(1, calls)
        val entry = model.history.value.single()
        assertEquals(entry.copy(kind = BoostEntryKind.AUTO, title = "Song", artist = "Artist",
            amountSats = settings.amountSats, message = settings.message, parts = parts), entry)
        assertEquals(listOf(entry), history.entries)
    }

    @Test fun retryReservesAndPaysOnceThenUpdatesTheSameEntry() = runTest {
        val entry = retryableHistoryEntry()
        val history = FakeHistory(listOf(entry))
        val answer = CompletableDeferred<Unit>()
        val expectedPay = BoostPayer.retry(entry.parts).use { it.start() }
        var calls = 0
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, logger = {},
            scope = this, history = history, walletText = { "wallet" }, pay = { payer, _ ->
                calls++
                assertEquals(expectedPay, payer.start())
                answer.await()
                (payer.step(BoostPayerInput.WalletAnswered(listOf(NwcPaymentOutcome.Paid))) as BoostPayerEffect.Finished).parts
            })
        assertEquals(listOf(entry), model.history.value)
        val retry = launch { model.retry(entry.id) }
        testScheduler.runCurrent()
        assertEquals(setOf(entry.id), model.retrying.value)
        assertEquals(boostEntryRetryableSats(entry), model.reservedSats)
        model.retry(entry.id)
        assertEquals(1, calls)
        answer.complete(Unit)
        retry.join()

        val updated = model.history.value.single()
        assertEquals(entry.copy(parts = updated.parts), updated)
        assertEquals(BoostPaymentResult.CONFIRMED, updated.parts.single().result)
        assertEquals(2L, updated.parts.single().attempts)
        assertEquals(listOf(updated), history.entries)
        assertEquals(boostRetrySpentSats(entry.parts, updated.parts), limits.spent)
        assertEquals(BoostText.Retry(boostResultSummary(updated.parts)), model.status.value)
        assertEquals(0L, model.reservedSats)
        assertTrue(model.retrying.value.isEmpty())
    }

    @Test fun automaticRetriesStopAfterTwoAttempts() = runTest {
        limits.daily = DailyLimit.Sats(1)
        val part = retryableHistoryPart()
        var calls = 0
        val model = AutoBoostModel(AudioClock(), settings, overrides, limits, store, logger = {},
            scope = this, walletText = { "wallet" }, retryDelaysMs = listOf(0, 0),
            pay = { _, _ -> listOf(part.copy(attempts = (++calls).toLong())) })
        model.sendManualBoost(ManualBoostTarget.OnDemand("Song", "", payload()), 100, "", "")
        testScheduler.advanceUntilIdle()
        assertEquals(3, calls)
        assertEquals(3L, model.history.value.single().parts.single().attempts)
        assertNull(model.history.value.single().artist)
        assertEquals(0L, model.reservedSats)
    }

    @Test fun dailyLimitStopsAutomaticRetryOfAutoBoostButAllowsManualRetry() = runTest {
        settings.amountSats = 100
        limits.daily = DailyLimit.Sats(100)
        val part = retryableHistoryPart()
        var calls = 0
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store,
            logger = {}, walletText = { "wallet" }, scope = this, retryDelaysMs = listOf(0, 0), pay = { _, _ ->
                calls++
                if (calls == 1) {
                    limits.record(100)
                    listOf(part)
                } else {
                    listOf(part.copy(result = BoostPaymentResult.CONFIRMED, failure = null, retry = null, attempts = 2))
                }
            })
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        testScheduler.advanceUntilIdle()
        assertEquals(1, calls)
        assertEquals(BoostText.Skip(BoostSkipReason.OverDailyLimit(0)), model.status.value)
        val entry = model.history.value.single()
        model.retry(entry.id)
        assertEquals(2, calls)
        assertEquals(BoostPaymentResult.CONFIRMED, model.history.value.single().parts.single().result)
        assertEquals(100 + boostRetrySpentSats(entry.parts, model.history.value.single().parts), limits.spent)
    }

    @Test fun manualReservationClearsAfterCancellation() = runBlocking {
        val waiting = CompletableDeferred<List<BoostPartResult>>()
        val model = AutoBoostModel(AudioClock { now }, settings, overrides, limits, store, {},
            scope = CoroutineScope(Dispatchers.Unconfined), walletText = { "wallet" }, pay = { _, _ -> waiting.await() })
        model.payload(payload())
        model.selectedTrack(track(), false)
        val send = launch(start = CoroutineStart.UNDISPATCHED) { model.sendManualBoost(model.manualTarget.value, 100, "", "") }
        assertEquals(100L, model.reservedSats)
        send.cancelAndJoin()
        assertEquals(0L, model.reservedSats)
        assertEquals(0L, limits.spent)
    }

    @Test fun firstTextIsEmptyThenThresholdFillsHeartAndBlockSelectsPayment() {
        val model = model()
        model.payload(payload())
        model.payload(payload("unrelated"))
        model.icyText("first", null)
        assertEquals(0.0, model.heart.value.heart("en").fill, 0.0)
        assertNull(model.heart.value.heart("en").amount)
        model.icyText("second", track())
        now += 10_000
        model.refresh()
        assertEquals(1.0, model.heart.value.heart("en").fill, 0.0)
        assertEquals(settings.amountSats, model.heart.value.heart("en").amount)
        complete(model)
        val decision = model.newestDecision as BoostDecision.Pay
        assertEquals("block", decision.payload.blockGuid)
        assertEquals(1, decision.parts.size)
    }

    @Test fun shortPlaySkipsAndSessionEndDropsCandidate() {
        val model = model()
        model.payload(payload())
        start(model)
        now += 9000
        complete(model)
        assertEquals(BoostSkipReason.TooShort(10), (model.newestDecision as BoostDecision.Skip).reason)
        assertEquals(BoostText.Skip(BoostSkipReason.TooShort(10)), model.status.value)
        val last = model.newestDecision
        model.sessionEnded()
        assertEquals(0.0, model.heart.value.heart("en").fill, 0.0)
        model.icyText("after stop", track())
        assertSame(last, model.newestDecision)
        assertNull(model.nextAudioTime())
    }

    @Test fun outOfScopeAmountHasNoStatusWithEitherSetting() {
        settings.stationsAndLiveItems = false
        val model = model()
        model.payload(payload())
        start(model)
        now += 20_000
        complete(model)
        assertNull(model.status.value)
        settings.isEnabled = false
        val off = model()
        off.payload(payload())
        start(off)
        now += 20_000
        complete(off)
        assertNull(off.status.value)
    }

    @Test fun waitingPayloadKeepsDeadlineUntilAudioIsHeard() {
        val model = model()
        model.payload(payload(), 20.0, 100.0)
        assertEquals(20.0, model.nextAudioTime()!!, 0.0)
        model.hearPayloads(19.0)
        assertEquals(20.0, model.nextAudioTime()!!, 0.0)
        now = 20_000
        model.hearPayloads(20.0)
        assertNull(model.nextAudioTime())
        start(model)
        now += 10_000
        complete(model)
        assertEquals("block", (model.newestDecision as BoostDecision.Pay).payload.blockGuid)
    }

    @Test fun neverStationGivesNoDecisionAndReleaseAmountTakesPrecedence() {
        overrides.values = listOf(BoostOverride(BoostOverrideTarget.Station("station"), "Station", BoostOverrideChoice.Never))
        val model = model()
        model.payload(payload())
        start(model)
        now += 10_000
        model.refresh()
        assertEquals(0.0, model.heart.value.heart("en").fill, 0.0)
        assertNull(model.heart.value.heart("en").amount)
        complete(model)
        assertNull(model.newestDecision)
        overrides.values += BoostOverride(BoostOverrideTarget.Release("feed"), "Release", BoostOverrideChoice.Amount(321))
        model.sessionEnded()
        model.payload(payload())
        start(model)
        model.refresh()
        assertEquals(321L, model.heart.value.heart("en").amount)
    }

    // Operator choice of 2026-12-18 (docs/tasks/boost-task-001.md): the station override target is the station that plays.
    @Test fun selectedStationOverrideDoesNotApplyToALiveItem() {
        overrides.values = listOf(BoostOverride(BoostOverrideTarget.Station("home-hls"), "home HLS", BoostOverrideChoice.Never))
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store, {},
            stationName = { "home HLS" }, scope = CoroutineScope(Dispatchers.Unconfined))
        model.playingSource(PlayingShowSource(liveItemTitle = "Homegrown Hits"))
        model.payload(payload())
        start(model)
        model.refresh()
        assertEquals(settings.amountSats, model.heart.value.heart("en").amount)
        now += 10_000
        complete(model)
        assertTrue(model.newestDecision is BoostDecision.Pay)
        val track = track().copy(album = "Album")
        assertEquals(listOf(BoostOverrideTarget.Release("feed")),
            model.manualOverrideTargets(ManualBoostTarget.Station(track)).map { it.first })
        overrides.values += BoostOverride(BoostOverrideTarget.Release("feed"), "Release", BoostOverrideChoice.Amount(321))
        model.sessionEnded()
        model.payload(payload())
        start(model)
        model.refresh()
        assertEquals(321L, model.heart.value.heart("en").amount)
        model.playingSource(PlayingShowSource(stationId = "home-hls", stationName = "home HLS"))
        overrides.values = overrides.values.filter { it.target is BoostOverrideTarget.Station }
        model.refresh()
        assertNull(model.heart.value.heart("en").amount)
    }

    @Test fun oncePerSongUsesStoredRecordOnlyWhenEnabled() {
        val record = DailySongRecord()
        record.insert("feed item", limits.today())
        store.write(record)
        val model = model()
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertEquals(BoostSkipReason.SongPaidToday, (model.newestDecision as BoostDecision.Skip).reason)
        settings.oncePerSongEachDay = false
        model.sessionEnded()
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertTrue(model.newestDecision is BoostDecision.Pay)
        assertTrue(store.read().contains("feed item", limits.today()))
        assertEquals(1, org.json.JSONObject(store.read().write().toString(Charsets.UTF_8)).getJSONArray("identities").length())
    }

    @Test fun repeatedBlockIsRecordedBeforeAnotherDecision() {
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store, {},
            scope = CoroutineScope(Dispatchers.Unconfined), walletText = { "wallet" }, pay = { _, _ -> emptyList() })
            .also(::playStation)
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertTrue(model.newestDecision is BoostDecision.Pay)
        assertTrue(store.read().contains("feed item", limits.today()))
        model.icyText("fourth", track())
        now += 10_000
        model.icyText("fifth", track("next"))
        assertEquals(BoostSkipReason.AlreadyPaid, (model.newestDecision as BoostDecision.Skip).reason)
    }

    @Test fun paymentReservesBeforeAnswerAndReleasesAfterFailure() = runBlocking {
        val answer = CompletableDeferred<List<BoostPartResult>>()
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits,
            store, {}, walletText = { "wallet" }, pay = { payer, _ ->
                var effect = payer.start()
                while (effect !is BoostPayerEffect.Finished) effect = payer.step(when (effect) {
                    is BoostPayerEffect.Fetch -> BoostPayerInput.FetchFailed
                    else -> BoostPayerInput.WalletFailed
                })
                val parts = effect.parts
                answer.await()
                parts
            }, scope = CoroutineScope(Dispatchers.Unconfined))
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertEquals(settings.amountSats, model.reservedSats)
        assertTrue(store.read().contains("feed item", limits.today()))
        assertEquals(1L, model.pulseCount.value)
        assertNull(model.status.value)
        val decision = model.newestDecision as BoostDecision.Pay
        model.icyText("fourth", track())
        now += 10_000
        model.icyText("fifth", track("later"))
        assertEquals(BoostSkipReason.AlreadyPaid, (model.newestDecision as BoostDecision.Skip).reason)
        assertEquals(settings.amountSats, model.reservedSats)
        assertEquals(1L, model.pulseCount.value)
        answer.complete(emptyList())
        yield()
        assertEquals(0L, model.reservedSats)
        assertEquals(0L, limits.spent)
        assertTrue(model.mark.value)
        val failedPayer = BoostPayer.pay(decision.parts, decision.payload, settings.amountSats,
            BoostSender(null, null, "Rainbrook", null),
            BoostContext(BoostAction.AUTO, "id", BoostShow("Station", BoostShowSource.STATION), null, null, null))
        var effect = failedPayer.start()
        while (effect !is BoostPayerEffect.Finished) effect = failedPayer.step(when (effect) {
            is BoostPayerEffect.Fetch -> BoostPayerInput.FetchFailed
            else -> BoostPayerInput.WalletFailed
        })
        assertEquals(BoostText.Status(boostResultSummary(effect.parts)), model.status.value)
        model.icyText("sixth", track("sixth"))
        assertFalse(model.mark.value)
    }

    @Test fun reservedSatsPreventConcurrentBoostFromPassingLimit() = runBlocking {
        val answer = CompletableDeferred<List<BoostPartResult>>()
        limits.daily = DailyLimit.Sats(settings.amountSats)
        settings.oncePerSongEachDay = false
        val job = SupervisorJob()
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits,
            store, {}, walletText = { "wallet" }, pay = { _, _ -> answer.await() },
            scope = CoroutineScope(job + Dispatchers.Unconfined))
        try {
            model.payload(payload())
            model.payload(payload("next"))
            start(model)
            now += 10_000
            complete(model)
            assertEquals(settings.amountSats, model.reservedSats)
            now += 10_000
            model.icyText("fourth", track("fourth"))
            assertTrue((model.newestDecision as BoostDecision.Skip).reason is BoostSkipReason.OverDailyLimit)
            assertEquals(1L, model.pulseCount.value)
        } finally { job.cancel() }
        assertEquals(0L, model.reservedSats)
    }

    @Test fun eachSendAddsOnePulseAndSuccessUsesLibStatus() {
        settings.oncePerSongEachDay = false
        val parts = listOf(BoostPartResult(null, BoostPartKind.KEYSEND, 100_000,
            BoostPaymentResult.CONFIRMED, null, null, 1, BoostPaymentPath.KEYSEND))
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits,
            store, {}, walletText = { "wallet" }, pay = { _, _ -> parts },
            scope = CoroutineScope(Dispatchers.Unconfined))
        model.payload(payload())
        model.payload(payload("next"))
        start(model)
        now += 10_000
        complete(model)
        assertEquals(1L, model.pulseCount.value)
        now += 10_000
        model.icyText("fourth", track("fourth"))
        assertEquals(2L, model.pulseCount.value)
        assertEquals(BoostText.Status(boostResultSummary(parts)), model.status.value)
        assertFalse(model.mark.value)
        assertEquals(0L, model.reservedSats)
        assertEquals(2 * boostSpentSats(boostResultSummary(parts)), limits.spent)
    }

    @Test fun noWalletSetsStatusAndMarkWithoutPulse() {
        val model = model()
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertEquals(BoostText.NoWallet, model.status.value)
        assertEquals(0L, model.pulseCount.value)
        assertEquals(0L, model.reservedSats)
        assertTrue(model.mark.value)
        model.icyText("fourth", track("fourth"))
        assertFalse(model.mark.value)
    }

    /** Rainbrook ADR 0047 §The limits: an auto-boost with no wallet did not start, so it leaves no record. */
    @Test fun noWalletLeavesNoRecordAndAFailedPaymentKeepsIt() {
        var wallet: String? = null
        var calls = 0
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store, {},
            scope = CoroutineScope(Dispatchers.Unconfined), walletText = { wallet },
            pay = { _, _ -> calls++; listOf(retryableHistoryPart()) }, retryDelaysMs = emptyList()).also(::playStation)
        fun play() {
            model.payload(payload())
            start(model)
            now += 10_000
            complete(model)
        }
        play()
        assertEquals(0, calls)
        assertFalse(store.read().contains("feed item", limits.today()))
        wallet = "wallet"
        play()
        assertEquals(1, calls)
        assertTrue(store.read().contains("feed item", limits.today()))
        play()
        assertEquals(1, calls)
    }

    /** Rainbrook ADR 0047 §The limits: two auto-boosts with the same key cannot both start. */
    @Test fun twoBoostsOfABlockDuringTheWalletReadPayOnce() {
        val wallet = CompletableDeferred<String?>()
        var calls = 0
        val model = AutoBoostModel(AudioClock { now }.also { it.playing(true) }, settings, overrides, limits, store, {},
            scope = CoroutineScope(Dispatchers.Unconfined), walletText = { wallet.await() },
            pay = { _, _ -> calls++; emptyList() }).also(::playStation)
        repeat(2) {
            model.payload(payload())
            start(model)
            now += 10_000
            complete(model)
            assertTrue(model.newestDecision is BoostDecision.Pay)
        }
        wallet.complete("wallet")
        assertEquals(1, calls)
        assertEquals(0L, model.reservedSats)
    }

    @Test fun socketRestartDropsCandidateAndNewKeyStartsNone() {
        val model = model()
        val keys = SocketIoSongKeys()
        fun give(key: String): RelaySongKeyAction = keys.key(key).also { model.socketKey(it, track()) }
        model.payload(payload())
        keys.status(RelayStatus.Live)
        give("first")
        assertNull(model.heart.value.heart("en").amount)
        give("second")
        now += 5000
        model.refresh()
        assertEquals(0.5, model.heart.value.heart("en").fill, 0.0)
        keys.status(RelayStatus.Waiting(1u))
        keys.status(RelayStatus.Live)
        assertTrue(give("third") is RelaySongKeyAction.Restart)
        assertEquals(0.0, model.heart.value.heart("en").fill, 0.0)
        assertNull(model.heart.value.heart("en").amount)
        assertNull(model.newestDecision)
    }

    @Test fun reduceMotionUsesQuarterStepsAndPauseStopsFill() {
        val model = model()
        model.payload(payload())
        start(model)
        now += 3600
        model.setReduceMotion(true)
        assertEquals(0.25, model.heart.value.heart("en").fill, 0.0)
        model.clock.playing(false)
        now += 10_000
        model.refresh()
        assertEquals(0.25, model.heart.value.heart("en").fill, 0.0)
        settings.isEnabled = false
        model.refresh()
        assertEquals(0.0, model.heart.value.heart("en").fill, 0.0)
        assertNull(model.heart.value.heart("en").amount)
    }

    @Test fun positionChangesDropCandidateAndKeepPayloads() {
        val model = model()
        model.payload(payload(), 20.0, 100.0)
        start(model)
        model.positionJumped()
        assertNull(model.heart.value.heart("en").amount)
        assertEquals(20.0, model.nextAudioTime()!!, 0.0)
        model.positionLost()
        assertEquals(100.0, model.nextAudioTime()!!, 0.0)
        start(model)
        now += 10_000
        complete(model)
        assertTrue(model.newestDecision is BoostDecision.Pay)
        model.sessionEnded()
        assertNull(model.nextAudioTime())
        start(model)
        now += 10_000
        complete(model)
        assertTrue(model.newestDecision is BoostDecision.Skip)
    }

    @Test fun dailyLimitAndScopeUseTheStoredSettings() {
        limits.daily = DailyLimit.Sats(100)
        limits.spent = 99
        val model = model()
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertTrue((model.newestDecision as BoostDecision.Skip).reason is BoostSkipReason.OverDailyLimit)
        val previous = model.newestDecision
        model.sessionEnded()
        settings.stationsAndLiveItems = false
        model.payload(payload())
        start(model)
        now += 10_000
        complete(model)
        assertSame(previous, model.newestDecision)
        assertNull(model.heart.value.heart("en").amount)
    }

}
