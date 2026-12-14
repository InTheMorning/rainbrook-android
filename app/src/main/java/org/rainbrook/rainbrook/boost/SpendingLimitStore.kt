package org.rainbrook.rainbrook.boost

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.Clock
import java.time.LocalDate
import uniffi.musicindex_ffi.*

interface SpendingLimitStorage {
    fun today(): String
    fun limit(today: String = today()): SpendingLimit
    fun storedDailySats(): Long
    fun setDailyLimit(value: DailyLimit)
    /** Adds the spent sats to the day total through the lib rule `spendingLimitRecording`. */
    fun record(sats: Long, day: String = today())
}

class SpendingLimitStore(
    private val preferences: SharedPreferences,
    private val clock: Clock = Clock.systemDefaultZone(),
) : SpendingLimitStorage {
    constructor(context: Context) : this(context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE))
    private fun number(key: String) = (preferences.all[key] as? Long) ?: (preferences.all[key] as? Int)?.toLong()
    override fun today(): String = LocalDate.now(clock).let { dayKey(it.year, it.monthValue, it.dayOfMonth) }
    override fun limit(today: String): SpendingLimit = spendingLimitFromStored(
        (if (preferences.contains("rainbrook.dailyLimitSats")) number("rainbrook.dailyLimitSats") ?: 0L else null), preferences.getBoolean("rainbrook.dailyLimitOff", false),
        number("rainbrook.spentSats"), preferences.getString("rainbrook.spentDay", null), today,
    )
    override fun storedDailySats(): Long = uniffi.musicindex_ffi.storedDailySats(number("rainbrook.dailyLimitSats"))
    override fun setDailyLimit(value: DailyLimit) {
        preferences.edit {
            when (value) {
                is DailyLimit.Sats -> { putLong("rainbrook.dailyLimitSats", value.sats); putBoolean("rainbrook.dailyLimitOff", false) }
                DailyLimit.NoLimit -> putBoolean("rainbrook.dailyLimitOff", true)
            }
        }
    }
    override fun record(sats: Long, day: String) {
        val updated = spendingLimitRecording(limit(day), sats, day)
        preferences.edit {
            putLong("rainbrook.spentSats", updated.spentSats)
            putString("rainbrook.spentDay", updated.day)
        }
    }
}
