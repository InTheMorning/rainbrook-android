package org.rainbrook.rainbrook.relay

import uniffi.musicindex_ffi.RelayArtwork
import uniffi.musicindex_ffi.RelayEvent
import uniffi.musicindex_ffi.RelayStatus
import uniffi.musicindex_ffi.RelayStopReason
import uniffi.musicindex_ffi.RelayUpdate
import uniffi.musicindex_ffi.decodeTrackDisplay
import uniffi.musicindex_ffi.displayDelayMilliseconds
import uniffi.musicindex_ffi.relayArtworkUrl

data class ShownTrack(val artist: String, val title: String, val artworkUrl: String?)

fun interface Cancelable {
    fun cancel()
}

/** The owner sends updates and runs scheduled actions on one thread. */
class TrackDisplayModel(
    private val event: RelayEvent,
    private val bufferedAheadSeconds: () -> Double,
    private val schedule: (delayMilliseconds: Long, action: () -> Unit) -> Cancelable,
    private val show: (ShownTrack?) -> Unit,
) : AutoCloseable {
    private class Pending {
        var cancelable: Cancelable? = null
    }

    private val pending = mutableSetOf<Pending>()
    private var closed = false

    fun update(update: RelayUpdate) {
        if (closed) return
        when (update) {
            is RelayUpdate.Snapshot -> {
                val track = try { decode(update.value) } catch (_: Exception) { return }
                cancelPending()
                show(track)
            }
            is RelayUpdate.Event -> {
                val track = try { decode(update.value.data.toByteArray(Charsets.UTF_8)) } catch (_: Exception) { return }
                val apply = Pending()
                pending.add(apply)
                apply.cancelable = schedule(displayDelayMilliseconds(bufferedAheadSeconds()).toLong()) {
                    if (pending.remove(apply) && !closed) show(track)
                }
            }
            is RelayUpdate.Replay -> Unit
            is RelayUpdate.Status -> {
                val status = update.value
                if (status is RelayStatus.Waiting || status is RelayStatus.Stopped &&
                    status.value in listOf(RelayStopReason.NOT_FOUND, RelayStopReason.NOT_RESERVED)
                ) {
                    cancelPending()
                    show(null)
                }
            }
        }
    }

    private fun decode(bytes: ByteArray): ShownTrack? = decodeTrackDisplay(bytes)?.let { track ->
        ShownTrack(track.artist, track.title, when (val artwork = track.artwork) {
            is RelayArtwork.Relay -> relayArtworkUrl(event, artwork.sha256)
            is RelayArtwork.Url -> artwork.url
            null -> null
        })
    }

    private fun cancelPending() {
        val applies = pending.toList()
        pending.clear()
        applies.forEach { it.cancelable?.cancel() }
    }

    override fun close() {
        closed = true
        cancelPending()
    }
}
