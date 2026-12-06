package org.rainbrook.rainbrook

import uniffi.musicindex_ffi.ValueAmountException
import uniffi.musicindex_ffi.ValueEntry
import uniffi.musicindex_ffi.ValuePayment
import uniffi.musicindex_ffi.ValueSongBlock
import uniffi.musicindex_ffi.splitAmount

/**
 * One call of the binding for the debug line of the screen. The input is the case "R-AMOUNT-4 item 4" of
 * `value/cases/amounts.json`, the same as the probe of the iPhone app.
 */
object ValueProbe {
    val payment = ValuePayment(
        amountMsat = 1_000_000uL,
        appPercents = emptyList(),
        episode = listOf(ValueEntry(share = "95", fee = false), ValueEntry(share = "5", fee = true)),
        songs = listOf(
            ValueSongBlock(
                remotePercentage = 90.0,
                entries = listOf(ValueEntry(share = "95", fee = false), ValueEntry(share = "5", fee = true)),
            ),
        ),
    )

    /** The episode parts and the song parts in millisats, for example `95000 50000 | 812250 42750`. */
    fun line(): String = try {
        val parts = splitAmount(payment)
        val episode = parts.episode.joinToString(" ")
        val songs = parts.songs.joinToString(" | ") { it.joinToString(" ") }
        "$episode | $songs"
    } catch (error: ValueAmountException) {
        "musicindex-ffi error: ${error::class.simpleName}"
    } catch (error: UnsatisfiedLinkError) {
        "musicindex-ffi did not load: ${error.message}"
    }
}
