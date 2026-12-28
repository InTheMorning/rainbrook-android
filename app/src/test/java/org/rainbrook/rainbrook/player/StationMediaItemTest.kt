@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import org.rainbrook.rainbrook.PlaybackService
import org.rainbrook.rainbrook.PlaybackStream
import org.rainbrook.rainbrook.SocketTrigger
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.coverSource
import org.rainbrook.rainbrook.cover.shownTrack
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StationMediaItemTest {
    private fun streams(vararg urls: String) = urls.map { MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = null,
        sources = listOf(it), title = null, bitrate = null, height = null, lang = null, codecs = null, rel = null) }
    private val stationName = "Station"
    private val stationImage = "https://image.example/station.jpg"
    private val event = parseRelayEvent("https://relay.example/event?event_id=first")
    private val emptyRelayTrack = RelayTrackDisplay("", "", null, null, null, null, null, emptyList(), null)

    private fun deadBlock(title: String = "Relay station") = requireNotNull(decodeLiveValue(
        """{"title":"$title","eventGuid":"first","blockGuid":"dead","image":"$stationImage","value":{"destinations":[]}}"""
            .toByteArray(),
    ))

    private fun liveRow() = LiveTabRow(isExplicit = false, group = MediumGroup.MUSIC, status = "live", added = false,
        id = "item", section = LiveTabSection.LIVE_NOW,
        feedGuid = "feed", title = "Live show", feedTitle = "Feed", imageUrl = "https://image.example/cover.jpg", scheduledStart = null, scheduledEnd = null,
        streamUrl = "https://stream.example/live", candidates = streams("https://stream.example/live"),
            liveValues = emptyList(), showsLiveDot = true, canPlay = true, versions = emptyList())

    private fun display(track: TrackLines? = null, ended: Boolean = false,
        identity: StationIdentity? = stationIdentity(deadBlock())) =
        streamDisplayMetadata(stationName, null, track, ended, identity, event, Bundle(), "en")

    @Test fun theHlsItemUsesEachBufferAsItsLiveOffset() {
        val stream = PlaybackStream("https://media.example/live.m3u8", isHls = true, maximumBitrate = null)
        for (seconds in listOf(10, 30, 60, 90)) {
            val item = streamMediaItem(MediaItem.EMPTY, stream, seconds)
            assertEquals(seconds * 1000L, item.liveConfiguration.targetOffsetMs)
            assertEquals(1f, item.liveConfiguration.minPlaybackSpeed)
            assertEquals(1f, item.liveConfiguration.maxPlaybackSpeed)
            assertEquals(MediaItem.LiveConfiguration.UNSET,
                streamMediaItem(item, stream.copy(isHls = false), seconds).liveConfiguration)
        }
    }

    @Test fun deadBlockGivesTheStationTitleAndCoverWithoutATrack() {
        val metadata = display()
        assertEquals("Relay station", metadata.title)
        assertEquals(stationImage, metadata.artworkUri.toString())
        assertEquals(CoverSource.Relay, metadata.coverSource())
        assertEquals(stationName, display(identity = null).title)
        assertEquals(stationName, display(identity = stationIdentity(deadBlock("No V4V track playing"))).title)
    }

    @Test fun aTrackUsesTheStationImageOnlyWhenItHasNoArtwork() {
        val track = TrackLines("Song", "Artist", null, null, null)
        assertEquals(stationImage, display(track).artworkUri.toString())
        val songImage = "https://image.example/song.jpg"
        assertEquals(songImage, display(track.copy(artwork = RelayArtwork.Url(songImage))).artworkUri.toString())
    }

    @Test fun aValueEndUsesTheStationIdentityWhenAvailable() {
        val track = TrackLines("Song", "Artist", RelayArtwork.Url("https://image.example/song.jpg"), null, null)
        val ended = display(track, ended = true)
        assertEquals("Relay station", ended.title)
        assertNull(ended.displayArtist())
        assertEquals(stationImage, ended.artworkUri.toString())
        val untitled = display(track, ended = true, identity = stationIdentity(deadBlock("No V4V track playing")))
        assertEquals(stationName, untitled.title)
        assertNull(untitled.displayArtist())
        assertEquals(stationImage, untitled.artworkUri.toString())
    }

    @Test fun restartingTheSameEventKeepsTheNewestIdentity() {
        val state = StationIdentityState()
        state.selectEvent(event)
        state.accept(deadBlock())
        val next = deadBlock("New station title")
        state.accept(next)
        state.selectEvent(event.copy())
        assertEquals(stationIdentity(next), state.identity)
        state.selectEvent(parseRelayEvent("https://relay.example/event?event_id=next"))
        assertNull(state.identity)
    }

    @Test fun liveItemRestoresItsOwnLinesAndCoverAfterAValueEnd() {
        val row = liveRow()
        val item = liveRowMediaItem(row, "en")
        val extras = requireNotNull(item.mediaMetadata.extras)
        val song = TrackLines("Song", null, RelayArtwork.Url("https://image.example/song.jpg"), null, null)
        val identity = stationIdentity(deadBlock())
        val playing = streamDisplayMetadata(row.title, item.liveDisplayRow(), song, false, identity, event, extras, "en")
        val changed = item.buildUpon().setMediaMetadata(playing).build()
        val emptyLines = trackLinesSelect(emptyRelayTrack, null, row.title)
        assertNull(emptyLines)
        for ((track, ended) in listOf(emptyLines to false, song to true)) {
            val metadata = streamDisplayMetadata(row.title, changed.liveDisplayRow(), track, ended, identity, event,
                requireNotNull(changed.mediaMetadata.extras), "en")
            assertEquals(row.title, metadata.title)
            assertEquals(row.feedTitle, metadata.displayArtist())
            assertEquals(row.feedTitle, metadata.artist)
            assertEquals(row.imageUrl, metadata.artworkUri.toString())
            assertEquals(item.mediaMetadata.coverSource(), metadata.coverSource())
        }
    }

    @Test fun aRelayTrackWithOnlyAnArtistUsesTheStreamTitle() {
        val relayTrack = emptyRelayTrack.copy(artist = "Artist")
        val row = liveRow()
        val item = liveRowMediaItem(row, "en")
        val liveLines = trackLinesSelect(relayTrack, null, row.title)
        val liveMetadata = streamDisplayMetadata(row.title, item.liveDisplayRow(), liveLines, false,
            stationIdentity(deadBlock()), event, requireNotNull(item.mediaMetadata.extras), "en")
        assertEquals(row.title, liveMetadata.title)
        assertEquals("Artist", liveMetadata.displayArtist())

        val stationMetadata = display(trackLinesSelect(relayTrack, null, stationName))
        assertEquals(stationName, stationMetadata.title)
        assertEquals("Artist", stationMetadata.displayArtist())
    }

    @Test fun aLiveTrackWithNoArtworkShowsTheCoverOfTheLiveItem() {
        val row = liveRow()
        val item = liveRowMediaItem(row, "en")
        val metadata = streamDisplayMetadata(row.title, item.liveDisplayRow(), TrackLines("Song", "Artist", null, null, null),
            false, stationIdentity(deadBlock()), event, requireNotNull(item.mediaMetadata.extras), "en")
        assertEquals("Song", metadata.title)
        assertEquals("Artist", metadata.displayArtist())
        assertEquals(row.imageUrl, metadata.artworkUri.toString())
        assertEquals(item.mediaMetadata.coverSource(), metadata.coverSource())
    }

    @Test fun anIcecastStreamThatMedia3ReportsAsLiveIsNotHls() {
        val icecast = liveRowMediaItem(liveRow(), "en")
        val hls = icecast.buildUpon().setLiveConfiguration(
            MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(30_000).build()).build()
        fun player(item: MediaItem, seekable: Boolean) = Proxy.newProxyInstance(Player::class.java.classLoader,
            arrayOf(Player::class.java)) { _, method, _ ->
            when (method.name) {
                "getCurrentMediaItem" -> item
                "isCurrentMediaItemLive" -> true
                "isCurrentMediaItemSeekable" -> seekable
                else -> error("Unexpected call: ${method.name}")
            }
        } as Player
        assertFalse(isHlsItem(player(icecast, seekable = false)))
        assertTrue(isHlsItem(player(icecast, seekable = true)))
        assertTrue(isHlsItem(player(hls, seekable = false)))
    }

    @Test fun aChangeOfOnlyTheAlbumPublishesNewMetadata() {
        val station = stationMediaItem(StationPlay(id = "station", candidates = streams("https://stream.example/live"),
            liveValues = emptyList(), trackInfo = null, versions = emptyList(), selectedBandwidth = null),
            stationName, "en")
        val player = StationPlayer(station)
        val track = TrackLines("Song", "Artist", null, null, null)
        val show = PlaybackService::class.java.getDeclaredMethod("showTrack", Player::class.java, DisplayView::class.java)
            .apply { isAccessible = true }
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            for (album in listOf("First album", "Second album", null)) {
                val view = DisplayView(null, false, null, track.copy(album = album), false)
                show.invoke(service.get(), player.player, view)
                val metadata = requireNotNull(player.item).mediaMetadata
                assertEquals("Song", metadata.title)
                assertEquals("Artist", metadata.displayArtist())
                assertEquals(album, metadata.albumTitle)
                assertEquals(album, metadata.shownTrack().album)
                // Media3 merges the ID3 texts of the stream with the texts of the item in this way.
                val merged = MediaMetadata.Builder().setAlbumTitle("ID3 album").build().buildUpon().populate(metadata).build()
                assertEquals(album, merged.shownTrack().album)
                show.invoke(service.get(), player.player, view)
            }
            assertEquals(List(3) { "replaceMediaItem" }, player.calls)
        } finally {
            service.destroy()
        }
    }

    @Test fun theDefaultNowPlayingArtistDoesNotAppearInThePlayerLines() {
        val track = TrackLines("Song", null, null, null, null)
        val metadata = display(track)
        assertEquals("Live radio", metadata.artist)
        assertNull(metadata.displayArtist())
        val station = stationMediaItem(StationPlay(id = "station", candidates = streams("https://stream.example/live"),
            liveValues = emptyList(), trackInfo = null, versions = emptyList(), selectedBandwidth = null),
            "Station", "en")
        assertEquals("Live radio", station.mediaMetadata.artist)
    }

    @Test fun aRepeatedSocketStateGivesAKeyAgainAfterASeek() {
        val track = requireNotNull(remoteValueTrack("""{"title":"Song"}""".toByteArray()))
        SocketTrigger().use { trigger ->
            assertEquals(RelaySongKeyAction.Give("song"), trigger.key(track) { "song" })
            assertEquals(RelaySongKeyAction.None, trigger.key(track) { error("Repeated state") })
            trigger.newSession()
            assertEquals(RelaySongKeyAction.Give("song"), trigger.key(track) { "song" })
        }
    }

    private class StationPlayer(var item: MediaItem?) {
        val calls = mutableListOf<String>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "getCurrentMediaItem" -> item
                "getCurrentMediaItemIndex" -> 0
                "pause", "stop" -> { calls.add(method.name); Unit }
                "clearMediaItems" -> { calls.add(method.name); item = null; Unit }
                "replaceMediaItem" -> { calls.add(method.name); item = args!![1] as MediaItem; Unit }
                else -> error(method.name)
            }
        } as Player
    }

    private fun stationRow(candidates: List<MediaCandidate>, address: String?) =
        StationRow(stream = null, alternateStream = null, id = "typed", kind = StationKind.Typed, name = "Station", imageUrl = null,
            state = StationState.Ready(null, ""), candidates = candidates, liveValues = emptyList(), trackInfo = address,
            canPlay = true, showsLiveDot = false, versions = emptyList())

    @Test fun deletingTheLoadedStationStopsAndUndoDoesNotPlay() {
        val row = stationRow(streams("https://stream.example/live"), null)
        val player = StationPlayer(launchStationItem(row, "en"))
        syncLoadedStation(player.player, emptyList(), false) {}
        syncLoadedStation(player.player, listOf(row), false) {}
        assertNull(player.item)
        assertEquals(listOf("pause", "stop", "clearMediaItems"), player.calls)
    }

    @Test fun deletingTheSelectedStationAlsoStopsAPlayingTrack() {
        val track = MediaItem.Builder().setMediaId("queue:1").build()
        val player = StationPlayer(track)
        syncLoadedStation(player.player, emptyList(), true) {}
        assertSame(track, player.item)
        assertEquals(listOf("pause", "stop"), player.calls)
    }

    @Test fun stationEditChangesTheRelayKeyAndNameWithoutChangingTheStream() {
        val row = stationRow(streams("https://stream.example/live"), "https://relay.example/event?event_id=old")
        val item = launchStationItem(row, "en")
        val player = StationPlayer(item)
        val edited = row.copy(name = "New name", trackInfo = "https://relay.example/event?event_id=new",
            candidates = streams("https://other.example/live"))
        val updated = requireNotNull(syncLoadedStation(player.player, listOf(edited), false) {})
        assertNotEquals(stationKey(item), stationKey(updated))
        assertEquals("new", stationRelayEvent(updated)?.eventId)
        assertEquals("New name", updated.mediaMetadata.title)
        assertEquals(item.localConfiguration, updated.localConfiguration)
        assertEquals(listOf("replaceMediaItem"), player.calls)
    }

    @Test fun aStationRefreshUsesLiveValuesForTheStreamThatPlays() {
        val oldValues = listOf(LiveValueTag("https://relay.example/old", "socket.io"))
        val newValues = listOf(LiveValueTag("https://relay.example/new", "socket.io"))
        val oldCandidates = streams("https://stream.example/live")
        val newCandidates = streams("https://stream.example/next")
        val original = stationRow(oldCandidates, "https://relay.example/event?event_id=old").copy(liveValues = oldValues)
        val item = launchStationItem(original, "en")
        val changed = original.copy(name = "New name", liveValues = newValues,
            trackInfo = "https://relay.example/event?event_id=new")
        val feed = StationKind.Feed(MediumGroup.PODCAST, "feed")
        for (kind in listOf(StationKind.Typed, feed)) {
            for (candidates in listOf(oldCandidates, newCandidates)) {
                val updated = refreshStationItem(item, changed.copy(kind = kind, candidates = candidates))
                val keepsValues = kind == feed && candidates == newCandidates
                assertEquals("New name", updated.mediaMetadata.title)
                assertEquals(if (keepsValues) oldValues else newValues, stationLiveValues(updated))
                assertEquals(if (keepsValues) "old" else "new", stationRelayEvent(updated)?.eventId)
            }
        }
    }

    // musicindex ADR 0165 R-SELECT-6 items 3 and 4.
    @Test fun playLoadsAStoppedTypedStationAgainWithItsSelectedStream() {
        val first = "https://stream.example/first"
        val second = "https://stream.example/second"
        val both = streams(first) + streams(second)
        val row = stationRow(both, null)
        val item = stationMediaItem(StationPlay(id = "typed", candidates = both, versions = emptyList(),
            liveValues = emptyList(), trackInfo = null, selectedBandwidth = 140_800), "Station", "en")
        assertEquals(140_800L, item.stationBandwidth())
        assertNull(launchStationItem(row, "en").stationBandwidth())
        assertFalse(stationNeedsReload(item, row, first, stopped = true))
        assertTrue(stationNeedsReload(item, row, first, stopped = true, qualityFailed = true))
        assertFalse(stationNeedsReload(item, row, first, stopped = false, qualityFailed = true))
        assertTrue(stationNeedsReload(item, row, second, stopped = true))
        assertFalse(stationNeedsReload(item, row, second, stopped = false))
        assertFalse(stationNeedsReload(item, row.copy(kind = StationKind.Feed(MediumGroup.MUSIC, "feed")), second,
            stopped = true))
        val selected = row.copy(candidates = both.reversed())
        assertTrue(stationNeedsReload(item, selected, second, stopped = false))
        val updated = item.withCandidates(both.reversed())
        assertFalse(stationNeedsReload(updated, selected, second, stopped = true))
        assertEquals(item.localConfiguration, updated.localConfiguration)
        assertEquals("Station", updated.mediaMetadata.title)
        assertTrue(stationNeedsReload(launchStationItem(row, "en"), row, first, stopped = false))
    }

    @Test fun typedStationItemGivesRelayEventAndKeepsStreamAndName() {
        val address = "https://api.musicindex.org/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w"
        val item = stationMediaItem(StationPlay(id = "typed", candidates = streams("https://stream.example/live"),
            liveValues = emptyList(), trackInfo = address, versions = emptyList(), selectedBandwidth = null), "Station", "en")
        assertTrue(isStationItem(item))
        assertEquals("https://stream.example/live", item.localConfiguration!!.uri.toString())
        assertEquals("Station", item.mediaMetadata.title)
        assertEquals(streams("https://stream.example/live"), itemCandidates(item))
        assertEquals(parseRelayEvent(address), stationRelayEvent(item))
    }

    @Test fun stationItemKeepsEachStreamAndPlaysTheFirst() {
        val candidates = streams("https://stream.example/a", "https://stream.example/b")
        val item = stationMediaItem(StationPlay(id = "feed", candidates = candidates, liveValues = emptyList(),
            trackInfo = null, versions = emptyList(), selectedBandwidth = null), "Feed", "en")
        assertEquals("https://stream.example/a", item.localConfiguration!!.uri.toString())
        assertEquals(candidates, itemCandidates(item))
    }

    @Test fun feedStationItemGivesNoRelayEventAfterMetadataChange() {
        val item = stationMediaItem(StationPlay(id = "feed", candidates = streams("https://stream.example/live"),
            liveValues = emptyList(), trackInfo = null, versions = emptyList(), selectedBandwidth = null), "Feed", "en")
        val extras = Bundle(item.mediaMetadata.extras).apply { putBoolean("shown", true) }
        val changed = item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setTitle("Song").setExtras(extras).build()).build()
        assertTrue(isStationItem(changed))
        assertNull(stationRelayEvent(changed))
        assertEquals("Feed", changed.mediaMetadata.extras!!.getString(STATION_NAME))
    }

    @Test fun liveRowKeepsStreamAndCoverWithoutTrackInfoOrRelayEvent() {
        val row = LiveTabRow(isExplicit = false, group = MediumGroup.MUSIC, status = "live", added = false, id = "item", section = LiveTabSection.LIVE_NOW,
            feedGuid = "feed", title = "Live show", feedTitle = "Feed", imageUrl = "https://image.example/cover.jpg", scheduledStart = null, scheduledEnd = null,
            streamUrl = "https://stream.example/live", candidates = streams("https://stream.example/live"),
                liveValues = emptyList(), showsLiveDot = true, canPlay = true, versions = emptyList())
        val item = liveRowMediaItem(row, "en")
        assertEquals("live:item", item.mediaId)
        assertEquals(row.streamUrl, item.localConfiguration!!.uri.toString())
        assertEquals(row.title, item.mediaMetadata.title)
        assertEquals(row.imageUrl, item.mediaMetadata.artworkUri.toString())
        assertTrue(isStationItem(item))
        assertFalse(item.mediaMetadata.extras!!.containsKey(TRACK_INFO))
        assertNull(stationRelayEvent(item))
        assertTrue(stationLiveValues(item).isEmpty())
        assertFalse(item.mediaMetadata.extras!!.containsKey(LIVE_VALUE_URIS))
    }

    @Test fun liveRowGivesItsFeedGuidAndGroupToTheShowSource() {
        val row = LiveTabRow(isExplicit = false, group = MediumGroup.PODCAST, status = "live", added = false, id = "item", section = LiveTabSection.LIVE_NOW,
            feedGuid = "feed", title = "Live show", feedTitle = "Feed", imageUrl = null, scheduledStart = null, scheduledEnd = null,
            streamUrl = "https://stream.example/live", candidates = streams("https://stream.example/live"),
                liveValues = emptyList(), showsLiveDot = true, canPlay = true, versions = emptyList())
        val source = playingShowSource(liveRowMediaItem(row, "en"))
        assertEquals("feed", source.liveFeedGuid)
        assertEquals(MediumGroup.PODCAST, source.liveGroup)
        assertEquals("Feed", source.liveItemTitle)
        val station = stationMediaItem(StationPlay(id = "station", candidates = streams("https://stream.example/live"),
            liveValues = emptyList(), trackInfo = null, versions = emptyList(), selectedBandwidth = null), "Radio", "en")
        assertNull(playingShowSource(station).liveFeedGuid)
    }

    @Test fun stationAndLiveRowKeepLiveValuesInFeedSequence() {
        val values = listOf(
            LiveValueTag("https://relay.example.org/event?event_id=abc", "socket.io"),
            LiveValueTag("https://relay.example.org/v1/liveitems/abc", "musicindex"))
        val station = stationMediaItem(StationPlay(id = "feed", candidates = streams("https://stream.example/live"),
            liveValues = values, trackInfo = null, versions = emptyList(), selectedBandwidth = null), "Feed", "en")
        val row = LiveTabRow(isExplicit = false, group = MediumGroup.MUSIC, status = "live", added = false, id = "item", section = LiveTabSection.LIVE_NOW,
            feedGuid = "feed", title = "Live show", feedTitle = "Feed", imageUrl = null, scheduledStart = null,
                scheduledEnd = null, streamUrl = "https://stream.example/live",
                candidates = streams("https://stream.example/live"), liveValues = values, showsLiveDot = true, canPlay = true,
                versions = emptyList())
        listOf(station, liveRowMediaItem(row, "en")).forEach { item ->
            assertEquals(values, stationLiveValues(item))
            val changed = item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setTitle("Song").build()).build()
            assertEquals(values, stationLiveValues(changed))
        }
    }

    @Test fun missingAndUnequalListsGiveNoLiveValues() {
        val item = stationMediaItem(StationPlay(id = "feed", candidates = streams("https://stream.example/live"),
            liveValues = emptyList(), trackInfo = null, versions = emptyList(), selectedBandwidth = null), "Feed", "en")
        assertEquals(emptyList<LiveValueTag>(), stationLiveValues(item))
        assertFalse(item.mediaMetadata.extras!!.containsKey(LIVE_VALUE_URIS))
        assertFalse(item.mediaMetadata.extras!!.containsKey(LIVE_VALUE_PROTOCOLS))
        listOf(
            Bundle().apply { putStringArrayList(LIVE_VALUE_URIS, arrayListOf("uri")) },
            Bundle().apply { putStringArrayList(LIVE_VALUE_PROTOCOLS, arrayListOf("protocol")) },
            Bundle().apply {
                putStringArrayList(LIVE_VALUE_URIS, arrayListOf("uri"))
                putStringArrayList(LIVE_VALUE_PROTOCOLS, arrayListOf("one", "two"))
            },
        ).forEach { extras ->
            val changed = item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
            assertTrue(stationLiveValues(changed).isEmpty())
        }
    }

    @Test fun emptyOrRefusedAddressGivesNoRelayEvent() {
        listOf("", "not an address").forEach { address ->
            val item = stationMediaItem(StationPlay(id = "typed", candidates = streams("https://stream.example/live"),
                liveValues = emptyList(), trackInfo = address, versions = emptyList(), selectedBandwidth = null), "Station", "en")
            assertNull(address, stationRelayEvent(item))
        }
    }
}
