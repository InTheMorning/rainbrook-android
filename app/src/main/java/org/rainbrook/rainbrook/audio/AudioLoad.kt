package org.rainbrook.rainbrook.audio

internal const val KIB = 1024L
internal const val MIB = 1024 * KIB
internal const val MAX_FULL_AUDIO = 256 * MIB

internal enum class AudioMode { IDLE, EARLY, FULL, LARGE }

internal data class AudioRange(val start: Long, val end: Long)

internal data class AudioRequest(
    val position: Long,
    val end: Long?,
    val ahead: Boolean = false,
    val demand: Boolean = false,
)

internal fun List<AudioRange>.endAt(position: Long): Long =
    firstOrNull { position >= it.start && position < it.end }?.end ?: position

internal fun Long.audioEnd(bytes: Long): Long = this + minOf(bytes, Long.MAX_VALUE - this)

internal fun selectAudioRequest(
    ranges: List<AudioRange>,
    total: Long?,
    waiting: List<Long>,
    reader: Long,
    mode: AudioMode,
    requestInProgress: AudioRequest?,
    canJump: Boolean,
): AudioRequest? {
    val active = requestInProgress?.takeIf { it.position < minOf(it.end ?: Long.MAX_VALUE, total ?: Long.MAX_VALUE) }

    fun request(position: Long, limit: Long? = null, ahead: Boolean = false, demand: Boolean = false): AudioRequest? {
        val end = listOfNotNull(limit, total, ranges.firstOrNull { it.start > position }?.start).minOrNull()
        return if (position < (end ?: Long.MAX_VALUE)) AudioRequest(position, end, ahead, demand) else null
    }

    val sought = waiting.firstOrNull { it < (total ?: Long.MAX_VALUE) && ranges.endAt(it) == it }
    if (sought != null) {
        if (active != null && !canJump) return active
        val start = active?.position?.takeIf {
            sought >= it && sought - it <= 512 * KIB && (active.end == null || sought < active.end)
        } ?: sought
        val limit = when (mode) {
            AudioMode.IDLE -> sought.audioEnd(256 * KIB)
            AudioMode.EARLY -> maxOf(if (sought < 5 * MIB) 5 * MIB else 0, sought.audioEnd(256 * KIB))
            AudioMode.FULL -> sought.audioEnd(5 * MIB)
            AudioMode.LARGE -> sought.audioEnd(8 * MIB)
        }
        if (mode == AudioMode.FULL && start == 0L && ranges.isEmpty()) return AudioRequest(0, null)
        return request(start, limit, ahead = true, demand = true)
    }

    val ahead = ranges.endAt(reader)
    val demandTail = active?.takeIf { it.demand }?.let {
        request(it.position, reader.audioEnd(256 * KIB), demand = true)
    }
    return when (mode) {
        AudioMode.IDLE -> demandTail
        AudioMode.EARLY -> demandTail ?: request(ranges.endAt(0), 5 * MIB)
        AudioMode.FULL -> {
            val threshold = if (active?.ahead == true) 5 * MIB else MIB
            if (ahead - reader < threshold) {
                if (ahead == 0L && ranges.isEmpty() && total != 0L) return AudioRequest(0, null)
                request(ahead, reader.audioEnd(5 * MIB), true)?.let { return it }
            }
            request(ranges.endAt(0))
        }
        AudioMode.LARGE -> {
            val threshold = if (active?.ahead == true) 8 * MIB else 2 * MIB
            if (ahead - reader < threshold) request(ahead, reader.audioEnd(8 * MIB), true) else null
        }
    }
}
