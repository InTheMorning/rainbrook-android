package org.rainbrook.rainbrook.player

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import org.json.JSONArray
import org.json.JSONObject
import uniffi.musicindex_ffi.ItemMedia
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.MediaCandidateKind
import uniffi.musicindex_ffi.MediaEnclosureInput
import uniffi.musicindex_ffi.SourceAction
import uniffi.musicindex_ffi.SourceFailure
import uniffi.musicindex_ffi.SourceInput
import uniffi.musicindex_ffi.SourceTrial
import uniffi.musicindex_ffi.filterCandidates
import uniffi.musicindex_ffi.mediaCandidates

internal val HLS_MIME_TYPES = listOf(
    "application/vnd.apple.mpegurl", "application/x-mpegurl", "audio/mpegurl", "audio/x-mpegurl",
)

/**
 * The MIME types that Media3 plays in this app. This list is a fact of the platform, so the app keeps it and gives it
 * to the crate (musicindex ADR 0150 R-SOURCEORDER-3 item 5). A candidate with no MIME type keeps its position.
 */
val PLAYABLE_TYPES = listOf(
    "audio/mpeg", "audio/mp3", "audio/mp4", "audio/x-m4a", "audio/aac", "audio/aacp", "audio/ogg", "audio/opus",
    "audio/flac", "audio/x-flac", "audio/wav", "audio/x-wav", "audio/webm", "application/ogg", "video/mp4",
) + HLS_MIME_TYPES

/** The media candidates of an item, as JSON text in the extras of the media item. */
const val MEDIA_CANDIDATES = "org.rainbrook.rainbrook.MEDIA_CANDIDATES"

private const val MEDIA_VERSIONS = "org.rainbrook.rainbrook.MEDIA_VERSIONS"

fun Bundle.putCandidates(candidates: List<MediaCandidate>) = putMedia(MEDIA_CANDIDATES, candidates)

fun Bundle.putVersions(versions: List<MediaCandidate>) = putMedia(MEDIA_VERSIONS, versions)

private fun Bundle.putMedia(key: String, candidates: List<MediaCandidate>) {
    if (candidates.isEmpty()) return
    putString(key, JSONArray(candidates.map { candidate ->
        JSONObject().put("kind", candidate.kind.name).put("mimeType", candidate.mimeType ?: JSONObject.NULL)
            .put("sources", JSONArray(candidate.sources)).put("title", candidate.title)
            .put("bitrate", candidate.bitrate).put("height", candidate.height).put("lang", candidate.lang)
            .put("codecs", candidate.codecs).put("rel", candidate.rel)
    }).toString())
}

internal fun storedCandidates(item: MediaItem): List<MediaCandidate> = storedMedia(item, MEDIA_CANDIDATES)

internal fun storedVersions(item: MediaItem): List<MediaCandidate> = storedMedia(item, MEDIA_VERSIONS)

private fun storedMedia(item: MediaItem, key: String): List<MediaCandidate> {
    val text = item.mediaMetadata.extras?.getString(key) ?: return emptyList()
    val array = JSONArray(text)
    return List(array.length()) { index ->
        val json = array.getJSONObject(index)
        val sources = json.getJSONArray("sources")
        MediaCandidate(
            kind = MediaCandidateKind.valueOf(json.getString("kind")),
            mimeType = json.opt("mimeType") as? String,
            sources = List(sources.length()) { sources.getString(it) },
            title = json.opt("title") as? String,
            bitrate = (json.opt("bitrate") as? Number)?.toLong(),
            height = (json.opt("height") as? Number)?.toLong(),
            lang = json.opt("lang") as? String,
            codecs = json.opt("codecs") as? String,
            rel = json.opt("rel") as? String,
        )
    }
}

/** Gives the candidates that Media3 can play, in the sequence of the crate (R-SOURCEORDER-1 and R-SOURCEORDER-3). */
fun playableCandidates(candidates: List<MediaCandidate>): List<MediaCandidate> =
    filterCandidates(candidates, PLAYABLE_TYPES)

/**
 * Gives the playable candidates of a media item. An item with no stored candidates, such as a downloaded file, has one
 * address, so the crate makes one enclosure with no MIME type from it.
 */
fun itemCandidates(item: MediaItem): List<MediaCandidate> {
    storedCandidates(item).takeIf { it.isNotEmpty() }?.let { return playableCandidates(it) }
    val url = (item.requestMetadata.mediaUri ?: item.localConfiguration?.uri)?.toString() ?: return emptyList()
    return mediaCandidates(ItemMedia(MediaEnclosureInput(url, null), emptyList()), null)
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
 * Tells if the wait for the first audio runs. A suppressed player, for example during a call, gets no audio
 * (musicindex ADR 0150 R-SOURCEORDER-2).
 */
fun audioWaitNeeded(playWhenReady: Boolean, isPlaying: Boolean, playedPhase: Boolean, suppressed: Boolean): Boolean =
    playWhenReady && !isPlaying && !playedPhase && !suppressed

/**
 * Steps through the sources of one media item (musicindex ADR 0150 R-SOURCEORDER-2).
 * Each step gives the next action of the crate.
 */
class SourceOrder(val mediaId: String, candidates: List<MediaCandidate>, currentUrl: String? = null) : AutoCloseable {
    private val trial = SourceTrial(candidates)
    var hasAudio = false
        private set

    /** Gives the first trial step or the step for the current URL. */
    val first: SourceAction = trial.step(SourceInput.Start).let { start ->
        if (currentUrl == null || candidates.none { currentUrl in it.sources }) return@let start
        var action = start
        while (action is SourceAction.Try && action.url != currentUrl) {
            action = trial.step(SourceInput.Failed(SourceFailure.NoAudio))
        }
        action
    }

    fun failed(failure: SourceFailure): SourceAction = trial.step(SourceInput.Failed(failure))

    fun trySameSource(): SourceAction {
        hasAudio = false
        return trial.step(SourceInput.TrySameSource)
    }

    fun audioStarted(): SourceAction {
        hasAudio = true
        return trial.step(SourceInput.AudioStarted)
    }

    /** The recovery of the player ended with no playback after the first audio (R-SOURCEORDER-2 item 4). */
    fun recoveryEnded(): SourceAction {
        hasAudio = false
        return trial.step(SourceInput.RecoveryEnded)
    }

    override fun close() = trial.close()
}

/**
 * Marks an item that changes only the source of the current play. In a call from a listener, the player reports the
 * change after that call ends, so a flag of the caller cannot identify it.
 */
private object SourceSwitch

internal fun MediaItem?.isSourceSwitch(): Boolean = this?.localConfiguration?.tag === SourceSwitch

@OptIn(UnstableApi::class)
internal fun prepareTrialSource(player: Player, item: MediaItem,
    positionMs: Long? = if (isStationItem(item)) null else player.currentPosition) {
    val next = item.buildUpon().setTag(SourceSwitch).build()
    if (positionMs == null) player.setMediaItem(next) else player.setMediaItem(next, positionMs)
    // A stopped station stays stopped. The next Play prepares it.
    if (isStationItem(item) && player.playbackState == Player.STATE_IDLE && !player.playWhenReady) return
    player.prepare()
}
