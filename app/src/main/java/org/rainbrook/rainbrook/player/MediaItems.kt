@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.rainbrook.rainbrook.Station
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

fun stationMediaItem(station: Station): MediaItem = MediaItem.Builder()
    .setMediaId(station.id)
    .setMediaMetadata(MediaMetadata.Builder().setTitle(station.name).setArtist("Rainbrook").build())
    .build()
