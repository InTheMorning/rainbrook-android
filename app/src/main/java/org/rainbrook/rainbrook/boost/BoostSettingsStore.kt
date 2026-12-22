package org.rainbrook.rainbrook.boost

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import uniffi.musicindex_ffi.*

interface BoostSettingsStorage {
    var isEnabled: Boolean
    var amountSats: Long
    var message: String
    var senderName: String
    var minimumPlaySeconds: Long
    var stationsAndLiveItems: Boolean
    /** The scope for an episode with no songs (Rainbrook ADR 0047 §Where auto-boost applies). */
    var episodesWithoutSongs: Boolean
    var oncePerSongEachDay: Boolean
    var music: Boolean
    var chapter: Boolean
    var podcast: Boolean
    var other: Boolean
}

class BoostSettingsStore(private val preferences: SharedPreferences) : BoostSettingsStorage {
    constructor(context: Context) : this(context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE))
    init { preferences.edit { remove("rainbrook.autoBoost.appName") } }
    private val constants = boostSettingsConstants()
    private val blocks = RelayBlockSelection()
    private fun key(name: String) = "rainbrook.autoBoost.$name"
    private fun number(name: String) = (preferences.all[key(name)] as? Long) ?: (preferences.all[key(name)] as? Int)?.toLong()
    override var isEnabled: Boolean
        get() = preferences.getBoolean(key("isEnabled"), constants.defaultEnabled)
        set(value) { preferences.edit { putBoolean(key("isEnabled"), value) } }
    override var amountSats: Long
        get() = boostStoredAmountSats(number("amountSats"))
        set(value) { preferences.edit { putLong(key("amountSats"), value) } }
    override var message: String
        get() = preferences.getString(key("message"), "") ?: ""
        set(value) { preferences.edit { putString(key("message"), boostCutMessage(value)) } }
    override var senderName: String
        get() = preferences.getString(key("senderName"), "") ?: ""
        set(value) { preferences.edit { putString(key("senderName"), boostCutName(value)) } }
    override var minimumPlaySeconds: Long
        get() = boostStoredMinimumPlaySeconds(number("minimumPlaySeconds"))
        set(value) { preferences.edit { putLong(key("minimumPlaySeconds"), value) } }
    override var stationsAndLiveItems: Boolean
        get() = preferences.getBoolean(key("stationsAndLiveItems"), constants.defaultStationsAndLiveItems)
        set(value) { preferences.edit { putBoolean(key("stationsAndLiveItems"), value) } }
    override var episodesWithoutSongs: Boolean
        get() = preferences.getBoolean(key("episodesWithoutSongs"), constants.defaultEpisodesWithoutSongs)
        set(value) { preferences.edit { putBoolean(key("episodesWithoutSongs"), value) } }
    override var oncePerSongEachDay: Boolean
        get() = preferences.getBoolean(key("oncePerSongEachDay"), constants.defaultOncePerSongEachDay)
        set(value) { preferences.edit { putBoolean(key("oncePerSongEachDay"), value) } }
    override var music: Boolean
        get() = preferences.getBoolean(key("liveBlocks.music"), blocks.music)
        set(value) { preferences.edit { putBoolean(key("liveBlocks.music"), value) } }
    override var chapter: Boolean
        get() = preferences.getBoolean(key("liveBlocks.chapter"), blocks.chapter)
        set(value) { preferences.edit { putBoolean(key("liveBlocks.chapter"), value) } }
    override var podcast: Boolean
        get() = preferences.getBoolean(key("liveBlocks.podcast"), blocks.podcast)
        set(value) { preferences.edit { putBoolean(key("liveBlocks.podcast"), value) } }
    override var other: Boolean
        get() = preferences.getBoolean(key("liveBlocks.other"), blocks.other)
        set(value) { preferences.edit { putBoolean(key("liveBlocks.other"), value) } }
}
