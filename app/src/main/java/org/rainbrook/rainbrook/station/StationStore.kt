package org.rainbrook.rainbrook.station

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import uniffi.musicindex_ffi.*

interface StationValues {
    fun read(key: String): String?
    fun write(json: String, selected: String?)
}

class StationStore(
    private val values: StationValues,
    private val readFailed: (StationReadException) -> Unit = { Log.e("Rainbrook", "Cannot read stations", it) },
) {
    fun load(baseUrl: String, language: String): StationList {
        val text = values.read(STATIONS)
        if (text != null) return try {
            StationList.read(baseUrl, text, values.read(SELECTED), language)
        } catch (error: StationReadException) {
            readFailed(error)
            StationList(baseUrl)
        }
        return StationList(baseUrl)
    }

    fun save(list: StationList, language: String) = values.write(list.toJson(), list.view(language).selected)

    companion object {
        const val STATIONS = "rainbrook.stations"
        const val SELECTED = "rainbrook.selectedStationID"
        fun create(context: Context): StationStore {
            val preferences = context.applicationContext.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
            return StationStore(object : StationValues {
                override fun read(key: String) = preferences.getString(key, null)
                override fun write(json: String, selected: String?) {
                    preferences.edit { putString(STATIONS, json); putString(SELECTED, selected) }
                }
            })
        }
    }
}
