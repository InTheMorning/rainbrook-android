package org.rainbrook.rainbrook.live

import android.content.Context
import androidx.core.content.edit
import uniffi.musicindex_ffi.LiveSegment

interface LiveSegmentStore {
    fun read(): LiveSegment?
    fun set(segment: LiveSegment)

    companion object {
        const val KEY = "rainbrook.live.segment"
        fun create(context: Context): LiveSegmentStore {
            val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
            return object : LiveSegmentStore {
                override fun read() = when (preferences.all[KEY]) {
                    "myStations" -> LiveSegment.MY_STATIONS
                    "music" -> LiveSegment.MUSIC
                    "podcasts" -> LiveSegment.PODCASTS
                    else -> null
                }
                override fun set(segment: LiveSegment) {
                    val value = when (segment) {
                        LiveSegment.MY_STATIONS -> "myStations"
                        LiveSegment.MUSIC -> "music"
                        LiveSegment.PODCASTS -> "podcasts"
                    }
                    preferences.edit { putString(KEY, value) }
                }
            }
        }
    }
}
