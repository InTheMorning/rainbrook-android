@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.audio

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException

internal class AudioSourceIdentity {
    private var version: Long? = null
    private var identity: AudioIdentity? = null
    private var changes = 0
    @Volatile var direct = false

    @Synchronized fun open(version: Long, play: AudioPlay) {
        if (this.version != null && this.version != version) {
            play.fileChangedSince(changes)
            changed()
        }
        this.version = version
        changes = play.changeCount
    }

    @Synchronized fun remember(received: AudioIdentity?) {
        if (received != null) identity = received.including(identity)
    }

    @Synchronized fun compare(received: AudioIdentity, play: AudioPlay): AudioIdentity {
        if (!play.changedTwice && identity?.differs(received) == true) {
            play.fileChanged()
            changed()
        }
        return received.including(identity).also { identity = it }
    }

    @Synchronized fun clear() {
        version = null
        identity = null
    }

    private fun changed(): Nothing {
        clear()
        throw AudioFileChangedException()
    }
}

internal class CachedAudioDataSource(
    private val cache: AudioCache,
    private val identity: AudioSourceIdentity = AudioSourceIdentity(),
    private var play: AudioPlay? = null,
) : BaseDataSource(false) {
    private var reader: CachedAudio.Reader? = null
    private var fallback: DefaultHttpDataSource? = null
    private var spec: DataSpec? = null
    private var position = 0L
    private var remaining = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun open(dataSpec: DataSpec): Long = checkIdentity {
        spec = dataSpec
        position = dataSpec.position
        transferInitializing(dataSpec)
        val url = dataSpec.uri.toString()
        val currentPlay = play ?: cache.play(url).also { play = it }
        remaining = if (identity.direct) {
            openFallback(currentPlay)
        } else {
            val next = cache.open(url, currentPlay)
            reader = next
            identity.open(next.openedVersion, currentPlay)
            try {
                val file = next.await(position)
                identity.remember(file)
                remainingLength(file?.total)
            } catch (_: AudioCacheRefusedException) {
                openFallback(currentPlay)
            }
        }
        opened = true
        transferStarted(dataSpec)
        dataSpec.length.takeIf { it != C.LENGTH_UNSET.toLong() } ?: remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = checkIdentity {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val count = if (remaining < 0) length else minOf(length.toLong(), remaining).toInt()
        val received = try {
            fallback?.read(buffer, offset, count) ?: checkNotNull(reader).let {
                it.read(position, buffer, offset, count).also { _ -> identity.remember(it.mediaIdentity) }
            }
        } catch (_: AudioCacheRefusedException) {
            remaining = openFallback(checkNotNull(play))
            return read(buffer, offset, length)
        }
        if (received > 0) {
            position += received
            if (remaining >= 0) remaining -= received
            bytesTransferred(received)
        }
        received
    }

    override fun getUri(): Uri? = fallback?.uri ?: reader?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        fallback?.responseHeaders ?: reader?.headers.orEmpty()

    override fun close() {
        reader?.close()
        reader = null
        try {
            fallback?.close()
        } finally {
            fallback = null
            spec = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    private inline fun <T> checkIdentity(action: () -> T): T = try {
        action()
    } catch (error: AudioFileChangedException) {
        identity.clear()
        throw error
    }

    private fun remainingLength(total: Long?): Long {
        val available = total?.let { (it - position).coerceAtLeast(0) }
        val requested = requestedLength()
        return if (requested < 0) available ?: requested else minOf(requested, available ?: requested)
    }

    private fun requestedLength(): Long {
        val request = checkNotNull(spec)
        return if (request.length < 0) request.length else request.length - (position - request.position)
    }

    private fun openFallback(play: AudioPlay): Long {
        identity.remember(reader?.mediaIdentity)
        reader?.close()
        reader = null
        identity.direct = true
        val source = cache.http.createDataSource()
        fallback = source
        val length = try {
            source.open(DataSpec.Builder().setUri(checkNotNull(spec).uri)
                .setPosition(position).setLength(requestedLength()).build())
        } catch (error: InvalidResponseCodeException) {
            if (error.responseCode == 416) identity.compare(audioIdentity(error.headerFields, 416), play)
            throw error
        }
        val file = audioIdentity(source.responseHeaders, source.responseCode)
        val checked = if (play.changedTwice) file else identity.compare(file, play)
        return remainingLength(checked.total).takeIf { it >= 0 } ?: length
    }
}
