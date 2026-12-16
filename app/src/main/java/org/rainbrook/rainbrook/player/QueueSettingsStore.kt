package org.rainbrook.rainbrook.player

import android.content.Context
import androidx.core.content.edit
import uniffi.musicindex_ffi.*

class QueueSettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
    // api task 025 names this key. The pinned binding does not export it.
    private val key = END_ACTION_KEY
    fun read(): QueueEndAction {
        val stored = if (preferences.contains(key)) preferences.all[key] as? String ?: "" else null
        val setting = queueEndActionSetting(stored, false)
        setting.write?.let { preferences.edit { putString(key, it) } }
        return setting.action
    }
    fun set(action: QueueEndAction) {
        preferences.edit { putString(key, queueEndActionText(action)) }
    }
    fun downloadWhatYouAdd(): Boolean = preferences.getBoolean(downloadWhatYouAddKey(), downloadWhatYouAddDefault())
    fun setDownloadWhatYouAdd(value: Boolean) { preferences.edit { putBoolean(downloadWhatYouAddKey(), value) } }
    fun chimeWhileConnecting(): Boolean = preferences.getBoolean(CHIME_KEY, true)
    fun setChimeWhileConnecting(value: Boolean) { preferences.edit { putBoolean(CHIME_KEY, value) } }
    companion object {
        const val CHIME_KEY = "rainbrook.chimeWhileConnecting"
        const val END_ACTION_KEY = "rainbrook.queue.endAction"
    }
}
