@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import android.os.Bundle
import uniffi.musicindex_ffi.LiveValueTag
import uniffi.musicindex_ffi.StationPlay
import uniffi.musicindex_ffi.RelayEvent
import uniffi.musicindex_ffi.RelayParseException
import uniffi.musicindex_ffi.parseRelayEvent
import org.rainbrook.rainbrook.boost.PlayingShowSource
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.coverExtras
import uniffi.musicindex_ffi.QueueItem

fun queueMediaItem(item: QueueItem, source: String = item.audioUrl): MediaItem = MediaItem.Builder()
    .setMediaId("queue:" + item.id)
    .setUri(source)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(source.toUri()).build())
    .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist(item.artist.orEmpty())
        .setArtworkUri(item.imageUrl?.toUri()).setExtras(coverExtras(CoverSource.Index)).build())
    .build()

const val STATION_ITEM = "org.rainbrook.rainbrook.STATION_ITEM"
const val STATION_NAME = "org.rainbrook.rainbrook.STATION_NAME"
const val TRACK_INFO = "org.rainbrook.rainbrook.TRACK_INFO"
const val LIVE_FEED_TITLE = "org.rainbrook.rainbrook.LIVE_FEED_TITLE"

const val LIVE_VALUE_URIS = "org.rainbrook.rainbrook.LIVE_VALUE_URIS"
const val LIVE_VALUE_PROTOCOLS = "org.rainbrook.rainbrook.LIVE_VALUE_PROTOCOLS"

private fun Bundle.putLiveValues(values: List<LiveValueTag>) {
    if (values.isEmpty()) return
    putStringArrayList(LIVE_VALUE_URIS, ArrayList(values.map { it.uri }))
    putStringArrayList(LIVE_VALUE_PROTOCOLS, ArrayList(values.map { it.protocol }))
}

fun stationLiveValues(item: MediaItem): List<LiveValueTag> {
    val extras = item.mediaMetadata.extras ?: return emptyList()
    val uris = extras.getStringArrayList(LIVE_VALUE_URIS) ?: return emptyList()
    val protocols = extras.getStringArrayList(LIVE_VALUE_PROTOCOLS) ?: return emptyList()
    if (uris.size != protocols.size) return emptyList()
    return uris.zip(protocols) { uri, protocol -> LiveValueTag(uri, protocol) }
}

/**
 * The item starts at the first source of the crate sequence. The service steps to the next source after a failure
 * (musicindex ADR 0150 R-SOURCEORDER-2).
 */
fun stationMediaItem(play: StationPlay, name: String): MediaItem {
    val first = firstSource(stationCandidates(play.streams)) ?: play.streams.first()
    return MediaItem.Builder()
    .setMediaId(play.id)
    .setUri(first)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(first.toUri()).build())
    .setMediaMetadata(MediaMetadata.Builder().setTitle(name).setArtist("Rainbrook").setExtras(Bundle().apply {
        putBoolean(STATION_ITEM, true)
        putString(STATION_NAME, name)
        putStringArrayList(MEDIA_SOURCES, ArrayList(play.streams))
        putString(TRACK_INFO, play.trackInfo)
        putLiveValues(play.liveValues)
    }).build())
    .build()
}

fun isStationItem(item: MediaItem?): Boolean = item?.mediaMetadata?.extras?.getBoolean(STATION_ITEM) == true

/**
 * The show source of the media item that plays (musicindex ADR 0146 R-BOOSTSONG-2 item 1): the feed title of a live
 * item, or the ID and the name of a station. A queue item has neither.
 */
fun playingShowSource(item: MediaItem?): PlayingShowSource {
    val extras = item?.takeIf(::isStationItem)?.mediaMetadata?.extras
        ?: return PlayingShowSource()
    return if (item.mediaId.startsWith("live:")) {
        PlayingShowSource(liveItemTitle = extras.getString(LIVE_FEED_TITLE))
    } else {
        PlayingShowSource(stationId = item.mediaId, stationName = extras.getString(STATION_NAME))
    }
}

/** An empty address or an address that the crate refuses gives no relay event, so the lines come from the ICY text. */
fun stationRelayEvent(item: MediaItem): RelayEvent? = item.mediaMetadata.extras?.getString(TRACK_INFO)
    ?.takeIf { it.isNotBlank() }
    ?.let { address -> try { parseRelayEvent(address) } catch (_: RelayParseException) { null } }

fun liveRowMediaItem(row: uniffi.musicindex_ffi.LiveTabRow): MediaItem = MediaItem.Builder()
    .setMediaId("live:" + row.id)
    .setUri(requireNotNull(row.streamUrl))
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(requireNotNull(row.streamUrl).toUri()).build())
    .setMediaMetadata(MediaMetadata.Builder().setTitle(row.title).setArtist(row.feedTitle)
        .setArtworkUri(row.imageUrl?.toUri()).setExtras(coverExtras(CoverSource.Index).apply {
            putBoolean(STATION_ITEM, true)
            putString(STATION_NAME, row.title)
            putString(LIVE_FEED_TITLE, row.feedTitle)
            putLiveValues(row.liveValues)
        }).build())
    .build()

const val LAUNCH_ITEM = "org.rainbrook.rainbrook.LAUNCH_ITEM"

/**
 * The stored station that the app shows at its start, with no playback (Rainbrook ADR 0034 §Persistence).
 * The play control starts it through the station list, as for a station that the listener selects.
 */
fun launchStationItem(row: uniffi.musicindex_ffi.StationRow): MediaItem {
    val item = stationMediaItem(StationPlay(row.id, row.streams, row.liveValues, row.trackInfo), row.name)
    val extras = Bundle(item.mediaMetadata.extras).apply { putBoolean(LAUNCH_ITEM, true) }
    return item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

fun isLaunchItem(item: MediaItem?): Boolean = item?.mediaMetadata?.extras?.getBoolean(LAUNCH_ITEM) == true
