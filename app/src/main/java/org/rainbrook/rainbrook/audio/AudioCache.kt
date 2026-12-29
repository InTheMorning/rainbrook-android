@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.audio

import androidx.media3.datasource.DefaultHttpDataSource
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal class AudioCache(
    private val folder: File,
    private val limit: Long = 512 * MIB,
    internal val http: DefaultHttpDataSource.Factory = DefaultHttpDataSource.Factory(),
) {
    private val lock = Any()
    private val startupCleanup = Any()
    private val entries = mutableMapOf<String, CachedAudio>()
    private val refused = mutableSetOf<String>()
    private val disk = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "Rainbrook audio cache").apply { isDaemon = true }
    }
    private val trimPending = AtomicBoolean()
    private var current: String? = null
    private var next: String? = null
    private var currentPlay: AudioPlay? = null
    private var nextPlay: AudioPlay? = null
    private var played = false

    @Volatile var onCurrentComplete: ((String) -> Unit)? = null

    init {
        schedule {
            folder.listFiles()?.filter { it.isDirectory && it.name.matches(Regex("[0-9a-f]{64}")) }?.forEach { path ->
                val url = CachedAudio.storedUrl(path)
                if (url != null && name(url) == path.name) entry(url).restore()
                else removeUnindexed(path)
            }
            trim()
        }
    }

    private fun removeUnindexed(path: File) = synchronized(startupCleanup) {
        val urls = synchronized(lock) { entries.keys.toList() }
        if (urls.none { name(it) == path.name }) path.deleteRecursively()
    }

    // An entry that starts during removal waits before its first disk access.
    internal fun awaitStartupCleanup() = synchronized(startupCleanup) { Unit }

    fun setItems(
        current: String?,
        next: String?,
        playing: Boolean,
        newPlay: Boolean = false,
        promoteNext: Boolean = true,
        newNext: Boolean = false,
    ) {
        synchronized(lock) {
            if (this.current == current && this.next == next && (!playing || played) && !newPlay && !newNext) return
            val currentEntry = current?.let(::entry)
            val nextEntry = next?.let(::entry)
            if (this.current != current || newPlay) {
                currentPlay = currentEntry?.let {
                    val promoted = nextPlay.takeIf { promoteNext && current == this.next }
                    (promoted ?: AudioPlay()).also { play -> it.play = play }
                }
                played = false
            } else if (this.next == current && next != current) {
                currentPlay?.let { currentEntry?.play = it }
            }
            if (this.next != next || newNext) {
                nextPlay = nextEntry?.let { item -> AudioPlay().also { item.play = it } }
            }
            this.current = current
            this.next = next
            val firstPlay = playing && !played
            played = played || playing
            val time = if (firstPlay) System.currentTimeMillis() else null
            schedule {
                if (time != null) currentEntry?.recordPlay(time)
                val items = synchronized(lock) {
                    this.current?.let(::entry)
                    this.next?.let(::entry)
                    entries.values.toList()
                }
                items.forEach(CachedAudio::updateRole)
                trim()
            }
        }
    }

    fun isComplete(url: String): Boolean = synchronized(lock) {
        url !in refused && entries[url]?.complete == true
    }

    fun usesCacheForCurrent(url: String): Boolean = synchronized(lock) {
        url == current && url !in refused && currentPlay?.refused == false
    }

    fun refuse(url: String) {
        val item = synchronized(lock) {
            refused += url
            entries[url]
        }
        schedule { item?.refusePermanently() }
    }

    internal fun isRefusedPermanently(url: String): Boolean = synchronized(lock) { url in refused }

    fun isRefused(url: String): Boolean = synchronized(lock) {
        url in refused || entries[url]?.play?.refused == true
    }

    internal fun play(url: String): AudioPlay = entry(url).play

    internal fun moodbarEntry(url: String): CachedAudio = entry(url)

    internal fun cachePlay(url: String): AudioPlay? = synchronized(lock) {
        if (isRefused(url)) null else entry(url).play
    }

    fun has(url: String): Boolean = !isRefused(url) && storedEntry(url)?.hasDataOnDisk() == true

    fun openDownload(url: String): CachedAudio.Reader? =
        if (isRefused(url)) null else storedEntry(url)?.openReader(download = true)

    internal fun open(url: String, play: AudioPlay? = null): CachedAudio.Reader {
        while (true) {
            entry(url).openReader(download = false, play)?.let { return it }
        }
    }

    fun downloadStored(url: String) {
        schedule {
            synchronized(lock) { entries[url] }?.evict(keepNext = false)
        }
    }

    internal fun schedule(delaySeconds: Long = 0, action: () -> Unit) {
        disk.schedule({ action() }, delaySeconds, TimeUnit.SECONDS)
    }

    internal fun trimLater() {
        if (trimPending.compareAndSet(false, true)) schedule {
            trimPending.set(false)
            trim()
        }
    }

    private fun trim() {
        val items = synchronized(lock) { entries.values.toList() }
        var size = items.sumOf { it.size }
        if (size <= limit) return
        for (item in items.sortedBy { it.lastPlay }) {
            size -= item.evict()
            if (size <= limit) return
        }
        synchronized(lock) { entries[current] }?.trimLarge(size - limit)
    }

    internal fun role(url: String): AudioMode = synchronized(lock) {
        when {
            url == current && played && currentPlay?.refused == false -> AudioMode.FULL
            url == next -> AudioMode.EARLY
            else -> AudioMode.IDLE
        }
    }

    internal fun isKept(url: String, keepNext: Boolean = true): Boolean = synchronized(lock) {
        url == current || (keepNext && url == next)
    }

    internal fun entryRemoved(item: CachedAudio) {
        synchronized(lock) { entries.remove(item.url, item) }
    }

    internal fun entryCompleted(item: CachedAudio) {
        val callback = synchronized(lock) { onCurrentComplete.takeIf { item.url == current } }
        callback?.invoke(item.url)
    }

    private fun storedEntry(url: String): CachedAudio? =
        synchronized(lock) { entries[url] } ?: if (File(folder, name(url)).isDirectory) entry(url) else null

    private fun entry(url: String): CachedAudio = synchronized(lock) {
        entries.getOrPut(url) { CachedAudio(url, folder, this) }
    }

    internal companion object {
        fun name(url: String): String = MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
