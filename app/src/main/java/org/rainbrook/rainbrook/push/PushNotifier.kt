package org.rainbrook.rainbrook.push

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PushMessage

internal data class LivePushPage(val feedGuid: String, val title: String) {
    fun page(group: MediumGroup?): Page = when (group) {
        MediumGroup.PODCAST -> Page.Podcast(feedGuid, null, title)
        else -> Page.Release(feedGuid, title)
    }
}

internal class PushNotifier(private val context: Context) {
    @SuppressLint("MissingPermission")
    fun show(message: PushMessage.Live) {
        if (!PushPermission.allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, context.getString(R.string.push_live_channel), NotificationManager.IMPORTANCE_DEFAULT,
        ))
        val title = message.feedTitle.ifEmpty { message.liveItemTitle }
        val intent = LivePushActivity.intent(context, message.feedGuid, title)
        val tap = PendingIntent.getActivity(context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setContentTitle(title.takeIf { it.isNotEmpty() }?.let { context.getString(R.string.push_live_title, it) })
            .setContentText(message.liveItemTitle.takeIf { message.feedTitle.isNotEmpty() && it.isNotEmpty() }
                ?: context.getString(R.string.push_live_now))
            .setSmallIcon(R.drawable.ic_live_notification)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .build()
        manager.notify(message.feedGuid, NOTIFICATION_ID, notification)
    }

    companion object {
        private const val CHANNEL = "live"
        private const val NOTIFICATION_ID = 1
    }
}
