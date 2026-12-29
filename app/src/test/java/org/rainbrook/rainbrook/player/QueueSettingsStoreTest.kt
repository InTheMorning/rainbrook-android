package org.rainbrook.rainbrook.player

import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.QueueEndAction

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QueueSettingsStoreTest {
    @Test fun absentUnknownAndWrongTypesUseTheBindingDefault() {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        assertEquals(QueueEndAction.STOP, QueueSettingsStore(context).read())
        assertEquals("stop", preferences.getString(QueueSettingsStore.END_ACTION_KEY, null))
        preferences.edit().putInt(QueueSettingsStore.END_ACTION_KEY, 7).commit()
        assertEquals(QueueEndAction.STOP, QueueSettingsStore(context).read())
        preferences.edit().putString(QueueSettingsStore.END_ACTION_KEY, "unknown").commit()
        assertEquals(QueueEndAction.STOP, QueueSettingsStore(context).read())
    }

    @Test fun chimeDefaultsToOnAndKeepsEachWrittenValue() {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        assertTrue(QueueSettingsStore(context).chimeWhileConnecting())
        listOf(false, true).forEach { enabled ->
            QueueSettingsStore(context).setChimeWhileConnecting(enabled)
            assertEquals(enabled, QueueSettingsStore(context).chimeWhileConnecting())
            assertEquals(enabled, preferences.getBoolean("rainbrook.chimeWhileConnecting", !enabled))
        }
    }

    @Test fun streamSettingsDefaultForAbsentUnknownAndWrongTypes() {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
        val store = QueueSettingsStore(context)
        val defaults = StreamPlaySettings(StreamQuality.MEDIUM, 30)
        preferences.edit().clear().commit()
        assertEquals(defaults, store.streamPlaySettings())
        preferences.edit().putString("rainbrook.streamQuality", "auto").putInt("rainbrook.hlsBufferSeconds", 50).commit()
        assertEquals(defaults, store.streamPlaySettings())
        preferences.edit().putInt("rainbrook.streamQuality", 1).putString("rainbrook.hlsBufferSeconds", "60").commit()
        assertEquals(defaults, store.streamPlaySettings())
    }

    @Test fun streamSettingsPersistAndEachPlayKeepsItsSnapshot() {
        val context = RuntimeEnvironment.getApplication()
        val store = QueueSettingsStore(context)
        store.setStreamQuality(StreamQuality.MEDIUM)
        store.setHlsBufferSeconds(30)
        val initial = store.streamPlaySettings()
        val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
        for (quality in StreamQuality.entries) {
            store.setStreamQuality(quality)
            assertEquals(quality, QueueSettingsStore(context).streamQuality())
            assertEquals(quality.key, preferences.getString("rainbrook.streamQuality", null))
        }
        for (seconds in listOf(10, 30, 60, 90)) {
            store.setHlsBufferSeconds(seconds)
            assertEquals(seconds, QueueSettingsStore(context).hlsBufferSeconds())
            assertEquals(seconds, preferences.getInt("rainbrook.hlsBufferSeconds", -1))
        }
        assertEquals(StreamPlaySettings(StreamQuality.MEDIUM, 30), initial)
        assertEquals(StreamPlaySettings(StreamQuality.LOW, 90), store.streamPlaySettings())
    }

    @Test fun thePlayButtonDefaultsToPlayAndKeepsEachSetting() {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
        val key = "rainbrook.queue.playButton"
        preferences.edit().remove(key).commit()
        assertEquals(PlayButtonAction.PLAY, QueueSettingsStore(context).playButtonAction())
        preferences.edit().putString(key, "unknown").commit()
        assertEquals(PlayButtonAction.PLAY, QueueSettingsStore(context).playButtonAction())
        preferences.edit().putInt(key, 7).commit()
        assertEquals(PlayButtonAction.PLAY, QueueSettingsStore(context).playButtonAction())
        val values = mapOf(PlayButtonAction.PLAY to "play", PlayButtonAction.PLAY_NEXT to "playNext",
            PlayButtonAction.ADD_TO_QUEUE to "addToQueue")
        for ((action, value) in values) {
            QueueSettingsStore(context).setPlayButtonAction(action)
            assertEquals(value, preferences.getString(key, null))
            assertEquals(action, QueueSettingsStore(context).playButtonAction())
        }
    }

    @Test fun theSeekBarDefaultsToColorsAndKeepsEachSetting() {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
        val key = "rainbrook.player.seekBar"
        val store = QueueSettingsStore(context)
        preferences.edit().remove(key).commit()
        assertEquals(SeekBarStyle.COLORS, store.seekBarStyle())
        preferences.edit().putString(key, "unknown").commit()
        assertEquals(SeekBarStyle.COLORS, store.seekBarStyle())
        preferences.edit().putInt(key, 7).commit()
        assertEquals(SeekBarStyle.COLORS, store.seekBarStyle())

        val values = mapOf(SeekBarStyle.COLORS to "colors", SeekBarStyle.PLAIN to "plain")
        for ((style, value) in values) {
            store.setSeekBarStyle(style)
            assertEquals(value, preferences.getString(key, null))
            assertEquals(style, QueueSettingsStore(context).seekBarStyle())
        }
    }

    @Test fun eachActionStaysAfterTheStoreRestarts() {
        val context = RuntimeEnvironment.getApplication()
        QueueEndAction.entries.forEach { action ->
            QueueSettingsStore(context).set(action)
            assertEquals(action, QueueSettingsStore(context).read())
        }
    }
}
