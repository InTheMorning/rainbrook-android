package org.rainbrook.rainbrook.ui

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import uniffi.musicindex_ffi.playTimeText

data class SeekRequest(val mediaId: String?, val position: Double)

internal class SeekGesture {
    sealed interface State {
        data object Idle : State
        data object NoSeek : State
        data class Drag(val position: Double) : State
        data class Lens(
            val position: Double,
            val dragStart: Double,
            val playbackStart: Double,
            val duration: Double,
        ) : State {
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
                val change = tenths(position) - tenths(playbackStart)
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
        val width: Double,
        val height: Double,
        val range: ClosedFloatingPointRange<Double>,
        val lensPermitted: Boolean,
    ) {
        var lensX = x
        var ownsTouch = false

        fun position(x: Double) = range.start +
            (x / width).coerceIn(0.0, 1.0) * (range.endInclusive - range.start)
    }

    private var press: Press? = null
    var state: State = State.Idle
        private set
    val activeRange: ClosedFloatingPointRange<Double>? get() = press?.range
    val holdsParent: Boolean get() = press?.ownsTouch == true

    fun down(mediaId: String?, x: Double, y: Double, width: Double, height: Double,
        range: ClosedFloatingPointRange<Double>, lensPermitted: Boolean) {
        if (press != null || width <= 0 || !width.isFinite() || height <= 0 || !height.isFinite() ||
            !range.start.isFinite() || !range.endInclusive.isFinite() || range.endInclusive <= range.start) return
        val touch = Press(mediaId, x, y, width, height, range, lensPermitted)
        press = touch
        state = State.Drag(touch.position(x))
    }

    fun move(x: Double, y: Double, touchSlop: Double, playbackPosition: Double) {
        val touch = press ?: return
        if (!touch.ownsTouch) {
            val dx = abs(x - touch.x)
            val dy = y - touch.y
            if (hypot(dx, dy) > touchSlop) {
                if (dx < abs(dy) && (dy > 0 || !touch.lensPermitted)) {
                    cancel()
                    return
                }
                touch.ownsTouch = true
            }
        }

        val current = state
        state = when {
            y > touch.height + CANCEL_BELOW_DP -> State.NoSeek
            current is State.Lens && y <= -CLOSE_ABOVE_DP -> {
                val position = current.dragStart + (x - touch.lensX) / touch.width * WINDOW_SECONDS
                current.copy(position = position.coerceIn(touch.range))
            }
            current is State.Drag && touch.lensPermitted && y < -OPEN_ABOVE_DP -> {
                touch.ownsTouch = true
                touch.lensX = x
                val position = touch.position(x)
                State.Lens(position, position, playbackPosition, touch.range.endInclusive)
            }
            else -> State.Drag(touch.position(x))
        }
    }

    fun release(): SeekRequest? {
        val touch = press ?: return null
        val position = when (val current = state) {
            State.Idle, State.NoSeek -> null
            is State.Drag -> current.position
            is State.Lens -> current.position
        }
        cancel()
        return position?.let { SeekRequest(touch.mediaId, it) }
    }

    fun cancel() {
        press = null
        state = State.Idle
    }

    companion object {
        private const val OPEN_ABOVE_DP = 28.0
        private const val CLOSE_ABOVE_DP = 6.0
        private const val CANCEL_BELOW_DP = 60.0
        const val WINDOW_SECONDS = 30.0
    }
}
