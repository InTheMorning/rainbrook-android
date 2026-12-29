@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.media3.common.C
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import org.rainbrook.rainbrook.audio.AudioFileChangedException

class DropRetryPolicy(private val playedPhase: () -> Boolean) : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorInfo): Long =
        if (loadErrorInfo.exception.audioFileChanged()) C.TIME_UNSET
        else super.getRetryDelayMsFor(loadErrorInfo)

    override fun getMinimumLoadableRetryCount(dataType: Int): Int =
        if (playedPhase()) Int.MAX_VALUE else super.getMinimumLoadableRetryCount(dataType)
}

internal fun Throwable.audioFileChanged(): Boolean =
    generateSequence(this) { it.cause }.any { it is AudioFileChangedException }
