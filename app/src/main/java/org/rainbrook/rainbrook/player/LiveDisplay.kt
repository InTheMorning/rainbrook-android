package org.rainbrook.rainbrook.player

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.coverExtras
import org.rainbrook.rainbrook.cover.keyCoverSource
import uniffi.musicindex_ffi.HlsWindow
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.RelayArtwork
import uniffi.musicindex_ffi.RelayEvent
import uniffi.musicindex_ffi.RelayValuePayload
import uniffi.musicindex_ffi.StationIdentity
import uniffi.musicindex_ffi.TrackLines
import uniffi.musicindex_ffi.TransportSource
import uniffi.musicindex_ffi.relayArtworkUrl
import uniffi.musicindex_ffi.stationIdentity
import uniffi.musicindex_ffi.stationIdentityArtwork
import uniffi.musicindex_ffi.trackLinesNowPlayingArtist
import uniffi.musicindex_ffi.trackLinesWithStation

internal class StationIdentityState {
    var event: RelayEvent? = null
        private set
    var identity: StationIdentity? = null
        private set

    fun selectEvent(event: RelayEvent?) {
        if (this.event == event) return
        this.event = event
        identity = null
    }

    fun accept(payload: RelayValuePayload) {
        stationIdentity(payload)?.let { identity = it }
    }
}

private const val DISPLAY_ARTIST = "org.rainbrook.rainbrook.DISPLAY_ARTIST"
private const val DISPLAY_ALBUM = "org.rainbrook.rainbrook.DISPLAY_ALBUM"

internal fun MediaMetadata.displayArtist(): String? {
    val extras = extras
    return if (extras?.containsKey(DISPLAY_ARTIST) == true) extras.getString(DISPLAY_ARTIST)
        else artist?.toString()?.ifEmpty { null }
}

/** Media3 keeps the ID3 album of the stream when the item has no album, so the extras give the album of the lines. */
internal fun MediaMetadata.displayAlbum(): String? = extras?.getString(DISPLAY_ALBUM)

internal fun liveDisplayMetadata(
    lines: TrackLines, artworkUrl: String?, coverSource: CoverSource, extras: Bundle, language: String,
): MediaMetadata = MediaMetadata.Builder()
    .setTitle(lines.title)
    .setArtist(trackLinesNowPlayingArtist(lines, language))
    .setAlbumTitle(lines.album)
    .setArtworkUri(artworkUrl?.toUri())
    .setExtras(Bundle(extras).apply {
        putAll(coverExtras(coverSource))
        putString(DISPLAY_ARTIST, lines.artist)
        putString(DISPLAY_ALBUM, lines.album)
    })
    .build()

internal fun streamDisplayMetadata(
    fallbackTitle: String,
    liveItem: LiveTabRow?,
    track: TrackLines?,
    valueEnded: Boolean,
    station: StationIdentity?,
    event: RelayEvent?,
    extras: Bundle,
    language: String,
): MediaMetadata {
    val lines = when {
        liveItem == null -> trackLinesWithStation(track, station, valueEnded, fallbackTitle)
        track != null && !valueEnded -> track
        else -> {
            val liveLines = TrackLines(liveItem.title, liveItem.feedTitle, null, null, null)
            return liveDisplayMetadata(liveLines, liveItem.imageUrl, keyCoverSource(liveItem.feedGuid), extras, language)
        }
    }
    val artwork = lines.artwork ?: station?.takeIf { liveItem == null }?.let(::stationIdentityArtwork)
    val artworkUrl = when (artwork) {
        is RelayArtwork.Url -> artwork.url
        is RelayArtwork.Relay -> event?.let { relayArtworkUrl(it, artwork.sha256) }
        null -> null
    }
    // Rainbrook ADR 0028 rule 5. The cover of a live item takes the place of the station image, as on the iPhone.
    if (liveItem != null && artworkUrl == null) {
        return liveDisplayMetadata(lines, liveItem.imageUrl, keyCoverSource(liveItem.feedGuid), extras, language)
    }
    return liveDisplayMetadata(lines, artworkUrl, CoverSource.Relay, extras, language)
}

/**
 * Tells if the item is an HLS stream. Media3 also reports an Icecast stream as live, so that flag alone is not
 * sufficient. The service sets the live offset of an HLS item before the window is known.
 */
internal fun isHlsItem(player: Player): Boolean = transportSource(player) == TransportSource.HLS_STATION ||
    (player.currentMediaItem?.liveConfiguration?.targetOffsetMs ?: C.TIME_UNSET) != C.TIME_UNSET

internal fun atLiveOffset(isHls: Boolean, window: HlsWindow?, position: Double?): Boolean =
    !isHls || (window != null && position != null && position.isFinite() &&
        window.distanceBehind(position) <= window.effectiveOffset())
