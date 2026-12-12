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
    fun load(baseUrl: String): StationList {
        val text = values.read(STATIONS)
        if (text != null) return try {
            StationList.read(baseUrl, text, values.read(SELECTED))
        } catch (error: StationReadException) {
            readFailed(error)
            StationList(baseUrl)
        }
        return StationList(baseUrl).also { list ->
            EarlierStations.forEach { list.update(it) }
            list.update(StationEvent.Select(EarlierStations.first().id))
            save(list)
        }
    }

    fun save(list: StationList) = values.write(list.toJson(), list.view().selected)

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

val EarlierStations = listOf(
    StationEvent.AddTyped("heycitizen", "HeyCitizen", "https://bastone.heycitizen.xyz/stream", "",
        "https://api.musicindex.org/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w"),
    // Its HLS segments carry the musicindex segment frame (Rainbrook ADR 0030).
    StationEvent.AddTyped("heycitizens-test-radio", "HeyCitizen Test Radio",
        "https://radio.heycitizen.xyz/hls/heycitizens_test_radio/live.m3u8", "",
        "https://api.musicindex.org/v1/liveitems/Nx7Pcae5FVqzwZtMDZiXFw"),
)
