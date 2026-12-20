package org.rainbrook.rainbrook.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One row of a list on the screen: its key, its top and its height in pixels. */
internal data class ReorderSlot(val key: Any, val top: Int, val size: Int)

/**
 * The drag of one row in a list that the person reorders, in the Material form. During the drag, the row order on
 * the screen changes when the lifted row passes the middle of the next row, and [translation] keeps the lifted row
 * under the finger. At the end, [end] gives the move for the lib: the index of the row and the insert index in the
 * list before the move. The lib keeps the order, and [reset] takes its new order.
 */
internal class ListReorder<K : Any>(keys: List<K>) {
    var keys by mutableStateOf(keys)
        private set
    var dragged by mutableStateOf<K?>(null)
        private set
    private var moved by mutableFloatStateOf(0f)
    private var startTop by mutableFloatStateOf(0f)
    private var homeTop by mutableFloatStateOf(0f)
    private var size = 0
    private var from = -1
    private var startKeys = keys

    /** The vertical offset of the lifted row from its place in the layout. */
    val translation: Float get() = startTop + moved - homeTop

    /** Takes the order of the lib. During a drag, the order on the screen stays. */
    fun reset(keys: List<K>) {
        if (dragged == null) this.keys = keys
    }

    fun start(key: K, slot: ReorderSlot) {
        from = keys.indexOf(key)
        if (from < 0) return
        startKeys = keys
        dragged = key
        moved = 0f
        startTop = slot.top.toFloat()
        homeTop = startTop
        size = slot.size
    }

    fun dragBy(dy: Float, visible: List<ReorderSlot>) {
        val key = dragged ?: return
        moved += dy
        val center = startTop + moved + size / 2f
        while (true) {
            val index = keys.indexOf(key)
            val next = keys.getOrNull(index + 1)?.let { neighbour -> visible.find { it.key == neighbour } }
            val previous = keys.getOrNull(index - 1)?.let { neighbour -> visible.find { it.key == neighbour } }
            when {
                next != null && center > next.top + next.size / 2f -> {
                    keys = keys.toMutableList().apply { add(index + 1, removeAt(index)) }
                    homeTop += next.size
                }
                previous != null && center < previous.top + previous.size / 2f -> {
                    keys = keys.toMutableList().apply { add(index - 1, removeAt(index)) }
                    homeTop -= previous.size
                }
                else -> return
            }
        }
    }

    /** Ends the drag. Gives the index of the row and the insert index before the move, or null with no move. */
    fun end(): Pair<Int, Int>? {
        val key = dragged ?: return null
        dragged = null
        moved = 0f
        homeTop = startTop
        val to = keys.indexOf(key)
        return if (to == from || to < 0) null else from to (if (to > from) to + 1 else to)
    }

    /** Ends the drag with no move, and puts the order of the drag start back. */
    fun cancel() {
        if (dragged == null) return
        dragged = null
        moved = 0f
        homeTop = startTop
        keys = startKeys
    }
}
