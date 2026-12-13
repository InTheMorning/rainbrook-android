package org.rainbrook.rainbrook.boost

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import uniffi.musicindex_ffi.*

interface BoostOverrideStorage {
    fun read(): List<BoostOverride>
    fun write(overrides: List<BoostOverride>): Boolean
}

class BoostOverrideStore(private val preferences: SharedPreferences) : BoostOverrideStorage {
    constructor(context: Context) : this(context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE))

    override fun read(): List<BoostOverride> {
        val bytes = preferences.getString(KEY, null)?.toByteArray(Charsets.UTF_8) ?: byteArrayOf()
        val stored = boostReadOverrides(bytes)
        if (stored.rewrite) write(stored.overrides)
        return stored.overrides
    }

    // The KTX edit function returns Unit. The store needs the commit result to report a save error.
    @SuppressLint("UseKtx")
    override fun write(overrides: List<BoostOverride>): Boolean {
        val bytes = boostWriteOverrides(overrides) ?: return false
        return preferences.edit().putString(KEY, bytes.toString(Charsets.UTF_8)).commit()
    }

    companion object {
        const val KEY = "rainbrook.autoBoost.overrides"
    }
}
