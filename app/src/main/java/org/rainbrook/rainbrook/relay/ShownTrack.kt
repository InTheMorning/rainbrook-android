package org.rainbrook.rainbrook.relay

import org.rainbrook.rainbrook.cover.*

/** The lines that the screen and the lock screen show. The artist is null when the lines have no artist. */
data class ShownTrack(
    val artist: String?, val title: String, val artworkUrl: String?, val coverSource: CoverSource, val album: String? = null,
) {
    val cover: Cover? get() = artworkUrl?.let { Cover(it, coverSource) }
}
