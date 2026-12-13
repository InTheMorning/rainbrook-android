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

enum class OverrideSelection { Default, Amount, Never }

data class BoostOverrideSheetState(
    val target: BoostOverrideTarget,
    val name: String,
    val selection: OverrideSelection,
    val amount: BoostField,
    /** The amount when the sheet opened. Each edit compares with it, so the error names the value that stays. */
    val openAmount: Long,
    val saveError: Boolean = false,
) {
    val canSave: Boolean get() = selection != OverrideSelection.Amount || amount.error == null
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
    val overrides: List<BoostOverride>,
    val overrideSheet: BoostOverrideSheetState? = null,
)

class BoostSettingsModel(
    private val settings: BoostSettingsStorage,
    private val limits: SpendingLimitStorage,
    private val overrides: BoostOverrideStorage,
) : ViewModel() {
    val choices = dailyLimitConstants().choices
    private val mutable = MutableStateFlow(read())
    val state = mutable.asStateFlow()
    private fun read(): BoostSettingsState {
        val today = limits.today()
        val limit = limits.limit(today)
        val daily = limit.daily
        return BoostSettingsState(
            overrides = overrides.read(),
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

    fun openOverride(target: BoostOverrideTarget, name: String) {
        val choice = state.value.overrides.firstOrNull { it.target == target }?.choice
        val amount = (choice as? BoostOverrideChoice.Amount)?.sats ?: settings.amountSats
        val selection = when (choice) {
            is BoostOverrideChoice.Amount -> OverrideSelection.Amount
            BoostOverrideChoice.Never -> OverrideSelection.Never
            null -> OverrideSelection.Default
        }
        mutable.update { it.copy(overrideSheet = BoostOverrideSheetState(target, name, selection,
            BoostField(amount.toString()), amount)) }
    }

    fun selectOverride(selection: OverrideSelection) {
        mutable.update { it.copy(overrideSheet = it.overrideSheet?.copy(selection = selection, saveError = false)) }
    }

    fun editOverrideAmount(text: String) {
        mutable.update { state ->
            val sheet = state.overrideSheet ?: return@update state
            val edit = boostEditAmount(text, sheet.openAmount)
            state.copy(overrideSheet = sheet.copy(amount = BoostField(text, edit.error()), saveError = false))
        }
    }

    fun saveOverride() {
        val sheet = state.value.overrideSheet ?: return
        if (!sheet.canSave) return
        val choice = when (sheet.selection) {
            OverrideSelection.Default -> null
            OverrideSelection.Never -> BoostOverrideChoice.Never
            OverrideSelection.Amount -> {
                val edit = boostEditAmount(sheet.amount.text, sheet.openAmount)
                if (edit !is BoostNumberEdit.Valid) return
                BoostOverrideChoice.Amount(edit.value)
            }
        }
        val changed = boostSetOverride(state.value.overrides, choice, sheet.target, sheet.name)
        if (changed == null || !overrides.write(changed)) {
            mutable.update { it.copy(overrideSheet = sheet.copy(saveError = true)) }
            return
        }
        mutable.update { it.copy(overrides = changed, overrideSheet = null) }
    }

    fun cancelOverride() {
        mutable.update { it.copy(overrideSheet = null) }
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

    // A number field stores its value only when the edit ends (IME Done or focus loss).
    // While the listener types, the lib error names the value from before the edit.
    fun editAmountSats(text: String) {
        mutable.update { it.copy(amountSats = BoostField(text, boostEditAmount(text, settings.amountSats).error())) }
    }

    fun commitAmountSats() {
        val edit = boostEditAmount(state.value.amountSats.text, settings.amountSats)
        if (edit is BoostNumberEdit.Valid) settings.amountSats = edit.value
        mutable.update { it.copy(amountSats = it.amountSats.copy(error = edit.error()), storedAmountSats = settings.amountSats) }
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
        mutable.update { it.copy(minimumPlaySeconds = BoostField(text, boostEditMinimumPlaySeconds(text, settings.minimumPlaySeconds).error())) }
    }

    fun commitMinimumPlaySeconds() {
        val edit = boostEditMinimumPlaySeconds(state.value.minimumPlaySeconds.text, settings.minimumPlaySeconds)
        if (edit is BoostNumberEdit.Valid) settings.minimumPlaySeconds = edit.value
        mutable.update { it.copy(minimumPlaySeconds = it.minimumPlaySeconds.copy(error = edit.error())) }
    }

    fun setStationsAndLiveItems(value: Boolean) { settings.stationsAndLiveItems = value; mutable.update { it.copy(stationsAndLiveItems = value) } }

    fun setOncePerSongEachDay(value: Boolean) { settings.oncePerSongEachDay = value; mutable.update { it.copy(oncePerSongEachDay = value) } }

    fun setMusic(value: Boolean) { settings.music = value; mutable.update { it.copy(music = value) } }

    fun setChapter(value: Boolean) { settings.chapter = value; mutable.update { it.copy(chapter = value) } }

    fun setPodcast(value: Boolean) { settings.podcast = value; mutable.update { it.copy(podcast = value) } }

    fun setOther(value: Boolean) { settings.other = value; mutable.update { it.copy(other = value) } }

    fun editCustomLimit(text: String) {
        mutable.update { it.copy(customLimit = BoostField(text, boostEditDailyLimit(text, limits.storedDailySats()).error())) }
    }

    fun commitCustomLimit() {
        if (state.value.limitChoice != LimitChoice.Custom) return
        val edit = boostEditDailyLimit(state.value.customLimit.text, limits.storedDailySats())
        if (edit is BoostNumberEdit.Valid) limits.setDailyLimit(DailyLimit.Sats(edit.value))
        mutable.update { it.copy(customLimit = it.customLimit.copy(error = edit.error())) }
    }
}

private fun BoostNumberEdit.error(): String? = (this as? BoostNumberEdit.Invalid)?.text
