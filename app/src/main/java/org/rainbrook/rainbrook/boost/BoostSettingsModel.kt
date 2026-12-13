package org.rainbrook.rainbrook.boost

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uniffi.musicindex_ffi.*

data class BoostField(val text: String, val error: String? = null)
sealed interface LimitChoice {
    data class Amount(val sats: Long) : LimitChoice
    data object Custom : LimitChoice
    data object NoLimit : LimitChoice
}

data class BoostSettingsState(
    val isEnabled: Boolean,
    val amountSats: BoostField,
    val message: BoostField,
    val senderName: BoostField,
    val appName: BoostField,
    val minimumPlaySeconds: BoostField,
    val stationsAndLiveItems: Boolean,
    val oncePerSongEachDay: Boolean,
    val music: Boolean,
    val chapter: Boolean,
    val podcast: Boolean,
    val other: Boolean,
    val storedAmountSats: Long,
    val limitChoice: LimitChoice,
    val customLimit: BoostField,
    val spentSats: Long,
)

class BoostSettingsModel(
    private val settings: BoostSettingsStorage,
    private val limits: SpendingLimitStorage,
) : ViewModel() {
    val choices = dailyLimitConstants().choices
    private val mutable = MutableStateFlow(read())
    val state = mutable.asStateFlow()
    private fun read(): BoostSettingsState {
        val today = limits.today()
        val limit = limits.limit(today)
        val daily = limit.daily
        return BoostSettingsState(
            isEnabled = settings.isEnabled,
            amountSats = BoostField(settings.amountSats.toString()),
            message = BoostField(settings.message),
            senderName = BoostField(settings.senderName),
            appName = BoostField(settings.appName),
            minimumPlaySeconds = BoostField(settings.minimumPlaySeconds.toString()),
            stationsAndLiveItems = settings.stationsAndLiveItems,
            oncePerSongEachDay = settings.oncePerSongEachDay,
            music = settings.music,
            chapter = settings.chapter,
            podcast = settings.podcast,
            other = settings.other,
            storedAmountSats = settings.amountSats,
            limitChoice = when (daily) {
                DailyLimit.NoLimit -> LimitChoice.NoLimit
                is DailyLimit.Sats -> if (daily.sats in choices) LimitChoice.Amount(daily.sats) else LimitChoice.Custom
            },
            customLimit = BoostField(limits.storedDailySats().toString()),
            spentSats = spendingLimitRecording(limit, 0, today).spentSats,
        )
    }

    fun openBoosts() {
        val stored = read()
        mutable.update { it.copy(amountSats = stored.amountSats, message = stored.message,
            senderName = stored.senderName, appName = stored.appName) }
    }
    fun openAutoBoost() {
        val stored = read()
        mutable.update { it.copy(minimumPlaySeconds = stored.minimumPlaySeconds,
            customLimit = stored.customLimit, spentSats = stored.spentSats) }
    }

    fun refreshSpent() {
        val today = limits.today()
        // The binding keeps the stored day. Its recording rule resets the total for a different day.
        val spent = spendingLimitRecording(limits.limit(today), 0, today).spentSats
        mutable.update { it.copy(spentSats = spent) }
    }

    fun selectLimit(choice: LimitChoice) {
        val daily = when (choice) {
            is LimitChoice.Amount -> DailyLimit.Sats(choice.sats)
            LimitChoice.Custom -> DailyLimit.Sats(limits.storedDailySats())
            LimitChoice.NoLimit -> DailyLimit.NoLimit
        }
        limits.setDailyLimit(daily)
        mutable.update { it.copy(limitChoice = choice, customLimit = BoostField(limits.storedDailySats().toString())) }
    }

    fun setIsEnabled(value: Boolean) { settings.isEnabled = value; mutable.update { it.copy(isEnabled = value) } }

    fun editAmountSats(text: String) {
        val error = when (val edit = boostEditAmount(text, settings.amountSats)) {
            is BoostNumberEdit.Valid -> { settings.amountSats = edit.value; null }
            is BoostNumberEdit.Invalid -> edit.text
        }
        mutable.update { it.copy(amountSats = BoostField(text, error), storedAmountSats = settings.amountSats) }
    }

    fun editMessage(text: String) {
        val error = when (val edit = boostEditMessage(text)) {
            is BoostTextEdit.Valid -> { settings.message = edit.value; null }
            is BoostTextEdit.Invalid -> edit.text
        }
        mutable.update { it.copy(message = BoostField(text, error)) }
    }

    fun editSenderName(text: String) {
        val error = when (val edit = boostEditSenderName(text)) {
            is BoostTextEdit.Valid -> { settings.senderName = edit.value; null }
            is BoostTextEdit.Invalid -> edit.text
        }
        mutable.update { it.copy(senderName = BoostField(text, error)) }
    }

    fun editAppName(text: String) {
        val error = when (val edit = boostEditAppName(text)) {
            is BoostTextEdit.Valid -> { settings.appName = edit.value; null }
            is BoostTextEdit.Invalid -> edit.text
        }
        mutable.update { it.copy(appName = BoostField(text, error)) }
    }

    fun editMinimumPlaySeconds(text: String) {
        val error = when (val edit = boostEditMinimumPlaySeconds(text, settings.minimumPlaySeconds)) {
            is BoostNumberEdit.Valid -> { settings.minimumPlaySeconds = edit.value; null }
            is BoostNumberEdit.Invalid -> edit.text
        }
        mutable.update { it.copy(minimumPlaySeconds = BoostField(text, error)) }
    }

    fun setStationsAndLiveItems(value: Boolean) { settings.stationsAndLiveItems = value; mutable.update { it.copy(stationsAndLiveItems = value) } }

    fun setOncePerSongEachDay(value: Boolean) { settings.oncePerSongEachDay = value; mutable.update { it.copy(oncePerSongEachDay = value) } }

    fun setMusic(value: Boolean) { settings.music = value; mutable.update { it.copy(music = value) } }

    fun setChapter(value: Boolean) { settings.chapter = value; mutable.update { it.copy(chapter = value) } }

    fun setPodcast(value: Boolean) { settings.podcast = value; mutable.update { it.copy(podcast = value) } }

    fun setOther(value: Boolean) { settings.other = value; mutable.update { it.copy(other = value) } }

    fun editCustomLimit(text: String) {
        val error = when (val edit = boostEditDailyLimit(text, limits.storedDailySats())) {
            is BoostNumberEdit.Valid -> { limits.setDailyLimit(DailyLimit.Sats(edit.value)); null }
            is BoostNumberEdit.Invalid -> edit.text
        }
        mutable.update { it.copy(customLimit = BoostField(text, error)) }
    }
}
