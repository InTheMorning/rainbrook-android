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
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.coverExtras
import uniffi.musicindex_ffi.QueueItem

fun queueMediaItem(item: QueueItem): MediaItem = MediaItem.Builder()
    .setMediaId("queue:" + item.id)
    .setUri(item.audioUrl)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(item.audioUrl.toUri()).build())
    .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist(item.artist.orEmpty())
        .setArtworkUri(item.imageUrl?.toUri()).setExtras(coverExtras(CoverSource.Index)).build())
    .build()

const val STATION_ITEM = "org.rainbrook.rainbrook.STATION_ITEM"
const val STATION_NAME = "org.rainbrook.rainbrook.STATION_NAME"
const val TRACK_INFO = "org.rainbrook.rainbrook.TRACK_INFO"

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

fun stationMediaItem(play: StationPlay, name: String): MediaItem = MediaItem.Builder()
    .setMediaId(play.id)
    .setUri(play.streams.first())
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(play.streams.first().toUri()).build())
    .setMediaMetadata(MediaMetadata.Builder().setTitle(name).setArtist("Rainbrook").setExtras(Bundle().apply {
        putBoolean(STATION_ITEM, true)
        putString(STATION_NAME, name)
        putString(TRACK_INFO, play.trackInfo)
        putLiveValues(play.liveValues)
    }).build())
    .build()

fun isStationItem(item: MediaItem?): Boolean = item?.mediaMetadata?.extras?.getBoolean(STATION_ITEM) == true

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
            putLiveValues(row.liveValues)
        }).build())
    .build()
