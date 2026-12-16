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

    @Test fun eachActionStaysAfterTheStoreRestarts() {
        val context = RuntimeEnvironment.getApplication()
        QueueEndAction.entries.forEach { action ->
            QueueSettingsStore(context).set(action)
            assertEquals(action, QueueSettingsStore(context).read())
        }
    }
}
