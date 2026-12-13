package org.rainbrook.rainbrook.boost

import uniffi.musicindex_ffi.*

/** Decodes the value client input with the binding. */
fun decodeBoostValue(update: RelayUpdate): RelayValuePayload? = runCatching {
    when (update) {
        is RelayUpdate.Snapshot -> decodeMetadataSnapshot(update.value)
        is RelayUpdate.Event -> decodeLiveValue(update.value.data.toByteArray(Charsets.UTF_8))
        is RelayUpdate.Replay -> decodeLiveValue(update.value.data.toByteArray(Charsets.UTF_8))
        is RelayUpdate.Status -> null
    }
}.getOrNull()
