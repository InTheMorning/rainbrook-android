package org.rainbrook.rainbrook.audio

import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import uniffi.musicindex_ffi.InternalException
import uniffi.musicindex_ffi.Moodbar
import uniffi.musicindex_ffi.MoodbarException
import uniffi.musicindex_ffi.MoodbarPart
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal class MoodbarColors(val mediaId: String, val parts: List<MoodbarPart>, val plain: Boolean)

/** With [enabled] false, no calculation runs and each record stays (musicindex ADR 0176 R-MOODBAR-4). */
internal class Moodbars(private val cache: AudioCache, private val store: MoodbarStore,
    private var enabled: Boolean = false) {
    private data class Source(val mediaId: String, val uri: Uri, val mimeType: String?)

    private class Selection(val source: Source) {
        val playedAt = System.currentTimeMillis()
    }

    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Rainbrook moodbar").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }
    private val pending = AtomicBoolean()
    private val selectionLock = Any()
    private var itemSource: Source? = null
    @Volatile private var selected: Selection? = null
    private val state = MutableStateFlow<MoodbarColors?>(null)
    val colors: StateFlow<MoodbarColors?> = state

    private var active: Calculation? = null
    private var buffer: ByteBuffer? = null

    fun setItem(item: MediaItem?, hasVideo: Boolean = false) {
        val config = item?.localConfiguration
        val source = if (!hasVideo && config != null && isSingleAudioFile(item)) {
            Source(item.mediaId, config.uri, config.mimeType)
        } else null
        select(source, enabled)
    }

    fun setEnabled(value: Boolean) = select(itemSource, value)

    private fun select(item: Source?, enabled: Boolean) {
        synchronized(selectionLock) {
            itemSource = item
            this.enabled = enabled
            val source = item.takeIf { enabled }
            if (source == selected?.source) return
            selected = source?.let(::Selection)
            state.value = null
        }
        signal()
    }

    private fun signal() {
        if (!pending.compareAndSet(false, true)) return
        worker.execute {
            pending.set(false)
            val selection = selected
            if (active?.selection !== selection) {
                active?.finish()
                active = selection?.let(::Calculation)
            }
            try {
                active?.pass()
            } catch (_: InternalException) {
                // A defect of the crate must not stop the app.
                active?.fail()
            }
        }
    }

    private inner class Calculation(val selection: Selection) {
        private val source = selection.source
        private val url = source.uri.toString()
        private val name = AudioCache.name(url)
        private val entry = if (source.uri.scheme in listOf("http", "https")) cache.moodbarEntry(url) else null
        private val file = if (source.uri.scheme == "file") source.uri.path?.let(::File) else null
        private var stored = if (entry != null || file != null) store.read(name, selection.playedAt) else null
        private var identity = stored?.identity
        private var version: Long? = null
        private var bar: Moodbar? = null
        private var failed = false
        private var complete = false
        private var ranges = emptyList<AudioRange>()
        private var parts = emptyList<MoodbarPart>()
        private var lastSample = System.nanoTime()
        private var lastSave = lastSample
        private var nanos = 0L
        private val current get() = selected === selection

        init {
            entry?.watchMoodbar(::signal)
        }

        fun pass() {
            if (!current) return
            val snapshot = entry?.moodbarSnapshot()
            val received = snapshot?.identity ?: fileIdentity()
            if ((version != null && snapshot?.version != version) ||
                (received != null && identity?.differs(received) == true)) {
                reset()
            }
            version = snapshot?.version
            if (received != null) identity = received.including(identity)
            val length = identity?.total
            val available = (snapshot?.available == true && !cache.isRefused(url)) ||
                (file != null && received != null)
            if (length != null && bar == null) {
                val moodbar = timed { Moodbar(length.toULong(), stored?.bytes) }
                bar = moodbar
                complete = timed { moodbar.isComplete() }
                failed = timed { moodbar.error() } != null
                if (stored != null && (available || complete)) show(moodbar)
            }
            if (failed || (!available && !complete)) {
                publish(emptyList(), plain = true)
                return
            }
            val moodbar = bar ?: return publish(emptyList(), plain = false)
            if (complete) return
            val loaded = snapshot?.ranges ?: listOf(AudioRange(0, checkNotNull(length)))
            try {
                // After it loads the player data, the audio loader fills the first missing range from the start.
                updateRanges(moodbar, loaded)
                if (file != null) {
                    RandomAccessFile(file, "r").use { calculate(moodbar, it) }
                    if (received != fileIdentity()) {
                        signal()
                        return
                    }
                } else {
                    calculate(moodbar, null)
                }
                if (!current || cacheVersionChanged()) return
                show(moodbar)
                complete = timed { moodbar.isComplete() }
                if (complete) {
                    save()
                    Log.i("Rainbrook", "Moodbar: ${nanos / 1_000_000} ms, ${parts.sumOf { it.rgb.size / 3 }} steps")
                } else if (System.nanoTime() - lastSave >= SAVE_INTERVAL) {
                    save()
                }
            } catch (_: MoodbarException) {
                fail()
            } catch (_: IOException) {
                fail()
            }
        }

        fun fail() {
            failed = true
            parts = emptyList()
            publish(parts, plain = true)
        }

        private fun calculate(moodbar: Moodbar, local: RandomAccessFile?) {
            while (current) {
                val read = timed { moodbar.nextRead() } ?: break
                val range = AudioRange(read.start.toLong(), read.end.toLong())
                val count = (range.end - range.start).toInt()
                val bytes = buffer?.takeIf { it.capacity() >= count }
                    ?: ByteBuffer.allocateDirect(count).also { buffer = it }
                bytes.clear()
                bytes.limit(count)
                val loaded = if (local != null) {
                    var position = range.start
                    while (bytes.hasRemaining()) {
                        val size = local.channel.read(bytes, position)
                        if (size <= 0) break
                        position += size
                    }
                    !bytes.hasRemaining()
                } else {
                    entry?.readMoodbar(checkNotNull(version), range, bytes) == true
                }
                if (!current) return
                if (loaded) {
                    if (cacheVersionChanged()) return
                    bytes.flip()
                    timed { moodbar.give(read.start, bytes) }
                    val now = System.nanoTime()
                    if (now - lastSample >= PUBLISH_INTERVAL) show(moodbar)
                    if (now - lastSave >= SAVE_INTERVAL) save()
                } else {
                    timed { moodbar.removeLoaded(read.start, read.end) }
                    ranges = ranges.without(listOf(range))
                }
            }
        }

        private fun updateRanges(moodbar: Moodbar, loaded: List<AudioRange>) {
            for (range in ranges.without(loaded)) {
                timed { moodbar.removeLoaded(range.start.toULong(), range.end.toULong()) }
            }
            for (range in loaded.without(ranges)) {
                timed { moodbar.addLoaded(range.start.toULong(), range.end.toULong()) }
            }
            ranges = loaded
        }

        private fun cacheVersionChanged() = version != null && entry?.moodbarVersionChanged(version, identity) == true

        private fun fileIdentity(): AudioIdentity? = file?.takeIf { it.isFile }?.let {
            AudioIdentity(it.length(), null, it.lastModified().toString(), null)
        }

        private fun show(moodbar: Moodbar) {
            if (!current || cacheVersionChanged()) return
            if (file != null && fileIdentity()?.differs(checkNotNull(identity)) == true) return
            parts = timed { moodbar.parts() }
            lastSample = System.nanoTime()
            publish(parts, plain = false)
        }

        private fun publish(parts: List<MoodbarPart>, plain: Boolean) {
            val shown = state.value
            if (shown?.plain == plain && shown.parts.sameColors(parts)) return
            synchronized(selectionLock) {
                if (current) state.value = MoodbarColors(source.mediaId, parts, plain)
            }
        }

        private fun save() {
            lastSave = System.nanoTime()
            val moodbar = bar ?: return
            val known = identity ?: return
            if (failed || parts.isEmpty() || cacheVersionChanged()) return
            if (file != null && fileIdentity() != known) return
            val bytes = timed { moodbar.record() }
            if (bytes.isEmpty() || bytes.contentEquals(stored?.bytes)) return
            val record = MoodbarStore.Record(known, bytes)
            val currentName = selected?.source?.uri?.toString()?.let(AudioCache::name)
            if (store.write(name, record, selection.playedAt, currentName)) {
                if (cacheVersionChanged()) store.remove(name) else stored = record
            }
        }

        private fun reset() {
            timed { bar?.close() }
            bar = null
            store.remove(name)
            stored = null
            identity = null
            ranges = emptyList()
            parts = emptyList()
            nanos = 0
            complete = false
            failed = false
            publish(parts, plain = false)
        }

        fun finish() {
            entry?.watchMoodbar(null)
            if (cacheVersionChanged()) store.remove(name) else save()
            timed { bar?.close() }
        }

        private inline fun <T> timed(action: () -> T): T {
            val start = System.nanoTime()
            return try {
                action()
            } finally {
                nanos += System.nanoTime() - start
            }
        }
    }

    private companion object {
        const val PUBLISH_INTERVAL = 250_000_000L
        const val SAVE_INTERVAL = 30_000_000_000L
    }
}

private fun List<MoodbarPart>.sameColors(other: List<MoodbarPart>): Boolean =
    size == other.size && indices.all {
        this[it].firstStep == other[it].firstStep && this[it].rgb.contentEquals(other[it].rgb)
    }

private fun List<AudioRange>.without(other: List<AudioRange>): List<AudioRange> = buildList {
    var index = 0
    for (range in this@without) {
        var start = range.start
        while (index < other.size && other[index].end <= start) index++
        while (index < other.size && other[index].start < range.end) {
            val covered = other[index]
            if (start < covered.start) add(AudioRange(start, covered.start))
            start = maxOf(start, covered.end)
            if (start >= range.end) break
            index++
        }
        if (start < range.end) add(AudioRange(start, range.end))
    }
}
