package org.rainbrook.rainbrook

/** Schedules one tick at a time while the engine plays. Use this class on the player thread. */
internal class PlayTickGate(
    private val isPlaying: () -> Boolean,
    private val post: (Runnable) -> Unit,
    private val remove: (Runnable) -> Unit,
    private val changed: (Boolean) -> Unit,
    private val tick: () -> Unit,
) : Runnable {
    private var running = false

    fun playingChanged(playing: Boolean) {
        if (running == playing) return
        running = playing
        if (!playing) remove(this)
        changed(playing)
        if (running) post(this)
    }

    override fun run() {
        if (!running || !isPlaying()) return
        tick()
        if (running && isPlaying()) post(this)
    }

    fun stop() {
        running = false
        remove(this)
    }
}
