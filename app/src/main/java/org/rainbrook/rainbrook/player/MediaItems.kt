@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import android.os.Bundle
import android.net.Uri
import uniffi.musicindex_ffi.EpisodeSongDisplay
import uniffi.musicindex_ffi.LiveValueTag
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.LiveTabSection
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.StationKind
import uniffi.musicindex_ffi.StationPlay
import uniffi.musicindex_ffi.StationRow
import uniffi.musicindex_ffi.RelayEvent
import uniffi.musicindex_ffi.RelayParseException
import uniffi.musicindex_ffi.parseRelayEvent
import org.rainbrook.rainbrook.PlaybackStream
import org.rainbrook.rainbrook.boost.PlayingShowSource
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.coverExtras
import org.rainbrook.rainbrook.cover.coverSource
import org.rainbrook.rainbrook.cover.keyCoverSource
import uniffi.musicindex_ffi.PlayBlock
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.TrackLines
import uniffi.musicindex_ffi.trackLinesDefaultNowPlayingArtist

/** The address to play first and the candidates of one item. A downloaded file has no candidates. */
data class ItemSource(val uri: String, val candidates: List<MediaCandidate>, val block: PlayBlock? = null)

/** The item starts at the first playable source of the crate sequence (musicindex ADR 0150 R-SOURCEORDER-1). */
fun streamSource(candidates: List<MediaCandidate>, fallback: String): ItemSource =
    ItemSource(firstSource(playableCandidates(candidates)) ?: fallback, candidates)

internal fun streamMediaItem(item: MediaItem, stream: PlaybackStream, bufferSeconds: Int): MediaItem {
    // A fixed playback speed keeps the player from moving back to the target offset after a stall.
    val liveConfiguration = if (stream.isHls) MediaItem.LiveConfiguration.Builder()
        .setTargetOffsetMs(bufferSeconds * 1000L)
        .setMinPlaybackSpeed(1f)
        .setMaxPlaybackSpeed(1f)
        .build()
    else MediaItem.LiveConfiguration.UNSET
    return item.buildUpon()
        .setUri(stream.url)
        .setMimeType(if (stream.isHls) MimeTypes.APPLICATION_M3U8 else null)
        .setLiveConfiguration(liveConfiguration)
        .build()
}

fun queueMediaItem(item: QueueItem, source: ItemSource = streamSource(item.candidates, item.audioUrl)): MediaItem {
    val unplayable = source.block != null ||
        (source.candidates.isNotEmpty() && playableCandidates(source.candidates).isEmpty())
    val uri = if (unplayable) Uri.EMPTY else source.uri.toUri()
    return MediaItem.Builder()
        .setMediaId("queue:" + item.id)
        .setUri(uri)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist(item.artist.orEmpty())
            .setArtworkUri(item.imageUrl?.toUri())
            .setExtras(coverExtras(keyCoverSource(item.feedGuid)).apply {
                putString(QUEUE_FEED_GUID, item.feedGuid)
                putString(QUEUE_GROUP, item.group.name)
                putString(QUEUE_TRACK_GUID, item.trackGuid)
                if (unplayable) putBoolean(QUEUE_UNPLAYABLE, true)
                source.block?.let { putString(QUEUE_PLAY_BLOCK, it.name) }
                putCandidates(source.candidates)
                putVersions(item.versions)
            }).build())
        .build()
}

/**
 * The item with the lines and the cover of [song], or of the episode [item] when no song shows (Rainbrook ADR 0035
 * §The songs of an episode). The source and the queue identity do not change. Null means that nothing changes.
 */
internal fun MediaItem.withEpisodeSong(item: QueueItem, hasSongs: Boolean, song: EpisodeSongDisplay?): MediaItem? {
    val image = song?.imageUrl
    val title = song?.title ?: item.title
    // A song with no artist has no artist line.
    val artist = (if (song == null) item.artist else song.artist).orEmpty()
    val artwork = (image ?: item.imageUrl)?.toUri()
    // A song image is an address of the index.
    val cover = if (image != null) CoverSource.Index else keyCoverSource(item.feedGuid)
    val current = mediaMetadata
    if (current.title?.toString() == title && current.artist?.toString() == artist && current.artworkUri == artwork &&
        current.coverSource() == cover && hasEpisodeSongs() == hasSongs) return null
    val extras = Bundle(current.extras ?: Bundle.EMPTY).apply {
        putAll(coverExtras(cover))
        putBoolean(QUEUE_HAS_SONGS, hasSongs)
    }
    // A change of only the extras gives no player event. The media type changes with the songs value.
    val type = if (hasSongs) MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE else null
    return buildUpon().setMediaMetadata(current.buildUpon().setTitle(title).setArtist(artist).setArtworkUri(artwork)
        .setMediaType(type).setExtras(extras).build()).build()
}

internal fun MediaItem.hasEpisodeSongs(): Boolean =
    mediaId.startsWith("queue:") && mediaMetadata.extras?.getBoolean(QUEUE_HAS_SONGS) == true

/** The title of the queue item that plays. The metadata can show a song of it. */
internal fun queueItemTitle(mediaId: String?, item: QueueItem?): String? =
    item?.takeIf { mediaId == "queue:" + it.id }?.title

private const val QUEUE_HAS_SONGS = "org.rainbrook.rainbrook.QUEUE_HAS_SONGS"
private const val QUEUE_FEED_GUID = "org.rainbrook.rainbrook.QUEUE_FEED_GUID"
private const val QUEUE_GROUP = "org.rainbrook.rainbrook.QUEUE_GROUP"
private const val QUEUE_TRACK_GUID = "org.rainbrook.rainbrook.QUEUE_TRACK_GUID"
private const val QUEUE_UNPLAYABLE = "org.rainbrook.rainbrook.QUEUE_UNPLAYABLE"

internal fun MediaItem.queueFeedGuid(): String? =
    mediaMetadata.extras?.getString(QUEUE_FEED_GUID)?.takeIf { it.isNotBlank() }

internal fun MediaItem.queueGroup(): MediumGroup {
    val name = mediaMetadata.extras?.getString(QUEUE_GROUP)
    return MediumGroup.entries.firstOrNull { it.name == name } ?: MediumGroup.MUSIC
}

internal fun MediaItem.isUnplayableQueueItem(): Boolean =
    mediaId.startsWith("queue:") && mediaMetadata.extras?.getBoolean(QUEUE_UNPLAYABLE) == true

private const val QUEUE_PLAY_BLOCK = "org.rainbrook.rainbrook.QUEUE_PLAY_BLOCK"

internal fun MediaItem.queuePlayBlock(): PlayBlock? =
    mediaMetadata.extras?.getString(QUEUE_PLAY_BLOCK)?.let { name -> PlayBlock.entries.find { it.name == name } }

internal const val TRIAL_SOURCE_URI = "org.rainbrook.rainbrook.TRIAL_SOURCE_URI"
internal const val TRIAL_SOURCE_MIME_TYPE = "org.rainbrook.rainbrook.TRIAL_SOURCE_MIME_TYPE"

internal fun MediaItem.withTrialSource(url: String, mimeType: String?): MediaItem {
    val item = buildUpon().setUri(url).setMimeType(mimeType)
    if (mediaId.startsWith("queue:")) {
        val extras = (mediaMetadata.extras?.let(::Bundle) ?: Bundle()).apply {
            remove(QUEUE_UNPLAYABLE)
            putString(TRIAL_SOURCE_URI, url)
            putString(TRIAL_SOURCE_MIME_TYPE, mimeType)
        }
        item.setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build())
    }
    return item.build()
}

internal fun MediaItem.queueTrackGuid(): String? =
    mediaMetadata.extras?.getString(QUEUE_TRACK_GUID)?.takeIf { mediaId.startsWith("queue:") && it.isNotBlank() }

const val STATION_ITEM = "org.rainbrook.rainbrook.STATION_ITEM"
const val STATION_NAME = "org.rainbrook.rainbrook.STATION_NAME"
private const val STATION_BANDWIDTH = "org.rainbrook.rainbrook.STATION_BANDWIDTH"
const val TRACK_INFO = "org.rainbrook.rainbrook.TRACK_INFO"
const val LIVE_FEED_TITLE = "org.rainbrook.rainbrook.LIVE_FEED_TITLE"
const val LIVE_FEED_GUID = "org.rainbrook.rainbrook.LIVE_FEED_GUID"
const val LIVE_GROUP = "org.rainbrook.rainbrook.LIVE_GROUP"
private const val LIVE_EXPLICIT = "org.rainbrook.rainbrook.LIVE_EXPLICIT"
private const val LIVE_IMAGE = "org.rainbrook.rainbrook.LIVE_IMAGE"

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
fun stationMediaItem(play: StationPlay, name: String, language: String): MediaItem {
    val first = streamSource(play.candidates, play.candidates.firstOrNull()?.sources?.firstOrNull().orEmpty()).uri
    return MediaItem.Builder()
    .setMediaId(play.id)
    .setUri(first)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(first.toUri()).build())
    .setMediaMetadata(MediaMetadata.Builder().setTitle(name).setArtist(trackLinesDefaultNowPlayingArtist(language)).setExtras(Bundle().apply {
        putBoolean(STATION_ITEM, true)
        putString(STATION_NAME, name)
        play.selectedBandwidth?.let { putLong(STATION_BANDWIDTH, it) }
        putCandidates(play.candidates)
        putVersions(play.versions)
        putString(TRACK_INFO, play.trackInfo)
        putLiveValues(play.liveValues)
    }).build())
    .build()
}

fun isStationItem(item: MediaItem?): Boolean = item?.mediaMetadata?.extras?.getBoolean(STATION_ITEM) == true

internal fun MediaItem.stationBandwidth(): Long? =
    mediaMetadata.extras?.takeIf { it.containsKey(STATION_BANDWIDTH) }?.getLong(STATION_BANDWIDTH)

/**
 * The show source of the media item that plays (musicindex ADR 0146 R-BOOSTSONG-2 item 1): the feed title of a live
 * item, or the ID and the name of a station. A queue item has neither.
 */
fun playingShowSource(item: MediaItem?): PlayingShowSource {
    val extras = item?.takeIf(::isStationItem)?.mediaMetadata?.extras
        ?: return PlayingShowSource()
    return if (item.mediaId.startsWith("live:")) {
        PlayingShowSource(liveItemTitle = extras.getString(LIVE_FEED_TITLE),
            liveFeedGuid = extras.getString(LIVE_FEED_GUID)?.takeIf { it.isNotEmpty() },
            liveGroup = extras.getString(LIVE_GROUP)?.let { name ->
                uniffi.musicindex_ffi.MediumGroup.entries.firstOrNull { it.name == name } })
    } else {
        PlayingShowSource(stationId = item.mediaId, stationName = extras.getString(STATION_NAME))
    }
}

/** An empty address or an address that the crate refuses gives no relay event, so the lines come from the ICY text. */
fun stationRelayEvent(item: MediaItem): RelayEvent? = item.mediaMetadata.extras?.getString(TRACK_INFO)
    ?.takeIf { it.isNotBlank() }
    ?.let { address -> try { parseRelayEvent(address) } catch (_: RelayParseException) { null } }

fun liveRowMediaItem(row: LiveTabRow, language: String): MediaItem {
    val first = streamSource(row.candidates, requireNotNull(row.streamUrl)).uri
    return MediaItem.Builder()
    .setMediaId("live:" + row.id)
    .setUri(first)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(first.toUri()).build())
    .setMediaMetadata(liveDisplayMetadata(
        TrackLines(row.title, row.feedTitle, null, null, null), row.imageUrl, keyCoverSource(row.feedGuid),
        Bundle().apply {
            putBoolean(STATION_ITEM, true)
            putString(STATION_NAME, row.title)
            putString(LIVE_FEED_TITLE, row.feedTitle)
            putString(LIVE_FEED_GUID, row.feedGuid)
            putString(LIVE_GROUP, row.group.name)
            putString(LIVE_IMAGE, row.imageUrl)
            putLiveValues(row.liveValues)
            putCandidates(row.candidates)
            putVersions(row.versions)
            putBoolean(LIVE_EXPLICIT, row.isExplicit)
        }, language))
    .build()
}

/** Gives the live item fields that stay with the media item when the shown lines change. */
internal fun MediaItem.liveDisplayRow(): LiveTabRow? {
    if (!isStationItem(this) || !mediaId.startsWith("live:")) return null
    val extras = mediaMetadata.extras ?: return null
    val group = MediumGroup.entries.find { it.name == extras.getString(LIVE_GROUP) } ?: return null
    return LiveTabRow(
        group = group, status = "", added = false, id = mediaId.removePrefix("live:"),
        section = LiveTabSection.LIVE_NOW, feedGuid = extras.getString(LIVE_FEED_GUID).orEmpty(),
        title = extras.getString(STATION_NAME).orEmpty(), feedTitle = extras.getString(LIVE_FEED_TITLE),
        imageUrl = extras.getString(LIVE_IMAGE), scheduledStart = null, scheduledEnd = null,
        streamUrl = null, candidates = storedCandidates(this), versions = storedVersions(this), liveValues = stationLiveValues(this),
        showsLiveDot = false, canPlay = false, isExplicit = extras.getBoolean(LIVE_EXPLICIT),
    )
}

const val LAUNCH_ITEM = "org.rainbrook.rainbrook.LAUNCH_ITEM"

/**
 * The stored station that the app shows at its start, with no playback (Rainbrook ADR 0034 §Persistence).
 * The play control starts it through the station list, as for a station that the listener selects.
 */
fun launchStationItem(row: StationRow, language: String): MediaItem {
    val item = stationMediaItem(StationPlay(id = row.id, candidates = row.candidates, versions = row.versions,
        liveValues = row.liveValues, trackInfo = row.trackInfo, selectedBandwidth = null), row.name, language)
    val extras = Bundle(item.mediaMetadata.extras).apply { putBoolean(LAUNCH_ITEM, true) }
    return item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

fun isLaunchItem(item: MediaItem?): Boolean = item?.mediaMetadata?.extras?.getBoolean(LAUNCH_ITEM) == true

internal fun stationKey(item: MediaItem): List<String?> = listOf(item.mediaId,
    item.requestMetadata.mediaUri?.toString(), item.mediaMetadata.extras?.getString(TRACK_INFO)) +
    stationLiveValues(item).flatMap { listOf(it.uri, it.protocol) }

internal fun loadedStation(item: MediaItem?, rows: List<StationRow>) =
    item?.takeIf { isStationItem(it) && !it.mediaId.startsWith("live:") }?.let { station ->
        rows.find { it.id == station.mediaId }
    }

/**
 * Tells if Play must load the station again: the candidates changed, or a typed station stopped on a stream that is
 * not its selected stream (musicindex ADR 0165 R-SELECT-6 items 3 and 4). [currentUrl] is the source that played last.
 */
internal fun stationNeedsReload(item: MediaItem, row: StationRow, currentUrl: String?, stopped: Boolean,
    qualityFailed: Boolean = false): Boolean {
    val candidates = playableCandidates(row.candidates)
    if (isLaunchItem(item) || itemCandidates(item) != candidates) return true
    return row.kind == StationKind.Typed && stopped &&
        (qualityFailed || (currentUrl != null && currentUrl != firstSource(candidates)))
}

/** The item keeps the sequence with the selected stream first, so the next Play does not load it again. */
internal fun MediaItem.withCandidates(candidates: List<MediaCandidate>): MediaItem {
    val extras = Bundle(mediaMetadata.extras ?: Bundle.EMPTY).apply { putCandidates(candidates) }
    return buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

internal fun refreshStationItem(item: MediaItem, row: StationRow): MediaItem {
    val metadata = item.mediaMetadata
    val old = metadata.extras
    val refreshValues = row.kind == StationKind.Typed || itemCandidates(item) == playableCandidates(row.candidates)
    val valuesUnchanged = !refreshValues ||
        (old?.getString(TRACK_INFO) == row.trackInfo && stationLiveValues(item) == row.liveValues)
    if (old?.getString(STATION_NAME) == row.name && valuesUnchanged) return item

    val extras = Bundle(old).apply {
        putString(STATION_NAME, row.name)
        if (refreshValues) {
            putString(TRACK_INFO, row.trackInfo)
            remove(LIVE_VALUE_URIS)
            remove(LIVE_VALUE_PROTOCOLS)
            putLiveValues(row.liveValues)
        }
    }
    val updated = metadata.buildUpon().setExtras(extras)
    if (metadata.title == old?.getString(STATION_NAME)) updated.setTitle(row.name)
    return item.buildUpon().setMediaMetadata(updated.build()).build()
}

internal fun syncLoadedStation(player: Player, rows: List<StationRow>, removedSelected: Boolean,
    beforeStop: () -> Unit): MediaItem? {
    val item = player.currentMediaItem ?: return null
    val row = loadedStation(item, rows)
    val removedLoaded = isStationItem(item) && !item.mediaId.startsWith("live:") && row == null
    if (removedLoaded || removedSelected) {
        beforeStop()
        player.pause()
        player.stop()
        if (removedLoaded) player.clearMediaItems()
        return null
    }
    val updated = row?.let { refreshStationItem(item, it) }?.takeUnless { it === item } ?: return null
    player.replaceMediaItem(player.currentMediaItemIndex, updated)
    return updated
}
