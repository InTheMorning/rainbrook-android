@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.DefaultRendererCapabilitiesList
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.preload.PreloadException
import androidx.media3.exoplayer.source.preload.PreloadMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import java.util.concurrent.atomic.AtomicBoolean

/** Use this holder on the thread of [Looper.getMainLooper]. */
internal class NextTrackPreload(
    private val context: Context,
    private val loadControl: LoadControl,
    private val playbackLooper: Looper,
    private val handler: Handler,
    private val tag: String,
    private val factory: (DropRetryPolicy) -> MediaSource.Factory = {
        DefaultMediaSourceFactory(context).setLoadErrorHandlingPolicy(it)
    },
    private val onFailure: (MediaItem) -> Unit = {},
    private val playedPhase: () -> Boolean,
) {
    private class Entry(val source: PreloadMediaSource, private val taken: AtomicBoolean) {
        fun take() = source.also { taken.set(true) }
    }

    private val bandwidthMeter = DefaultBandwidthMeter.getSingletonInstance(context)
    private val trackSelector = DefaultTrackSelector(context).apply { init({}, bandwidthMeter) }
    private val renderers = DefaultRendererCapabilitiesList.Factory(context).createRendererCapabilitiesList()
    private var held: Entry? = null
    private var failed: MediaItem? = null
    private enum class Retry { NONE, REQUESTED, STARTED }
    private var retry = Retry.NONE
    private var used: PreloadMediaSource? = null

    val pendingItem: MediaItem? get() = held?.source?.mediaItem

    val hasPending: Boolean get() = held != null || failed != null

    private val control = object : PreloadMediaSource.PreloadControl {
        override fun onSourcePrepared(source: PreloadMediaSource) = true
        override fun onTracksSelected(source: PreloadMediaSource) = true
        override fun onUsedByPlayer(source: PreloadMediaSource) = Unit

        override fun onContinueLoadingRequested(source: PreloadMediaSource, bufferedDurationUs: Long) =
            bufferedDurationUs < PRELOAD_MS * 1000

        override fun onPreloadError(error: PreloadException, source: PreloadMediaSource) {
            handler.post {
                if (held?.source !== source) return@post
                failed = source.mediaItem
                releaseHeld()
                onFailure(source.mediaItem)
                Log.i(tag, "Preload error: ${source.mediaItem.mediaId}")
            }
        }
    }

    fun update(item: MediaItem?, beforeCreate: (MediaItem) -> Unit = {}) {
        if (item == null) {
            releaseHeld()
            resetFailure()
            return
        }
        if (item == pendingItem || (item == failed && retry != Retry.REQUESTED)) return
        releaseHeld()
        if (item == failed) retry = Retry.STARTED else resetFailure()
        beforeCreate(item)
        val taken = AtomicBoolean()
        val mediaFactory = factory(DropRetryPolicy { taken.get() && playedPhase() })
        val source = PreloadMediaSource.Factory(mediaFactory, control, trackSelector, bandwidthMeter,
            renderers.rendererCapabilities, loadControl, playbackLooper).createMediaSource(item)
        held = Entry(source, taken)
        Log.i(tag, "Preload start: ${item.mediaId}")
        source.preload(0)
    }

    fun take(item: MediaItem): MediaSource? {
        releaseUsed()
        val entry = held?.takeIf { it.source.mediaItem == item }
        if (entry == null) {
            releaseHeld()
            return null
        }
        held = null
        resetFailure()
        return entry.take().also {
            used = it
            Log.i(tag, "Preload use: ${item.mediaId}")
        }
    }

    fun isUsed(item: MediaItem?): Boolean = used?.mediaItem?.let { it == item } == true

    fun discardUnless(item: MediaItem?) {
        if (held?.source?.mediaItem != item) releaseHeld()
        if (failed != item) resetFailure()
    }

    fun retryFailure() {
        if (failed != null && retry == Retry.NONE) retry = Retry.REQUESTED
    }

    fun resetFailure() {
        failed = null
        retry = Retry.NONE
    }

    fun releaseUsed() {
        used?.releasePreloadMediaSource()
        used = null
    }

    private fun releaseHeld() {
        held?.source?.releasePreloadMediaSource()
        held = null
    }

    fun clear() {
        releaseHeld()
        resetFailure()
        releaseUsed()
    }

    fun release() {
        clear()
        Handler(playbackLooper).post {
            trackSelector.release()
            renderers.release()
        }
    }

    private companion object {
        const val PRELOAD_MS = 30_000L
    }
}
