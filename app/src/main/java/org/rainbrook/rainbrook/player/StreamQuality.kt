package org.rainbrook.rainbrook.player

enum class StreamQuality(val key: String, val maximumBandwidth: Long?) {
    HIGH("high", null),
    MEDIUM("medium", 120_000L),
    LOW("low", 64_000L),
}

internal data class StreamPlaySettings(val quality: StreamQuality, val hlsBufferSeconds: Int)
