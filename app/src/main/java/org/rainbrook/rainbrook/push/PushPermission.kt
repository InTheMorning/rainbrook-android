package org.rainbrook.rainbrook.push

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat

internal class PushPermission(private val activity: ComponentActivity) {
    private var answer: ((Boolean) -> Unit)? = null
    private val request = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val done = answer
        answer = null
        done?.invoke(granted && allowed(activity))
    }

    fun ask(done: (Boolean) -> Unit) {
        when {
            allowed(activity) -> done(true)
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> done(false)
            else -> {
                answer = done
                request.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    companion object {
        fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}
