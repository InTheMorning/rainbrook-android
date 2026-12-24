package org.rainbrook.rainbrook.player

import androidx.media3.common.VideoSize
import kotlin.math.roundToInt

/**
 * The facts of the picture in the current source. The cover shows until the first picture (musicindex ADR 0165
 * R-VIDEO-1). The media type of the item decides nothing here.
 */
data class PlayerVideoState(
    val hasPictureTrack: Boolean = false,
    val size: VideoSize = VideoSize.UNKNOWN,
    private val hasFirstFrame: Boolean = false,
    val isPlaying: Boolean = false,
) {
    val showsVideo: Boolean get() = hasPictureTrack && hasFirstFrame

    internal fun source(hasPictureTrack: Boolean, size: VideoSize, isPlaying: Boolean) =
        PlayerVideoState(hasPictureTrack, size, hasPictureTrack && hasFirstFrame, isPlaying)

    internal fun firstFrame() = copy(hasFirstFrame = hasPictureTrack)

    internal fun clearFirstFrame() = copy(hasFirstFrame = false)
}

/** The largest size that shows the full picture with its own proportions. */
internal fun VideoSize.fit(maxWidth: Int, maxHeight: Int): Pair<Int, Int> {
    val aspect = width.toDouble() * pixelWidthHeightRatio / height
    if (!aspect.isFinite() || aspect <= 0 || maxWidth == 0 || maxHeight == 0) {
        return maxWidth to maxHeight
    }
    return if (maxWidth.toDouble() / maxHeight > aspect) {
        (maxHeight * aspect).roundToInt().coerceAtLeast(1) to maxHeight
    } else {
        maxWidth to (maxWidth / aspect).roundToInt().coerceAtLeast(1)
    }
}
