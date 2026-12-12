package org.rainbrook.rainbrook.live

import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.LiveSegment

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveSegmentStoreTest {
    @Test fun missingAndUnknownValuesHaveNoSelectionAndAllSegmentsSurviveRestart() {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        assertNull(LiveSegmentStore.create(context).read())
        preferences.edit().putString(LiveSegmentStore.KEY, "unknown").commit()
        assertNull(LiveSegmentStore.create(context).read())
        listOf(LiveSegment.MY_STATIONS to "myStations", LiveSegment.MUSIC to "music",
            LiveSegment.PODCASTS to "podcasts").forEach { (segment, text) ->
            LiveSegmentStore.create(context).set(segment)
            assertEquals(text, preferences.getString(LiveSegmentStore.KEY, null))
            assertEquals(segment, LiveSegmentStore.create(context).read())
        }
    }
}
