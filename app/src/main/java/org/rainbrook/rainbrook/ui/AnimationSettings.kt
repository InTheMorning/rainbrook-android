package org.rainbrook.rainbrook.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal object MotionSettings {
    private val lock = Any()
    private var started = false
    private val mutableReduceMotion = MutableStateFlow(false)
    private val mutablePowerSaveMode = MutableStateFlow(false)

    val reduceMotion: StateFlow<Boolean> get() = mutableReduceMotion.asStateFlow()
    val powerSaveMode: StateFlow<Boolean> get() = mutablePowerSaveMode.asStateFlow()

    fun start(context: Context) {
        synchronized(lock) {
            if (started) return
            started = true
            val application = context.applicationContext
            val resolver = application.contentResolver
            val setting = Settings.Global.ANIMATOR_DURATION_SCALE
            fun readReduceMotion() = Settings.Global.getFloat(resolver, setting, 1f) == 0f
            val power = application.getSystemService(PowerManager::class.java)
            mutableReduceMotion.value = readReduceMotion()
            mutablePowerSaveMode.value = power.isPowerSaveMode
            resolver.registerContentObserver(Settings.Global.getUriFor(setting), false,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        mutableReduceMotion.value = readReduceMotion()
                    }
                })
            ContextCompat.registerReceiver(application, object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    mutablePowerSaveMode.value = power.isPowerSaveMode
                }
            }, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    /** Robolectric gives each test a new application. A test calls this first, so the object reads the new one. */
    internal fun resetForTest() {
        synchronized(lock) { started = false }
    }
}

@Composable
internal fun rememberReduceMotion(): Boolean {
    MotionSettings.start(LocalContext.current)
    val value by MotionSettings.reduceMotion.collectAsState()
    return value
}

@Composable
internal fun rememberPowerSaveMode(): Boolean {
    MotionSettings.start(LocalContext.current)
    val value by MotionSettings.powerSaveMode.collectAsState()
    return value
}
