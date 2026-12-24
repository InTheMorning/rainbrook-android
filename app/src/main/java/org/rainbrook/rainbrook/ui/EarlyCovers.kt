package org.rainbrook.rainbrook.ui

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.request.Disposable
import kotlinx.coroutines.flow.distinctUntilChanged
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverLoader
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.cover.EarlyLoad
import org.rainbrook.rainbrook.cover.coverRequest
import org.rainbrook.rainbrook.cover.coverSide
import org.rainbrook.rainbrook.cover.earlyLoadKey

private const val EARLY_ROWS = 10

internal fun earlyRows(visible: IntRange?, count: Int, backward: Boolean, atStart: Boolean): List<Int> = when {
    visible == null -> if (atStart) (0 until minOf(count, EARLY_ROWS)).toList() else emptyList()
    backward -> (visible.first - 1 downTo maxOf(0, visible.first - EARLY_ROWS)).toList()
    else -> {
        val first = visible.last + 1
        (first until minOf(count, first + EARLY_ROWS)).toList()
    }
}

/** Finds the scroll direction. It is down until the visible rows move up, also after a jump of the list. */
internal class EarlyDirection {
    var backward = false
        private set
    private var last: IntRange? = null

    fun rowsChanged() { last = null }

    fun update(visible: IntRange?) {
        if (visible == null || visible.isEmpty()) return
        val before = last
        if (before != null) {
            if (visible.last > before.last) backward = false
            else if (visible.first < before.first) backward = true
        }
        last = visible
    }
}

/** A list can hold the same key two times. The first row then has the key. */
internal fun earlyRowIndexes(rows: List<EarlyRow>): Map<Any, Int> = buildMap {
    rows.forEachIndexed { index, row -> putIfAbsent(row.key, index) }
}

internal class EarlyRow(val key: Any, covers: () -> List<SizedCover>) {
    val covers by lazy(LazyThreadSafetyMode.NONE, covers)
}

internal data class SizedCover(val cover: Cover?, val size: Dp)

internal fun earlyCoverRow(key: Any, size: Dp = 48.dp, cover: () -> Cover?) =
    EarlyRow(key) { listOf(SizedCover(cover(), size)) }

internal class EarlyCoverLoads(private val context: Context, private val loader: ImageLoader) {
    data class Key(val cover: Cover, val side: Int)
    private data class Entry(val load: EarlyLoad, val disposable: Disposable)

    private val entries = mutableMapOf<Key, Entry>()

    fun update(visible: Set<Key>, early: Set<Key>, animate: Boolean) {
        val cancelled = mutableListOf<Entry>()
        val iterator = entries.iterator()
        while (iterator.hasNext()) {
            val (key, entry) = iterator.next()
            if (key in visible || key !in early) {
                if (key in visible) entry.load.rowVisible = true
                if (key !in visible || !entry.load.started) cancelled.add(entry)
                iterator.remove()
            }
        }
        cancel(cancelled)
        for (key in early) {
            if (key.cover.source != CoverSource.Index || key in visible || key in entries) continue
            val load = EarlyLoad()
            val request = coverRequest(context, key.cover, key.side, CoverUse.Page, animate).newBuilder()
                .apply { extras[earlyLoadKey] = load }
                .build()
            entries[key] = Entry(load, loader.enqueue(request))
        }
    }

    fun clear() {
        cancel(entries.values)
        entries.clear()
    }

    private fun cancel(entries: Collection<Entry>) {
        // Cancel the waiting loads before the downloads release their permits.
        val (waiting, active) = entries.partition { !it.load.started }
        fun cancel(entry: Entry) {
            if (!entry.load.rowVisible) entry.load.stop()
            entry.disposable.dispose()
        }
        waiting.forEach(::cancel)
        active.forEach(::cancel)
    }
}

private data class CoverWindow(val visible: List<Int>, val atStart: Boolean)

@Composable
internal fun EarlyCovers(state: LazyListState, rows: List<EarlyRow>) {
    if (rows.isEmpty()) return
    val dataSaver = rememberDataSaver()
    if (dataSaver) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val animate = rememberCoverAnimation()
    val loads = remember(context, state, density, animate) { EarlyCoverLoads(context, CoverLoader.get(context)) }
    val indexes = remember(rows) { earlyRowIndexes(rows) }
    val direction = remember(state) { EarlyDirection() }

    DisposableEffect(loads) { onDispose { loads.clear() } }
    LaunchedEffect(loads, rows) {
        direction.rowsChanged()
        fun keys(indexes: List<Int>) = indexes.flatMap { rows[it].covers }.mapNotNullTo(linkedSetOf()) { (cover, size) ->
            cover?.let { EarlyCoverLoads.Key(it, coverSide(with(density) { size.roundToPx() })) }
        }
        snapshotFlow {
            val items = state.layoutInfo.visibleItemsInfo
            CoverWindow(items.mapNotNull { indexes[it.key] }, items.firstOrNull()?.index == 0)
        }.distinctUntilChanged().collect { (visible, atStart) ->
            val range = if (visible.isEmpty()) null else visible.min()..visible.max()
            direction.update(range)
            loads.update(keys(visible), keys(earlyRows(range, rows.size, direction.backward, atStart)), animate)
        }
    }
}
