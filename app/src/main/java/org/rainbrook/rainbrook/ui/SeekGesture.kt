package org.rainbrook.rainbrook.ui

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import uniffi.musicindex_ffi.playTimeText

data class SeekRequest(val mediaId: String?, val position: Double)

internal class SeekGesture {
    sealed interface State {
        data object Idle : State
        data class Drag(val position: Double) : State
        data class Lens(val position: Double, val start: Double, val duration: Double) : State {
            val windowStart: Double get() = position - WINDOW_SECONDS / 2
            val frameStart: Double get() = (windowStart / duration).coerceAtLeast(0.0)
            val frameEnd: Double get() = ((windowStart + WINDOW_SECONDS) / duration).coerceAtMost(1.0)

            data class Mark(val text: String, val fraction: Double, val seconds: Long)

            val marks: List<Mark> by lazy(LazyThreadSafetyMode.NONE) {
                val first = ceil(windowStart.coerceAtLeast(0.0) / 5).toLong()
                val last = (minOf(duration, windowStart + WINDOW_SECONDS) / 5).toLong()
                (first..last).map {
                    val seconds = it * 5
                    Mark(playTimeText(seconds.toDouble()), (seconds - windowStart) / WINDOW_SECONDS, seconds)
                }
            }

            fun shownMarks(labelWidth: Double, gap: Double): List<Mark> {
                val step = listOf(5L, 10L, 15L, 30L).firstOrNull {
                    labelWidth + gap <= it / WINDOW_SECONDS
                } ?: 30L
                val halfLabel = labelWidth / 2
                return marks.filter {
                    it.seconds % step == 0L && it.fraction - halfLabel >= 0 && it.fraction + halfLabel <= 1
                }
            }

            fun timeText(decimalSeparator: Char): String {
                val tenths = tenths(position)
                return playTimeText((tenths / 10).toDouble()) + decimalSeparator + tenths % 10
            }

            fun changeValue(decimalSeparator: Char): String {
                val change = tenths(position) - tenths(start)
                val sign = if (change < 0) "−" else "+"
                val size = abs(change)
                return "$sign${size / 10}$decimalSeparator${size % 10}"
            }

            private fun tenths(seconds: Double) = (seconds * 10 + 0.000_001).toLong()
        }
    }

    private class Press(
        val mediaId: String?,
        val x: Double,
        val y: Double,
        val time: Long,
        val width: Double,
        val range: ClosedFloatingPointRange<Double>,
        val lensPermitted: Boolean,
    ) {
        var currentX = x
        var lensX = x
        var movedTooFar = false
        var horizontalDrag = false

        fun position(x: Double) = range.start +
            (x / width).coerceIn(0.0, 1.0) * (range.endInclusive - range.start)
    }

    private var press: Press? = null
    var state: State = State.Idle
        private set
    val activeRange: ClosedFloatingPointRange<Double>? get() = press?.range
    val holdsParent: Boolean get() = state is State.Lens || press?.horizontalDrag == true

    fun down(mediaId: String?, x: Double, y: Double, time: Long, width: Double,
        range: ClosedFloatingPointRange<Double>, lensPermitted: Boolean) {
        if (press != null || width <= 0 || !width.isFinite() ||
            !range.start.isFinite() || !range.endInclusive.isFinite() || range.endInclusive <= range.start) return
        val touch = Press(mediaId, x, y, time, width, range, lensPermitted)
        press = touch
        state = State.Drag(touch.position(x))
    }

    fun move(x: Double, y: Double, time: Long, touchSlop: Double) {
        val touch = press ?: return
        hold(time)
        val lens = state as? State.Lens
        if (lens != null) {
            val position = lens.start + (x - touch.lensX) / touch.width * WINDOW_SECONDS
            state = lens.copy(position = position.coerceIn(touch.range))
            return
        }
        val dx = abs(x - touch.x)
        val dy = abs(y - touch.y)
        val distance = hypot(dx, dy)
        if (!touch.horizontalDrag && distance > touchSlop && dy > dx) {
            cancel()
            return
        }
        if (distance > minOf(touchSlop, MOVE_LIMIT_DP) && dx >= dy) touch.horizontalDrag = true
        if (distance > MOVE_LIMIT_DP) touch.movedTooFar = true
        touch.currentX = x
        state = State.Drag(touch.position(x))
    }

    fun hold(time: Long) {
        val touch = press ?: return
        val drag = state as? State.Drag ?: return
        if (!touch.lensPermitted || touch.movedTooFar || time - touch.time < HOLD_MS) return
        touch.lensX = touch.currentX
        state = State.Lens(drag.position, drag.position, touch.range.endInclusive)
    }

    fun release(): SeekRequest? {
        val touch = press ?: return null
        val position = when (val current = state) {
            State.Idle -> return null
            is State.Drag -> current.position
            is State.Lens -> current.position
        }
        cancel()
        return SeekRequest(touch.mediaId, position)
    }

    fun cancel() {
        press = null
        state = State.Idle
    }

    companion object {
        const val HOLD_MS = 400L
        const val MOVE_LIMIT_DP = 8.0
        const val WINDOW_SECONDS = 30.0
    }
}
