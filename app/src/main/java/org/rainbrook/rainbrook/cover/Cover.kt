package org.rainbrook.rainbrook.cover

import android.content.Context
import coil3.Extras
import coil3.decode.BitmapFactoryDecoder
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import uniffi.musicindex_ffi.isPrivateKey

/** Where the address of a cover comes from. The copies of the index can hold only an [Index] cover. */
enum class CoverSource { Index, PrivateFeed, Relay }
data class Cover(val url: String, val source: CoverSource)

/** The crate tells if a feed key is the key of a private feed (Rainbrook ADR 0045). */
internal fun keyCoverSource(feedGuid: String?): CoverSource =
    if (feedGuid != null && isPrivateKey(feedGuid)) CoverSource.PrivateFeed else CoverSource.Index

/** [Playback] is the mini player, the player and the system controls. Its downloads do not wait for page covers. */
enum class CoverUse { Page, Playback }

/** The smallest fixed side that fills a view of this size. Few sides give few decodes of one cover. */
fun coverSide(pixels: Int): Int = when {
    pixels <= 192 -> 192
    pixels <= 512 -> 512
    else -> 1024
}

/** The one place that selects the address of a cover. A change to smaller copies changes only this function. */
@Suppress("UNUSED_PARAMETER")
fun coverAddress(cover: Cover, side: Int): String = cover.url

internal val useKey = Extras.Key(CoverUse.Page)
internal val finishDownloadKey = Extras.Key(false)
internal val refreshKey = Extras.Key(false)
internal val storedKey = Extras.Key<coil3.network.NetworkResponse?>(null)

/** Makes each cover request, so that all views share the entries of the two caches. */
fun coverRequest(context: Context, cover: Cover, side: Int, use: CoverUse, animate: Boolean = true): ImageRequest =
    ImageRequest.Builder(context)
        .data(coverAddress(cover, side))
        .size(side, side)
        .scale(Scale.FILL)
        .precision(Precision.INEXACT)
        .memoryCacheKeyExtra("coverSide", side.toString())
        .crossfade(false)
        .apply {
            extras[useKey] = use
            if (!animate) {
                memoryCacheKeyExtra("coverStill", "true")
                decoderFactory(BitmapFactoryDecoder.Factory())
            }
        }
        .build()
