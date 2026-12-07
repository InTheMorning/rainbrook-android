package org.rainbrook.rainbrook

import java.net.URI
import uniffi.musicindex_ffi.StreamException
import uniffi.musicindex_ffi.hlsMasterVariants
import uniffi.musicindex_ffi.hlsSelectVariant

/**
 * The stream that the player plays.
 *
 * @property maximumBitrate the maximum bitrate of the track selection, or null for no maximum.
 */
data class PlaybackStream(val url: String, val isHls: Boolean, val maximumBitrate: Int?)

/**
 * Gives the stream of a station URL. Rainbrook ADR 0020 §Stream quality owns the rules. The crate reads the master
 * playlist and selects the variant. The example is `RadioPlayer.resolveStreams`.
 */
object StreamResolver {
    /** The maximum bandwidth of the Medium quality, the default of ADR 0020. The app has no quality setting. */
    const val MEDIUM_MAXIMUM_BANDWIDTH = 120_000L

    /**
     * Gives the stream of [url]. [masterText] is the text of [url], or null when the read failed or the response is
     * not a playlist.
     */
    fun resolve(url: String, masterText: String?, maximumBandwidth: Long?): PlaybackStream {
        // The crate gives no variant for a base URL that it cannot read.
        val variants = masterText?.let {
            try {
                hlsMasterVariants(it, url)
            } catch (_: StreamException) {
                null
            }
        }.orEmpty()
        hlsSelectVariant(maximumBandwidth, variants)?.let { variant ->
            // A selected variant has no other variant, so the track selection has no maximum.
            return PlaybackStream(variant.url, isHls = true, maximumBitrate = null)
        }
        // A playlist with no variants can be the media playlist. A failed read of an .m3u8 address is still HLS.
        val path = runCatching { URI(url).path }.getOrNull().orEmpty()
        return PlaybackStream(
            url,
            isHls = masterText != null || path.lowercase().endsWith(".m3u8"),
            maximumBitrate = maximumBandwidth?.toInt(),
        )
    }
}
