@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.audio

import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.datasource.TransferListener
import org.json.JSONArray
import org.json.JSONObject
import org.rainbrook.rainbrook.library.AtomicFiles
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong

internal class AudioFileChangedException : IOException()
internal class AudioCacheRefusedException : IOException()

internal class AudioPlay {
    @Volatile var refused = false
    @Volatile private var changes = 0
    val changedTwice get() = changes >= 2
    val changeCount get() = changes

    @Synchronized fun fileChangedSince(previous: Int) {
        if (changes == previous) fileChanged()
    }

    @Synchronized fun fileChanged() {
        changes++
        if (changedTwice) refused = true
    }
}

internal data class AudioIdentity(val total: Long?, val tag: String?, val modified: String?, val type: String?) {
    val validator: String? get() = tag?.takeUnless { it.startsWith("W/") } ?: modified

    fun differs(other: AudioIdentity): Boolean =
        different(total, other.total) || different(tag?.removePrefix("W/"), other.tag?.removePrefix("W/")) ||
            different(modified, other.modified)

    fun including(prior: AudioIdentity?) = AudioIdentity(
        total ?: prior?.total, tag ?: prior?.tag, modified ?: prior?.modified, type ?: prior?.type,
    )

    private fun different(first: Any?, second: Any?) = first != null && second != null && first != second
}

internal fun audioHeader(headers: Map<String, List<String>>, name: String): String? =
    headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()

internal fun audioIdentity(headers: Map<String, List<String>>, status: Int): AudioIdentity {
    val range = audioHeader(headers, "Content-Range")
    val total = range?.substringAfterLast('/', "")?.toLongOrNull()?.takeIf { it >= 0 }
        ?: if (status == 200 && !hasAudioEncoding(headers)) {
            audioHeader(headers, "Content-Length")?.toLongOrNull()?.takeIf { it >= 0 }
        } else null
    return AudioIdentity(total, audioHeader(headers, "ETag"), audioHeader(headers, "Last-Modified"),
        audioHeader(headers, "Content-Type"))
}

private fun hasAudioEncoding(headers: Map<String, List<String>>): Boolean =
    headers.any { (name, values) ->
        name.equals("Content-Encoding", ignoreCase = true) && values.any { !it.equals("identity", ignoreCase = true) }
    }

internal data class AudioSnapshot(
    val version: Long,
    val identity: AudioIdentity?,
    val ranges: List<AudioRange>,
    val available: Boolean,
)

internal class CachedAudio(
    val url: String,
    root: File,
    private val cache: AudioCache,
) {
    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    private val lock = Object()
    private val folder by lazy { File(root, AudioCache.name(url)) }

    private class Request(plan: AudioRequest) {
        val start = plan.position
        val end = plan.end
        var position = start
        var ahead = plan.ahead
        var demand = plan.demand
        fun covers(byte: Long) = byte >= position && (end == null || byte < end)
        fun snapshot() = AudioRequest(position, end, ahead, demand)
    }

    private val ranges = mutableListOf<AudioRange>()
    private val dirty = mutableSetOf<Long>()
    private val readers = linkedSetOf<Reader>()
    private var identity: AudioIdentity? = null
    private var resolved: Uri? = null
    private var supportsRanges = true
    private var restored = false
    private var request: Request? = null
    private var version = versions.incrementAndGet()
    @Volatile var play = AudioPlay()
    private var rolePlay = play
    private var retired = false
    private var retries = 0
    private var retryAfter = 0L
    private var mode = AudioMode.IDLE
    private var readerPosition = 0L
    private var moodbarSignal: (() -> Unit)? = null
    @Volatile var lastPlay = 0L
        private set
    @Volatile var size = 0L
        private set
    @Volatile var complete = false
        private set
    private val hasData get() = ranges.isNotEmpty() || total == 0L
    private val total get() = identity?.total

    fun watchMoodbar(signal: (() -> Unit)?) = synchronized(lock) {
        moodbarSignal = signal
    }

    fun moodbarSnapshot(): AudioSnapshot = synchronized(lock) {
        AudioSnapshot(version, identity, ranges.toList(), !retired && !rolePlay.refused)
    }

    fun moodbarVersionChanged(version: Long?, identity: AudioIdentity?): Boolean = synchronized(lock) {
        this.version != version || this.identity?.let { identity?.differs(it) } == true
    }

    fun readMoodbar(version: Long, range: AudioRange, buffer: ByteBuffer): Boolean {
        fun loaded() = synchronized(lock) {
            this.version == version && !retired && ranges.endAt(range.start) >= range.end
        }
        if (!loaded()) return false
        try {
            var position = range.start
            while (position < range.end) {
                val end = minOf(range.end, position.audioEnd(MIB - position % MIB))
                buffer.limit(buffer.position() + (end - position).toInt())
                RandomAccessFile(block(position / MIB), "r").use { file ->
                    while (position < end) {
                        val count = file.channel.read(buffer, position % MIB)
                        if (count <= 0) return false
                        position += count
                    }
                }
            }
        } catch (_: IOException) {
            return false
        }
        return loaded()
    }

    internal inner class Reader(val download: Boolean, val play: AudioPlay) : Closeable {
        val openedVersion = version
        var refusedIdentity: AudioIdentity? = null
        var waiting: Long? = null
            private set
        var failure: IOException? = null
        private var closed = false
        private var canceled = false

        val length get() = mediaIdentity?.total
        val mediaIdentity get() = synchronized(lock) { refusedIdentity ?: identity.takeIf { version == openedVersion } }
        val uri get() = synchronized(lock) { resolved ?: url.toUri() }
        val headers get() = synchronized(lock) {
            mediaIdentity?.type?.let { mapOf("Content-Type" to listOf(it)) }.orEmpty()
        }

        fun await(position: Long) = synchronized(lock) {
            awaitBytes(position)
            identity
        }

        fun read(position: Long, buffer: ByteArray, offset: Int, length: Int): Int = synchronized(lock) {
            while (true) {
                val end = awaitBytes(position)
                if (end == position) return C.RESULT_END_OF_INPUT
                val count = minOf(end - position, MIB - position % MIB, length.toLong()).toInt()
                try {
                    RandomAccessFile(block(position / MIB), "r").use {
                        it.seek(position % MIB)
                        it.readFully(buffer, offset, count)
                    }
                } catch (_: IOException) {
                    forgetBlock(position / MIB)
                    continue
                }
                if (!download) readerPosition = position + count
                pump()
                return count
            }
            @Suppress("UNREACHABLE_CODE")
            C.RESULT_END_OF_INPUT
        }

        private fun awaitBytes(position: Long): Long {
            if (!download) readerPosition = position
            try {
                while (true) {
                    if (Thread.currentThread().isInterrupted || closed || canceled) throw InterruptedIOException()
                    if (version != openedVersion) throw AudioFileChangedException()
                    if (play.refused || rolePlay.refused || cache.isRefusedPermanently(url)) {
                        throw AudioCacheRefusedException()
                    }
                    val length = total
                    if (length != null && position == length) return position
                    if (position < 0 || position >= (length ?: Long.MAX_VALUE)) {
                        throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
                    }
                    val end = ranges.endAt(position)
                    if (end > position && checkBlock(position / MIB)) return end
                    failure?.let { throw it }
                    waiting = position
                    pump()
                    if (!play.refused && !rolePlay.refused && version == openedVersion && failure == null) lock.wait()
                }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException()
            } finally {
                waiting = null
            }
        }

        fun cancel() = synchronized(lock) {
            canceled = true
            waiting = null
            lock.notifyAll()
        }

        override fun close(): Unit = synchronized(lock) {
            if (closed) return
            closed = true
            readers.remove(this)
            pump()
            cache.trimLater()
            lock.notifyAll()
        }
    }

    fun hasDataOnDisk(): Boolean = synchronized(lock) {
        restore()
        !retired && !play.refused && hasData
    }

    fun openReader(download: Boolean, sourcePlay: AudioPlay? = null): Reader? = synchronized(lock) {
        if (retired) return null
        syncRole()
        restore()
        if (download && (play.refused || !hasData || total?.let { it <= MAX_FULL_AUDIO } != true)) return null
        Reader(download, sourcePlay ?: play).also { readers += it }
    }

    private fun syncRole() {
        val nextPlay = play
        if (rolePlay != nextPlay) {
            if (rolePlay.refused) clear()
            rolePlay = nextPlay
            readerPosition = 0
            retryAfter = 0
            retries = 0
        }
        val nextMode = cache.role(url)
        if (mode != nextMode && retryAfter == Long.MAX_VALUE && mode != AudioMode.FULL) retryAfter = 0
        mode = nextMode
    }

    fun updateRole(): Unit = synchronized(lock) {
        if (retired) return
        syncRole()
        if (mode != AudioMode.IDLE) restore()
        pump()
    }

    fun recordPlay(time: Long): Unit = synchronized(lock) {
        if (retired) return
        syncRole()
        restore()
        if (time <= lastPlay) return
        lastPlay = time
        persist()
    }

    private fun effectiveMode(): AudioMode = when {
        mode == AudioMode.FULL && (total ?: 0) > MAX_FULL_AUDIO -> AudioMode.LARGE
        readers.any { it.download && !it.play.refused && it.failure == null && it.openedVersion == version } -> AudioMode.FULL
        else -> mode
    }

    private fun target(): AudioRequest? {
        if (retired || rolePlay.refused || cache.isRefusedPermanently(url) || complete) return null
        val active = request?.takeIf { it.position < minOf(it.end ?: Long.MAX_VALUE, total ?: Long.MAX_VALUE) }
        val waiting = readers.filter { it.failure == null && it.openedVersion == version && !it.play.refused }
            .sortedBy { it.download }.mapNotNull { it.waiting }
        if (waiting.isEmpty() && System.nanoTime() < retryAfter) return null
        val repair = active != null && waiting.any { it < active.position && ranges.endAt(it) == it }
        val selected = selectAudioRequest(ranges, total, waiting, readerPosition, effectiveMode(),
            active?.snapshot(), repair || (supportsRanges && (total != null || active == null)))
        if (active != null && selected != null && (!supportsRanges || total == null) &&
            selected.position > active.position) return active.snapshot()
        return selected
    }

    private fun pump() {
        val target = target()
        val active = request
        if (active != null) {
            lock.notifyAll()
            if (active.position == (active.end ?: total) || complete) return
            if (target?.position == active.position) {
                active.ahead = target.ahead
                active.demand = target.demand
                return
            }
            if (!supportsRanges && target == null && !rolePlay.refused && keepConnection()) return
            request = null
            persist()
            cache.trimLater()
        }
        if (target == null || rolePlay.refused) return
        retryAfter = 0
        val next = Request(if (supportsRanges) target else target.copy(end = null))
        request = next
        try {
            Thread({ load(next) }, "Rainbrook audio request").apply { isDaemon = true }.start()
        } catch (error: Exception) {
            request = null
            fail(next, IOException(error))
        }
    }

    private fun load(active: Request) {
        var source: DefaultHttpDataSource? = null
        var response: AudioIdentity? = null
        try {
            val (address, validator) = synchronized(lock) {
                if (request !== active) return
                (resolved ?: url.toUri()) to identity?.validator
            }
            val http = cache.http.createDataSource()
            source = http
            http.addTransferListener(object : TransferListener {
                override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
                override fun onTransferStart(dataSource: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
                    response = audioIdentity(http.responseHeaders, http.responseCode)
                }
                override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytes: Int) = Unit
                override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
            })
            val spec = DataSpec.Builder().setUri(address).setPosition(active.start)
                .setLength(active.end?.minus(active.start) ?: C.LENGTH_UNSET.toLong())
                .setHttpRequestHeaders(validator?.let { mapOf("If-Range" to it) }.orEmpty()).build()
            try {
                http.open(spec)
            } catch (error: InvalidResponseCodeException) {
                if (address.toString() == url || error.responseCode !in 400..499) throw error
                http.close()
                response = null
                http.open(spec.withUri(url.toUri()))
            }
            synchronized(lock) {
                if (request !== active || !acceptResponse(http, active)) return
                lock.notifyAll()
            }
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = synchronized(lock) { readCount(active, buffer.size) }
                if (count == 0) return
                val received = http.read(buffer, 0, count)
                synchronized(lock) {
                    if (request !== active) return
                    if (received == C.RESULT_END_OF_INPUT) {
                        if (total?.let { active.position < minOf(it, active.end ?: it) } == true) throw EOFException()
                        if (total == null) identity = identity?.copy(total = active.position)
                        updateStats()
                        retries = 0
                        return
                    }
                    append(active, buffer, received)
                    lock.notifyAll()
                }
            }
        } catch (error: Exception) {
            synchronized(lock) {
                if (request === active) {
                    val failure = error as? IOException ?: IOException(error)
                    if (!changedResponse(failure, response)) fail(active, failure)
                }
            }
        } finally {
            try {
                source?.close()
            } catch (error: Exception) {
                synchronized(lock) {
                    if (request === active) fail(active, error as? IOException ?: IOException(error))
                }
            }
            synchronized(lock) {
                if (request === active) {
                    try {
                        if (active.position == (active.end ?: total)) retries = 0
                        persist()
                    } catch (error: Exception) {
                        fail(active, error as? IOException ?: IOException(error))
                    } finally {
                        request = null
                        lock.notifyAll()
                    }
                    pump()
                    cache.trimLater()
                }
            }
        }
    }

    private fun readCount(active: Request, capacity: Int): Int {
        while (request === active) {
            val end = minOf(active.end ?: Long.MAX_VALUE, total ?: Long.MAX_VALUE)
            if (active.position >= end) return 0
            val target = target()
            if (target?.position == active.position) {
                val limit = minOf(end, target.end ?: Long.MAX_VALUE)
                return minOf(capacity.toLong(), MIB - active.position % MIB, limit - active.position).toInt()
            }
            if (supportsRanges || target != null || rolePlay.refused || !keepConnection()) return 0
            persist()
            if (request === active) lock.wait()
        }
        return 0
    }

    private fun keepConnection() = readers.isNotEmpty() || cache.isKept(url)

    private fun acceptResponse(source: DefaultHttpDataSource, active: Request): Boolean {
        val headers = source.responseHeaders
        val received = audioIdentity(headers, source.responseCode)
        val prior = identity
        if (hasAudioEncoding(headers)) {
            refuse()
            return false
        }
        if (prior?.differs(received) == true) {
            changed()
            return false
        }
        if (source.responseCode == 206) {
            val start = audioHeader(headers, "Content-Range")?.substringAfter("bytes ", "")
                ?.substringBefore('-')?.toLongOrNull()
            if ((start ?: 0L) != active.start) throw IOException()
        }
        identity = received.including(prior)
        resolved = source.uri
        if (source.responseCode == 200 && (active.start != 0L || active.end != null)) supportsRanges = false
        if ((!supportsRanges && (total ?: 0L) > MAX_FULL_AUDIO) ||
            (total == null && active.start >= MAX_FULL_AUDIO)) refuse()
        updateStats()
        return !rolePlay.refused && (supportsRanges || active.end == null)
    }

    private fun changedResponse(error: IOException, response: AudioIdentity?): Boolean {
        val received = if (error is InvalidResponseCodeException && error.responseCode == 416) {
            audioIdentity(error.headerFields, 416)
        } else response
        if (received == null || identity?.differs(received) != true) return false
        changed()
        return true
    }

    private fun changed() {
        val oldVersion = version
        version = versions.incrementAndGet()
        (readers.filter { it.openedVersion == oldVersion }.map { it.play } + rolePlay)
            .distinct().forEach(AudioPlay::fileChanged)
        clear()
    }

    private fun fail(active: Request, error: IOException) {
        readers.filter { reader -> reader.waiting?.let(active::covers) == true }.forEach { it.failure = error }
        val permanent = error is InvalidResponseCodeException && error.responseCode in 400..499
        if (permanent || mode != AudioMode.FULL || effectiveMode() != AudioMode.FULL) {
            retryAfter = Long.MAX_VALUE
        } else {
            val delay = listOf(5L, 10L, 30L, 60L)[retries]
            retries = minOf(retries + 1, 3)
            retryAfter = System.nanoTime() + delay * 1_000_000_000L
            val failedPlay = rolePlay
            val retryAt = retryAfter
            cache.schedule(delay) {
                synchronized(lock) {
                    if (!retired && play == failedPlay && retryAfter == retryAt) pump()
                }
            }
        }
        lock.notifyAll()
    }

    private fun append(active: Request, buffer: ByteArray, count: Int) {
        if (total == null && active.position + count > MAX_FULL_AUDIO) {
            refuse()
            return
        }
        val number = active.position / MIB
        try {
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException()
            RandomAccessFile(block(number), "rw").use {
                checkBlock(number, it.length())
                it.seek(active.position % MIB)
                it.write(buffer, 0, count)
            }
            dirty += number
            addRange(active.position, active.position + count)
            active.position += count
            updateStats()
            if (active.position % MIB == 0L) {
                persist()
                cache.trimLater()
            }
        } catch (_: IOException) {
            refuse()
        }
    }

    private fun addRange(start: Long, end: Long) {
        val index = ranges.indexOfFirst { it.end >= start }.let { if (it < 0) ranges.size else it }
        val first = ranges.getOrNull(index)
        val merged = if (first != null && first.start <= end) {
            ranges.removeAt(index)
            AudioRange(minOf(first.start, start), maxOf(first.end, end))
        } else AudioRange(start, end)
        var last = merged.end
        while (index < ranges.size && ranges[index].start <= last) {
            last = maxOf(last, ranges.removeAt(index).end)
        }
        ranges.add(index, AudioRange(merged.start, last))
    }

    fun restore(): Unit = synchronized(lock) {
        if (retired || restored || rolePlay.refused || cache.isRefusedPermanently(url)) return
        cache.awaitStartupCleanup()
        restored = true
        try {
            val bytes = AtomicFiles(folder).read(INDEX)
            if (bytes == null) {
                if (folder.exists()) clear()
                return
            }
            val index = JSONObject(bytes.decodeToString())
            require(index.getInt("version") == INDEX_VERSION && index.getString("url") == url)
            identity = AudioIdentity((index.opt("total") as? Number)?.toLong(),
                index.opt("etag") as? String, index.opt("lastModified") as? String, index.opt("contentType") as? String)
            require(total?.let { it >= 0 } != false)
            lastPlay = index.getLong("lastPlay")
            val stored = index.getJSONArray("ranges")
            val parts = List(stored.length()) { i ->
                val part = stored.getJSONArray(i)
                AudioRange(part.getLong(0), part.getLong(1)).also {
                    require(it.start >= 0 && it.end > it.start && it.end <= (total ?: MAX_FULL_AUDIO))
                }
            }
            for ((number, file) in blocks()) {
                val base = number * MIB
                val blockEnd = base.audioEnd(MIB)
                val available = base + file.length().coerceAtMost(blockEnd - base)
                for (part in parts) {
                    val start = maxOf(base, part.start)
                    val end = minOf(blockEnd, part.end)
                    if (start < end && end <= available) addRange(start, end)
                }
                if (ranges.none { it.start < blockEnd && it.end > base }) file.delete()
            }
            updateStats()
            if (ranges != parts) persist()
        } catch (_: Exception) {
            clear()
        }
    }

    private fun persist() {
        if (rolePlay.refused || !restored || (identity == null && lastPlay == 0L)) return
        try {
            if (!folder.isDirectory && !folder.mkdirs()) throw IOException()
            dirty.toList().forEach { number ->
                if (checkBlock(number)) RandomAccessFile(block(number), "rw").use {
                    if (checkBlock(number, it.length())) it.fd.sync()
                }
            }
            val index = JSONObject().put("version", INDEX_VERSION).put("url", url)
                .put("total", total ?: JSONObject.NULL).put("etag", identity?.tag ?: JSONObject.NULL)
                .put("lastModified", identity?.modified ?: JSONObject.NULL).put("contentType", identity?.type ?: JSONObject.NULL)
                .put("ranges", JSONArray(ranges.map { JSONArray(listOf(it.start, it.end)) })).put("lastPlay", lastPlay)
            AtomicFiles(folder).write(INDEX, index.toString().encodeToByteArray())
            dirty.clear()
        } catch (_: IOException) {
            refuse()
        }
    }

    fun trimLarge(excess: Long): Unit = synchronized(lock) {
        if (retired || effectiveMode() != AudioMode.LARGE) return
        val boundary = (readerPosition - 8 * MIB) / MIB
        var remaining = excess
        for ((number, file) in blocks().filter { it.first in 1 until boundary }.sortedBy { it.first }) {
            if (remaining <= 0) break
            val start = number * MIB
            val end = start + MIB
            if (ranges.endAt(start) < end || readers.any { it.waiting?.let { byte -> byte in start until end } == true }) continue
            if (!file.delete()) continue
            forgetBlock(number)
            remaining -= MIB
        }
        if (remaining != excess) persist()
    }

    private fun checkBlock(number: Long, length: Long = block(number).length()): Boolean {
        val start = number * MIB
        val end = start.audioEnd(MIB)
        val available = start.audioEnd(length.coerceAtMost(MIB))
        if (ranges.none { it.start < end && minOf(it.end, end) > maxOf(start, available) }) return true
        forgetBlock(number)
        return false
    }

    private fun forgetBlock(number: Long) {
        val start = number * MIB
        val end = start.audioEnd(MIB)
        val parts = ranges.filter { it.start < end && it.end > start }
        ranges.removeAll(parts.toSet())
        for (part in parts) {
            if (part.start < start) addRange(part.start, start)
            if (part.end > end) addRange(end, part.end)
        }
        dirty.remove(number)
        updateStats()
    }

    private fun updateStats() {
        size = ranges.sumOf { it.end - it.start }
        val wasComplete = complete
        complete = total?.let { it == ranges.endAt(0) } == true
        moodbarSignal?.invoke()
        if (complete && !wasComplete) cache.entryCompleted(this)
    }

    fun refusePermanently() = synchronized(lock) {
        if (!retired) refuse()
    }

    private fun refuse() {
        rolePlay.refused = true
        readers.filter { it.openedVersion == version }.forEach {
            it.play.refused = true
            it.refusedIdentity = identity
        }
        clear(keepIdentity = true)
    }

    fun evict(keepNext: Boolean = true): Long = synchronized(lock) {
        if (retired || readers.isNotEmpty() || cache.isKept(url, keepNext)) return 0
        retired = true
        val bytes = size
        // Keep the entry in the map until the files are gone.
        clear()
        cache.entryRemoved(this)
        bytes
    }

    private fun clear(keepIdentity: Boolean = false) {
        request = null
        if (!keepIdentity) identity = null
        resolved = null
        supportsRanges = true
        dirty.clear()
        ranges.clear()
        size = 0
        complete = false
        folder.deleteRecursively()
        moodbarSignal?.invoke()
        lock.notifyAll()
    }

    private fun blocks(): List<Pair<Long, File>> = folder.listFiles().orEmpty().mapNotNull { file ->
        file.name.toLongOrNull()?.takeIf { it in 0..Long.MAX_VALUE / MIB }?.let { it to file }
    }

    private fun block(number: Long) = File(folder, number.toString())

    companion object {
        private const val INDEX = "index.json"
        private const val INDEX_VERSION = 1
        private val versions = AtomicLong()

        fun storedUrl(folder: File): String? = runCatching {
            JSONObject(File(folder, INDEX).readText()).getString("url")
        }.getOrNull()
    }
}
