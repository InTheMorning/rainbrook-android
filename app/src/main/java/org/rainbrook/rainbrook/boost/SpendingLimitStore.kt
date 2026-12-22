package org.rainbrook.rainbrook.boost

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import uniffi.musicindex_ffi.*

interface SpendingLimitStorage {
    fun changes(): Flow<Unit> = flowOf(Unit)
    fun today(): String
    fun limit(today: String = today()): SpendingLimit
    fun storedDailySats(): Long
    fun setDailyLimit(value: DailyLimit)
    /** Adds the spent sats to the day total through the lib rule `spendingLimitRecording`. */
    fun record(sats: Long, day: String = today())
}

class SpendingLimitStore(
    private val preferences: SharedPreferences,
    private val clock: Clock? = null,
    private val context: Context? = null,
) : SpendingLimitStorage {
    constructor(context: Context) : this(context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE),
        context = context.applicationContext)

    override fun changes(): Flow<Unit> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == SPENT_SATS || key == SPENT_DAY) trySend(Unit)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { trySend(Unit) }
        }
        context?.let {
            ContextCompat.registerReceiver(it, receiver, IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(Unit)
        awaitClose {
            preferences.unregisterOnSharedPreferenceChangeListener(listener)
            context?.unregisterReceiver(receiver)
        }
    }

    private fun number(key: String) = (preferences.all[key] as? Long) ?: (preferences.all[key] as? Int)?.toLong()
    override fun today(): String = LocalDate.now(clock ?: Clock.systemDefaultZone()).let { dayKey(it.year, it.monthValue, it.dayOfMonth) }
    override fun limit(today: String): SpendingLimit = spendingLimitFromStored(
        (if (preferences.contains("rainbrook.dailyLimitSats")) number("rainbrook.dailyLimitSats") ?: 0L else null), preferences.getBoolean("rainbrook.dailyLimitOff", false),
        number(SPENT_SATS), preferences.getString(SPENT_DAY, null), today,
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
            putLong(SPENT_SATS, updated.spentSats)
            putString(SPENT_DAY, updated.day)
        }
    }
    private companion object {
        const val SPENT_SATS = "rainbrook.spentSats"
        const val SPENT_DAY = "rainbrook.spentDay"
    }
}
