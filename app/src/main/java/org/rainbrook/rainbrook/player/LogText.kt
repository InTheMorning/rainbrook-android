package org.rainbrook.rainbrook.player

import java.net.URI
import uniffi.musicindex_ffi.LogEvent
import uniffi.musicindex_ffi.PlaybackLog

private val address = Regex("""[A-Za-z][A-Za-z0-9+.-]*://\S+""")
private val extension = Regex("""\.[A-Za-z0-9]{2,4}$""")

/**
 * Gives [text] with only the host and the file extension of each address. The playback log contains no secret
 * (Rainbrook ADR 0022 §The playback log). A private feed can have its token in the user part, in the path or in the
 * query, and a path token has no mark, so no other part of the address stays.
 */
fun logTextWithoutSecrets(text: String): String = address.replace(text) { match ->
    val uri = runCatching { URI(match.value) }.getOrNull()
    val host = uri?.host ?: return@replace "[address]"
    val type = uri.rawPath?.substringAfterLast('/')?.let { extension.find(it)?.value }.orEmpty()
    if (type.isEmpty()) host else "$host ($type)"
}

/** Reads the stored log. An earlier version of the app wrote full addresses, so each stored line is cleaned. */
fun playbackLogRead(bytes: ByteArray): PlaybackLog? {
    val stored = runCatching { PlaybackLog.read(bytes) }.getOrNull() ?: return null
    val entries = stored.view()
    if (entries.all { logTextWithoutSecrets(it.text) == it.text }) return stored
    return PlaybackLog().also { log ->
        entries.forEach { log.update(LogEvent.Add(it.copy(text = logTextWithoutSecrets(it.text)))) }
    }
}
