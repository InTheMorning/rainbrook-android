package org.rainbrook.rainbrook.player

import android.os.SystemClock

class AudioClock(private val elapsedMilliseconds: () -> Long = SystemClock::elapsedRealtime) {
    private var playedMilliseconds = 0L
    private var startedAt: Long? = null

    fun seconds(): Double = (playedMilliseconds + (startedAt?.let { elapsedMilliseconds() - it } ?: 0L)) / 1000.0

    fun playing(value: Boolean) {
        if (value == (startedAt != null)) return
        val now = elapsedMilliseconds()
        startedAt?.let { playedMilliseconds += now - it }
        startedAt = if (value) now else null
    }
}
