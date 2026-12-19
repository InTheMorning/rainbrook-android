package org.rainbrook.rainbrook.player

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import uniffi.musicindex_ffi.ItemMedia
import uniffi.musicindex_ffi.MediaAlternateInput
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.MediaEnclosureInput
import uniffi.musicindex_ffi.SourceAction
import uniffi.musicindex_ffi.SourceFailure
import uniffi.musicindex_ffi.SourceInput
import uniffi.musicindex_ffi.SourceTrial
import uniffi.musicindex_ffi.mediaCandidates

/**
 * The MIME types that Media3 plays in this app. This list is a fact of the platform, so the app keeps it and gives it
 * to the crate (musicindex ADR 0150 R-SOURCEORDER-3 item 5). A candidate with no MIME type keeps its position.
 */
val PLAYABLE_TYPES = listOf(
    "audio/mpeg", "audio/mp3", "audio/mp4", "audio/x-m4a", "audio/aac", "audio/aacp", "audio/ogg", "audio/opus",
    "audio/flac", "audio/x-flac", "audio/wav", "audio/x-wav", "audio/webm", "application/ogg", "video/mp4",
    "application/vnd.apple.mpegurl", "application/x-mpegurl", "audio/mpegurl", "audio/x-mpegurl",
)

/** The source addresses of a station, in the sequence of the station list. */
const val MEDIA_SOURCES = "org.rainbrook.rainbrook.MEDIA_SOURCES"

/**
 * Gives the candidates of [sources] in the sequence of the crate (musicindex ADR 0150 R-SOURCEORDER-1).
 * A station list gives only addresses, so the addresses are the sources of one default candidate.
 */
fun stationCandidates(sources: List<String>): List<MediaCandidate> =
    if (sources.isEmpty()) emptyList()
    else candidates(ItemMedia(null, listOf(MediaAlternateInput(null, sources, null, true))))

/** Gives the candidates of a media item. A queue item has one address, so it is an enclosure with no MIME type. */
fun itemCandidates(item: MediaItem): List<MediaCandidate> {
    item.mediaMetadata.extras?.getStringArrayList(MEDIA_SOURCES)?.takeIf { it.isNotEmpty() }
        ?.let { return stationCandidates(it) }
    val url = (item.requestMetadata.mediaUri ?: item.localConfiguration?.uri)?.toString() ?: return emptyList()
    return candidates(ItemMedia(MediaEnclosureInput(url, null), emptyList()))
}

/**
 * The pinned crate removes a candidate with no MIME type when the app gives a type list. ADR 0150 R-SOURCEORDER-3
 * item 5 keeps that candidate in its position. Until the pin has that rule, an item with no MIME type gives no list.
 * Delete this function and give [PLAYABLE_TYPES] each time when the pin keeps such a candidate.
 */
private fun candidates(item: ItemMedia): List<MediaCandidate> {
    val typed = item.enclosure?.mimeType != null || item.alternates.any { it.mimeType != null }
    return mediaCandidates(item, PLAYABLE_TYPES.takeIf { typed })
}

/** Gives the first source of the crate sequence, or null when no source can play. */
fun firstSource(candidates: List<MediaCandidate>): String? = candidates.firstOrNull()?.sources?.firstOrNull()

/**
 * Gives the source failure of a player error (musicindex ADR 0150 R-SOURCEORDER-2). An error that is not a fault of
 * the source, such as an audio output error, gives null, and the player stops as before.
 */
@OptIn(UnstableApi::class)
fun sourceFailure(error: PlaybackException): SourceFailure? {
    val response = generateSequence(error.cause) { it.cause }.filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
        .firstOrNull()
    if (response != null && response.responseCode in 0..65535) return SourceFailure.Http(response.responseCode.toUShort())
    return when (error.errorCode) {
        PlaybackException.ERROR_CODE_TIMEOUT -> SourceFailure.Transport
        in 2000..2999 -> SourceFailure.Transport
        in 3000..3999, in 4000..4999 -> SourceFailure.Undecodable
        else -> null
    }
}

/**
 * Steps through the sources of one media item until the first audio (musicindex ADR 0150 R-SOURCEORDER-2).
 * Each step gives the next action of the crate.
 */
class SourceOrder(val mediaId: String, candidates: List<MediaCandidate>) : AutoCloseable {
    private val trial = SourceTrial(candidates)

    /** The first action. A `Try` gives the source to play first. */
    val first: SourceAction = trial.step(SourceInput.Start)

    fun failed(failure: SourceFailure): SourceAction = trial.step(SourceInput.Failed(failure))

    fun audioStarted(): SourceAction = trial.step(SourceInput.AudioStarted)

    override fun close() = trial.close()
}
