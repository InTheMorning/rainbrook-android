package org.rainbrook.rainbrook.player

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import uniffi.musicindex_ffi.*

enum class PlayButtonAction(internal val key: String) {
    PLAY("play"),
    PLAY_NEXT("playNext"),
    ADD_TO_QUEUE("addToQueue"),
}

enum class SeekBarStyle(internal val key: String) {
    COLORS("colors"),
    PLAIN("plain"),
}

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
    fun playButtonAction(): PlayButtonAction {
        val stored = preferences.all[PLAY_BUTTON_KEY]
        return PlayButtonAction.entries.firstOrNull { it.key == stored } ?: PlayButtonAction.PLAY
    }

    fun setPlayButtonAction(action: PlayButtonAction) {
        preferences.edit { putString(PLAY_BUTTON_KEY, action.key) }
    }

    fun seekBarStyle(): SeekBarStyle {
        val stored = preferences.all[SEEK_BAR_KEY]
        return SeekBarStyle.entries.firstOrNull { it.key == stored } ?: SeekBarStyle.PLAIN
    }

    fun setSeekBarStyle(style: SeekBarStyle) {
        preferences.edit { putString(SEEK_BAR_KEY, style.key) }
    }

    fun chimeWhileConnecting(): Boolean = preferences.getBoolean(CHIME_KEY, true)
    fun setChimeWhileConnecting(value: Boolean) { preferences.edit { putBoolean(CHIME_KEY, value) } }

    fun streamQuality(): StreamQuality = readStreamQuality(preferences.all[STREAM_QUALITY_KEY])

    fun setStreamQuality(value: StreamQuality) {
        preferences.edit { putString(STREAM_QUALITY_KEY, value.key) }
    }

    internal fun observeStreamQuality(onChange: (StreamQuality) -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == STREAM_QUALITY_KEY || key == null) onChange(streamQuality())
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onChange(streamQuality())
        return { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun hlsBufferSeconds(): Int = readHlsBufferSeconds(preferences.all[HLS_BUFFER_KEY])

    fun setHlsBufferSeconds(value: Int) {
        require(value in HLS_BUFFER_CHOICES)
        preferences.edit { putInt(HLS_BUFFER_KEY, value) }
    }

    internal fun streamPlaySettings(): StreamPlaySettings {
        val values = preferences.all
        return StreamPlaySettings(readStreamQuality(values[STREAM_QUALITY_KEY]), readHlsBufferSeconds(values[HLS_BUFFER_KEY]))
    }

    private fun readStreamQuality(value: Any?): StreamQuality =
        StreamQuality.entries.firstOrNull { it.key == value } ?: StreamQuality.MEDIUM

    private fun readHlsBufferSeconds(value: Any?): Int =
        (value as? Int)?.takeIf { it in HLS_BUFFER_CHOICES } ?: DEFAULT_HLS_BUFFER_SECONDS

    companion object {
        const val CHIME_KEY = "rainbrook.chimeWhileConnecting"
        internal const val PLAY_BUTTON_KEY = "rainbrook.queue.playButton"
        private const val SEEK_BAR_KEY = "rainbrook.player.seekBar"
        const val END_ACTION_KEY = "rainbrook.queue.endAction"
        internal const val STREAM_QUALITY_KEY = "rainbrook.streamQuality"
        internal const val HLS_BUFFER_KEY = "rainbrook.hlsBufferSeconds"
        internal const val DEFAULT_HLS_BUFFER_SECONDS = 30
        internal val HLS_BUFFER_CHOICES = listOf(10, 30, 60, 90)
    }
}

class DownloadSettingsStore(context: Context) {
    private val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
    private val defaults = defaultDownloadSettings()
    private val musicAutoKey = downloadWhatYouAddKey()
    private val podcastsAutoKey = "rainbrook.download.podcasts.autoDownload"
    private val musicWifiKey = "rainbrook.download.music.wifiOnly"
    private val podcastsWifiKey = "rainbrook.download.podcasts.wifiOnly"
    private val current = MutableStateFlow(DownloadSettings(
        music = DownloadTypeSettings(
            preferences.getBoolean(musicAutoKey, defaults.music.autoDownload),
            preferences.getBoolean(musicWifiKey, defaults.music.wifiOnly),
        ),
        podcasts = DownloadTypeSettings(
            preferences.getBoolean(podcastsAutoKey, defaults.podcasts.autoDownload),
            preferences.getBoolean(podcastsWifiKey, defaults.podcasts.wifiOnly),
        ),
    ))
    val settings = current.asStateFlow()

    @Synchronized
    fun set(podcasts: Boolean, autoDownload: Boolean? = null, wifiOnly: Boolean? = null) {
        val previous = current.value
        val type = if (podcasts) previous.podcasts else previous.music
        val updated = type.copy(autoDownload = autoDownload ?: type.autoDownload, wifiOnly = wifiOnly ?: type.wifiOnly)
        preferences.edit {
            autoDownload?.let { putBoolean(if (podcasts) podcastsAutoKey else musicAutoKey, it) }
            wifiOnly?.let { putBoolean(if (podcasts) podcastsWifiKey else musicWifiKey, it) }
        }
        current.value = if (podcasts) previous.copy(podcasts = updated) else previous.copy(music = updated)
    }
}
