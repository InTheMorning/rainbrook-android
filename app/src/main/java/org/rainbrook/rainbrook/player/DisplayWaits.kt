package org.rainbrook.rainbrook.player

import android.os.SystemClock

internal class DisplayWaits(private val now: () -> Long = SystemClock::elapsedRealtime) {
    private data class Wait(val id: ULong, var audioDue: Long, val liveDue: Long)

    private val clock = AudioClock(now)
    private var offset = 0L
    private var running = false
    private var firstConnection = true
    private val waits = mutableListOf<Wait>()

    private fun audioTime() = clock.milliseconds() + offset

    fun playback(requested: Boolean, playing: Boolean, played: Boolean) {
        if (played || (running && !requested)) firstConnection = false
        running = requested && (playing || firstConnection)
        clock.playing(running)
    }

    fun newItem() {
        firstConnection = true
    }

    fun add(id: ULong, delay: Long) {
        waits.add(Wait(id, audioTime() + delay, now() + delay))
    }

    fun seek(distance: Long) {
        offset += distance
    }

    fun positionLost() {
        newItem()
        offset = now() - clock.milliseconds()
        waits.forEach { it.audioDue = it.liveDue }
    }

    fun nextDelay(): Long? =
        if (running) waits.minOfOrNull { (it.audioDue - audioTime()).coerceAtLeast(0) } else null

    fun due(): List<ULong> {
        if (!running) return emptyList()
        val time = audioTime()
        val due = waits.filter { it.audioDue <= time }
        waits.removeAll { it.audioDue <= time }
        return due.asReversed().map { it.id }
    }

    fun clear() = waits.clear()
}
