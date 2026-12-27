@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook

import android.content.Context
import android.content.Intent
import androidx.media3.session.MediaButtonReceiver
import org.rainbrook.rainbrook.download.DownloadCenter
import org.rainbrook.rainbrook.live.LiveModel
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.hasLaunchItem
import org.rainbrook.rainbrook.player.isUnplayableQueueItem
import org.rainbrook.rainbrook.player.launchShownFor
import org.rainbrook.rainbrook.player.queueMediaItem
import org.rainbrook.rainbrook.station.StationsModel
import uniffi.musicindex_ffi.LaunchShown

class ResumeReceiver : MediaButtonReceiver() {
    override fun shouldStartForegroundService(context: Context, intent: Intent): Boolean {
        PlaybackCenter.initialize(context)
        StationsModel.initialize(context)
        val current = PlaybackCenter.queue.value.current
        val shown = launchShownFor(
            PlaybackCenter.lastSource, StationsModel.shared.views.value.rows, LiveModel.knownLiveRows(), current != null,
        )
        val queueCanPlay = when (shown) {
            LaunchShown.QueueItem, LaunchShown.WaitForLive -> current?.let {
                !queueMediaItem(it, DownloadCenter.get(context).source(it)).isUnplayableQueueItem()
            } == true
            else -> false
        }
        return hasLaunchItem(shown, queueCanPlay)
    }
}
