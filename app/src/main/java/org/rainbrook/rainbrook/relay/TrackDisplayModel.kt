package org.rainbrook.rainbrook.relay

import org.rainbrook.rainbrook.cover.*
import uniffi.musicindex_ffi.HeldValueEnd
import uniffi.musicindex_ffi.IcySync
import uniffi.musicindex_ffi.IcyText
import uniffi.musicindex_ffi.RelayArtwork
import uniffi.musicindex_ffi.RelayEvent
import uniffi.musicindex_ffi.RelayStatus
import uniffi.musicindex_ffi.RelayStopReason
import uniffi.musicindex_ffi.RelayTrackDisplay
import uniffi.musicindex_ffi.RelayUpdate
import uniffi.musicindex_ffi.decodeTrackDisplay
import uniffi.musicindex_ffi.displayDelayMilliseconds
import uniffi.musicindex_ffi.relayArtworkUrl
import uniffi.musicindex_ffi.trackLinesSelect

/** The lines that the screen and the lock screen show. The artist is null when the lines have no artist. */
data class ShownTrack(val artist: String?, val title: String, val artworkUrl: String?, val coverSource: CoverSource) {
    val cover: Cover? get() = artworkUrl?.let { Cover(it, coverSource) }
}

fun interface Cancelable {
    fun cancel()
}

/**
 * Gives each relay state and each ICY text of one playback session to the [IcySync] of the crate, and shows the
 * lines that the crate selects. Rainbrook ADR 0011 owns the rules. The example is `TrackInfoModel.swift`.
 *
 * - Before the first ICY text, a streamed state shows after the display delay (Rainbrook ADR 0008).
 * - After the first ICY text, the ICY text releases the state that agrees with the audio. No timed apply.
 *
 * The owner sends updates and ICY texts, and runs scheduled actions, on one thread.
 */
class TrackDisplayModel(
    private val event: RelayEvent,
    private val bufferedAheadSeconds: () -> Double,
    private val schedule: (delayMilliseconds: Long, action: () -> Unit) -> Cancelable,
    private val show: (ShownTrack?) -> Unit,
) : AutoCloseable {
    private class Pending {
        var cancelable: Cancelable? = null
    }

    private val sync = IcySync()
    private val pending = mutableSetOf<Pending>()
    /** The relay state of the timed apply. The lines use it only before the first ICY text. */
    private var timedTrack: RelayTrackDisplay? = null
    private var shown: ShownTrack? = null
    private var closed = false

    fun update(update: RelayUpdate) {
        if (closed) return
        when (update) {
            is RelayUpdate.Snapshot -> {
                val track = decode(update.value) ?: return
                sync.receive(track.value, false)
                if (sync.hasIcy()) {
                    render()
                } else {
                    cancelPending()
                    setTimedTrack(track.value)
                }
            }
            is RelayUpdate.Event -> {
                val track = decode(update.value.data.toByteArray(Charsets.UTF_8)) ?: return
                val delay = displayDelayMilliseconds(bufferedAheadSeconds()).toLong()
                // Rainbrook ADR 0028 rule 13: with ICY, the value end waits for the display delay.
                val held = sync.receive(track.value, sync.hasIcy())
                if (sync.hasIcy()) {
                    held?.let { scheduleValueEnd(it, delay) }
                    render()
                } else {
                    after(delay) { setTimedTrack(track.value) }
                }
            }
            is RelayUpdate.Replay -> {
                // Rainbrook ADR 0018: a replayed state goes only into the ICY sync list.
                val track = decode(update.value.data.toByteArray(Charsets.UTF_8)) ?: return
                sync.receive(track.value, false)
                if (sync.hasIcy()) render()
            }
            is RelayUpdate.Status -> when (val status = update.value) {
                is RelayStatus.Stopped -> if (status.value == RelayStopReason.NOT_FOUND ||
                    status.value == RelayStopReason.NOT_RESERVED
                ) {
                    cancelPending()
                    sync.clearStates()
                    setTimedTrack(null)
                }
                // Rainbrook ADR 0011: with ICY, the backoff keeps the list and the selection.
                is RelayStatus.Waiting -> if (!sync.hasIcy()) {
                    cancelPending()
                    setTimedTrack(null)
                }
                else -> Unit
            }
        }
    }

    /** Gives the ICY text of one metadata group to the sync, at the play time of that group. */
    fun icyText(text: IcyText) {
        if (closed) return
        val first = !sync.hasIcy()
        sync.receiveIcyText(text)
        // Rainbrook ADR 0011: the first ICY text cancels the pending timed applies.
        if (first) cancelPending()
        render()
    }

    /** A decode result. The value is null for a payload with no track. An invalid payload gives no result. */
    private class Decoded(val value: RelayTrackDisplay?)

    private fun decode(bytes: ByteArray): Decoded? = try {
        Decoded(decodeTrackDisplay(bytes))
    } catch (_: Exception) {
        null
    }

    private fun setTimedTrack(track: RelayTrackDisplay?) {
        timedTrack = track
        render()
    }

    private fun render() {
        if (closed) return
        val selected = if (sync.hasIcy()) {
            if (sync.relayTrack() == null && sync.icyTrack() == null) null else sync.lines()
        } else {
            timedTrack?.let { trackLinesSelect(it, null) }
        }
        val next = selected?.let { lines ->
            ShownTrack(lines.artist, lines.title, when (val artwork = lines.artwork) {
                is RelayArtwork.Relay -> relayArtworkUrl(event, artwork.sha256)
                is RelayArtwork.Url -> artwork.url
                null -> null
            }, CoverSource.Relay)
        }
        if (next == shown) return
        shown = next
        show(next)
    }

    private fun scheduleValueEnd(held: HeldValueEnd, delay: Long) {
        after(delay) { if (sync.releaseValueEnd(held)) render() }
    }

    private fun after(delay: Long, action: () -> Unit) {
        val apply = Pending()
        pending.add(apply)
        apply.cancelable = schedule(delay) {
            if (pending.remove(apply) && !closed) action()
        }
    }

    private fun cancelPending() {
        val applies = pending.toList()
        pending.clear()
        applies.forEach { it.cancelable?.cancel() }
    }

    override fun close() {
        closed = true
        cancelPending()
        sync.close()
    }
}
