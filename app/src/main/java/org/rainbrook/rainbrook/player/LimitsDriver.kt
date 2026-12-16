package org.rainbrook.rainbrook.player

import kotlin.math.ceil
import uniffi.musicindex_ffi.LimitsAction
import uniffi.musicindex_ffi.LimitsEvent
import uniffi.musicindex_ffi.LimitsPhase
import uniffi.musicindex_ffi.PlaybackLimits

/** Runs the binding timers and actions on the player thread. */
class LimitsDriver(
    private val now: () -> Double,
    private val post: (Runnable, Long) -> Unit,
    private val remove: (Runnable) -> Unit,
    private val release: () -> Unit,
    private val fail: (String) -> Unit,
    private val pathSatisfied: () -> Boolean,
    private val onChimeAllowed: (Boolean) -> Unit = {},
) : AutoCloseable {
    private val model = PlaybackLimits()
    private val deadline = Runnable { time() }
    private var secondArmed = false
    private val second = object : Runnable {
        override fun run() {
            secondArmed = false
            send(LimitsEvent.Second(now(), pathSatisfied()))
        }
    }

    fun pause() = send(LimitsEvent.Pause(now()))
    fun play() = send(LimitsEvent.Play(now()))
    fun stop() = send(LimitsEvent.Stop(now()))
    fun seek() = send(LimitsEvent.Seek(now()))
    fun sourceChange() = send(LimitsEvent.SourceChange(now()))
    fun dropStart() = send(LimitsEvent.DropStart(now()))
    fun dropEnd() = send(LimitsEvent.DropEnd(now()))
    fun time() = send(LimitsEvent.Time(now()))

    private fun send(event: LimitsEvent) {
        remove(deadline)
        val chimeBefore = model.view().chimeAllowed
        val actions = model.update(event)
        val view = model.view()
        if (view.chimeAllowed != chimeBefore) onChimeAllowed(view.chimeAllowed)
        actions.forEach { action ->
            when (action) {
                LimitsAction.ReleaseAtPauseLimit -> release()
                is LimitsAction.StopAtDropLimit -> fail(action.message)
                is LimitsAction.FailAtStallBudget -> fail(action.message)
                // The view after the update controls the chime. A drop end can also give StartChime (brief part C item 7).
                LimitsAction.StartChime, LimitsAction.StopChime -> Unit
            }
        }
        view.nextDeadline?.let { post(deadline, ceil((it - now()).coerceAtLeast(0.0) * 1000).toLong()) }
        if (view.phase == LimitsPhase.DROP) {
            if (!secondArmed) {
                secondArmed = true
                post(second, 1000)
            }
        } else {
            remove(second)
            secondArmed = false
        }
    }

    override fun close() {
        remove(deadline)
        remove(second)
        secondArmed = false
        model.close()
    }
}
