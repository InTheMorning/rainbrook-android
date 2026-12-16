@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy

class DropRetryPolicy(private val playedPhase: () -> Boolean) : DefaultLoadErrorHandlingPolicy() {
    override fun getMinimumLoadableRetryCount(dataType: Int): Int =
        if (playedPhase()) Int.MAX_VALUE else super.getMinimumLoadableRetryCount(dataType)
}
