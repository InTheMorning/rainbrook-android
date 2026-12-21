package org.rainbrook.rainbrook.player

import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.LibraryEvent

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryPlayTimeTest {
    private var now = 0L
    private val sent = mutableListOf<LibraryEvent.Played>()
    private val time = LibraryPlayTime(AudioClock { now }) { sent.add(it) }

    private fun track(guid: String) = MediaItem.Builder().setMediaId("queue:$guid")
        .setMediaMetadata(MediaMetadata.Builder().setExtras(Bundle().apply {
            putString("org.rainbrook.rainbrook.QUEUE_TRACK_GUID", guid)
        }).build()).build()

    @Test fun pauseSendsOnlyPlayingTimeAndAStationSendsNothing() {
        val song = track("song")
        time.update(song, true, 20_000)
        now += 1250
        time.update(song, false, 20_000)
        now += 10_000
        time.update(song, true, 20_000)
        now += 750
        time.update(MediaItem.Builder().setMediaId("station").build(), true, C.TIME_UNSET)
        now += 11_000
        time.stop()
        assertEquals(listOf(LibraryEvent.Played("song", 1250uL, 20_000uL),
            LibraryEvent.Played("song", 750uL, 20_000uL)), sent)
    }

    @Test fun tickAndSessionStopSendEachIntervalOnce() {
        val song = track("song")
        time.update(song, true, C.TIME_UNSET)
        now += 10_000
        time.update(song, true, C.TIME_UNSET)
        now += 1000
        time.stop()
        time.stop()
        assertEquals(listOf(LibraryEvent.Played("song", 10_000uL, null),
            LibraryEvent.Played("song", 1000uL, null)), sent)
    }
}
