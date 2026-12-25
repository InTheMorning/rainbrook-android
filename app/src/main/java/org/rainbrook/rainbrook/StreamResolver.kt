package org.rainbrook.rainbrook

import java.net.URI
import androidx.annotation.MainThread
import uniffi.musicindex_ffi.HlsVariant
import uniffi.musicindex_ffi.Quality
import uniffi.musicindex_ffi.StreamException
import uniffi.musicindex_ffi.hlsMasterVariants

/**
 * The stream that the player plays.
 *
 * @property maximumBitrate the maximum bitrate of the track selection, or null for no maximum.
 */
data class PlaybackStream(
    val url: String,
    val isHls: Boolean,
    val maximumBitrate: Int?,
    val variants: List<HlsVariant> = emptyList(),
)

/**
 * Gives the stream of a station URL. Rainbrook ADR 0020 §Stream quality owns the rules. The crate reads the master
 * playlist and selects the variant. The example is `RadioPlayer.resolveStreams`.
 */
object StreamResolver {
    /** The maximum bandwidth of the usual quality (Rainbrook ADR 0020). */
    const val MEDIUM_MAXIMUM_BANDWIDTH = 120_000L

    /**
     * Gives the stream of [url]. [masterText] is the text of [url], or null when the read failed or the response is
     * not a playlist.
     */
    @MainThread
    fun resolve(url: String, masterText: String?, quality: Quality?): PlaybackStream {
        // The crate gives no variant for a base URL that it cannot read.
        val variants = masterText?.let {
            try {
                hlsMasterVariants(it, url)
            } catch (_: StreamException) {
                null
            }
        }.orEmpty()
        quality?.playback(url, variants)?.let { playback ->
            return PlaybackStream(playback.url, isHls = true,
                maximumBitrate = playback.maximumBitrate?.toMedia3Bitrate(), variants = variants)
        }
        // A playlist with no variants can be the media playlist. A failed read of an .m3u8 address is still HLS.
        val path = runCatching { URI(url).path }.getOrNull().orEmpty()
        return PlaybackStream(
            url,
            isHls = masterText != null || path.lowercase().endsWith(".m3u8"),
            maximumBitrate = MEDIUM_MAXIMUM_BANDWIDTH.toInt(),
            variants = variants,
        )
    }

    private fun Long.toMedia3Bitrate(): Int = coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}
