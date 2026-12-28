package org.rainbrook.rainbrook.push

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import org.rainbrook.rainbrook.RainbrookApplication
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.INSTANCE_DEFAULT
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.UnifiedPush
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage
import uniffi.musicindex_ffi.DeviceAddress
import uniffi.musicindex_ffi.pushMessage
import uniffi.musicindex_ffi.PushMessage as RainbrookMessage

internal interface PushServices {
    fun available(): Boolean
    fun savedDistributor(): String?
    fun distributorName(id: String): String = id
    fun isEmbedded(id: String): Boolean = false
    fun register(vapidKey: String): Boolean
}

internal class UnifiedPushServices(
    private val context: Context,
    private val hasDistributors: () -> Boolean = { UnifiedPush.getDistributors(context).isNotEmpty() },
    private val readDistributor: () -> String? = { UnifiedPush.getSavedDistributor(context) },
    private val registerEndpoint: (String) -> Unit = { UnifiedPush.register(context, INSTANCE_DEFAULT, null, it) },
) : PushServices {
    override fun available(): Boolean = try {
        hasDistributors()
    } catch (_: Exception) {
        false
    }

    override fun savedDistributor(): String? = try {
        readDistributor()
    } catch (_: Exception) {
        null
    }

    override fun isEmbedded(id: String): Boolean = id == context.packageName

    override fun distributorName(id: String): String = try {
        val packages = context.packageManager
        packages.getApplicationLabel(packages.getApplicationInfo(id, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        id
    } catch (_: SecurityException) {
        id
    }

    override fun register(vapidKey: String): Boolean = try {
        registerEndpoint(vapidKey)
        true
    } catch (_: Exception) {
        false
    }

    fun choose(activity: Activity, done: (Boolean) -> Unit) =
        UnifiedPush.tryUseCurrentOrDefaultDistributor(activity, done)

    fun pick(activity: Activity, done: (Boolean) -> Unit) =
        UnifiedPush.tryPickDistributor(activity, done)
}

class RainbrookPushService : PushService() {
    private val app get() = application as RainbrookApplication

    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        if (instance != INSTANCE_DEFAULT) return
        app.push.endpoint(endpoint.pubKeySet?.let { DeviceAddress.WebPush(endpoint.url, it.pubKey, it.auth) })
    }

    override fun onUnregistered(instance: String) {
        if (instance == INSTANCE_DEFAULT) app.push.unregistered()
    }

    override fun onRegistrationFailed(reason: FailedReason, instance: String) {
        if (instance == INSTANCE_DEFAULT) app.push.registrationFailed(reason)
    }

    override fun onMessage(message: PushMessage, instance: String) {
        if (instance != INSTANCE_DEFAULT || !message.decrypted) return
        when (val content = pushMessage(message.content)) {
            is RainbrookMessage.Code -> app.push.code(content)
            is RainbrookMessage.Live -> PushNotifier(this).show(content)
            null -> Unit
        }
    }
}
