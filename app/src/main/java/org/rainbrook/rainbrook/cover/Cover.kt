package org.rainbrook.rainbrook.cover

import android.content.Context
import coil3.Extras
import coil3.decode.BitmapFactoryDecoder
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import uniffi.musicindex_ffi.CoverAddressException
import uniffi.musicindex_ffi.CoverSide
import uniffi.musicindex_ffi.coverAddress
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

internal fun coverCopySide(side: Int): Int = if (side <= 192) 192 else 512

internal fun coverCopyAddress(cover: Cover, side: Int, imageCache: String?): String? {
    if (cover.source != CoverSource.Index || imageCache.isNullOrEmpty()) return null
    val size = if (coverCopySide(side) == 192) CoverSide.PX192 else CoverSide.PX512
    return try {
        coverAddress(imageCache, cover.url, size)
    } catch (_: CoverAddressException) {
        null
    }
}

internal data class CoverRequestInput(val cover: Cover, val side: Int)
internal val coverInputKey = Extras.Key<CoverRequestInput?>(null)
internal val copyDownloadKey = Extras.Key(false)
internal val copyFailureCountKey = Extras.Key(0L)
internal val cacheOnlyKey = Extras.Key(false)
internal val useKey = Extras.Key(CoverUse.Page)
internal class EarlyLoad {
    @Volatile var started = false
    @Volatile var rowVisible = false
    private var stopped = false
    private var check: Disposable? = null

    @Synchronized fun startCheck(enqueue: () -> Disposable): Disposable? {
        if (stopped) return null
        return enqueue().also { check = it }
    }

    @Synchronized fun stop() {
        stopped = true
        check?.dispose()
        check = null
    }
}

internal val earlyLoadKey = Extras.Key<EarlyLoad?>(null)
internal val finishDownloadKey = Extras.Key(false)
internal val refreshKey = Extras.Key(false)
internal val storedKey = Extras.Key<coil3.network.NetworkResponse?>(null)

/** Makes each cover request, so that all views share the entries of the two caches. */
fun coverRequest(context: Context, cover: Cover, side: Int, use: CoverUse, animate: Boolean = true): ImageRequest =
    ImageRequest.Builder(context)
        .data(cover.url.trim())
        .size(side, side)
        .scale(Scale.FILL)
        .precision(Precision.INEXACT)
        .memoryCacheKeyExtra("coverSide", side.toString())
        .crossfade(false)
        .apply {
            extras[coverInputKey] = CoverRequestInput(cover, side)
            extras[useKey] = use
            if (!animate) {
                memoryCacheKeyExtra("coverStill", "true")
                decoderFactory(BitmapFactoryDecoder.Factory())
            }
        }
        .build()
