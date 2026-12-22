package org.rainbrook.rainbrook.player

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.musicindex_ffi.LogEntry
import uniffi.musicindex_ffi.LogEvent
import uniffi.musicindex_ffi.PlaybackLog

/** Rainbrook ADR 0022 §The playback log: the log contains no secret. */
class LogTextTest {
    @Test
    fun an_address_keeps_only_its_host_and_file_extension() {
        assertEquals("Source failed: timeout, next source cdn.example.com (.mp3)", logTextWithoutSecrets(
            "Source failed: timeout, next source https://me:pass@cdn.example.com:8443/u/SECRET/a.mp3?token=SECRET#x"))
        assertEquals("Recovery ended, next source feeds.example.com",
            logTextWithoutSecrets("Recovery ended, next source https://feeds.example.com/SECRET"))
    }

    @Test
    fun an_address_that_cannot_be_read_shows_no_part() {
        assertEquals("next source [address]", logTextWithoutSecrets("next source https://exa_mple{SECRET}"))
    }

    @Test
    fun a_text_with_no_address_does_not_change() {
        assertEquals("New item: queue:12", logTextWithoutSecrets("New item: queue:12"))
    }

    @Test
    fun a_stored_log_loses_its_addresses_and_keeps_its_dates() {
        val stored = PlaybackLog()
        stored.update(LogEvent.Add(LogEntry(1.5, "Pause")))
        stored.update(LogEvent.Add(LogEntry(2.5, "Source failed: x, next source https://a.example/SECRET/b.m4a?k=SECRET")))
        assertEquals(listOf(LogEntry(1.5, "Pause"), LogEntry(2.5, "Source failed: x, next source a.example (.m4a)")),
            playbackLogRead(stored.toJson())?.view())
    }
}
