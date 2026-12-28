package org.rainbrook.rainbrook.push

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope

internal val LocalPushPermission = staticCompositionLocalOf<PushPermission?> { null }
internal val LocalPushNotReady = staticCompositionLocalOf<() -> Unit> { {} }

internal class PushPermission(private val activity: ComponentActivity) {
    private class RequestState : ViewModel() {
        var answer: ((Boolean) -> Unit)? = null
        val changes = PushChanges(viewModelScope)
    }

    private val state by lazy {
        ViewModelProvider(activity, object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                checkNotNull(modelClass.cast(RequestState()))
        })[RequestState::class.java]
    }
    private val request = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val done = state.answer
        state.answer = null
        done?.invoke(granted && allowed(activity))
    }

    fun change(on: Boolean, hasPushService: Boolean, onNoService: () -> Unit = {},
        onNotReady: (() -> Unit)? = null, apply: suspend () -> Unit) =
        state.changes.change(on, hasPushService, ::ask, onNoService, onNotReady, apply)

    fun ask(done: (Boolean) -> Unit) {
        if (state.answer != null) return
        when {
            allowed(activity) -> done(true)
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> done(false)
            else -> {
                state.answer = done
                try {
                    request.launch(Manifest.permission.POST_NOTIFICATIONS)
                } catch (_: IllegalStateException) {
                    state.answer = null
                    done(false)
                }
            }
        }
    }

    companion object {
        fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}
