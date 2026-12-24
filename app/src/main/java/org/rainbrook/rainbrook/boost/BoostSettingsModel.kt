package org.rainbrook.rainbrook.boost

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uniffi.musicindex_ffi.*

data class BoostField(val text: String, val error: BoostFieldError? = null)

sealed interface BoostFieldError {
    data class Amount(val input: String, val stored: Long) : BoostFieldError {
        internal fun edit(language: String) = boostEditAmount(input, stored, language)
    }
    data class MinimumPlaySeconds(val input: String, val stored: Long) : BoostFieldError {
        internal fun edit(language: String) = boostEditMinimumPlaySeconds(input, stored, language)
    }
    data class DailyLimit(val input: String, val stored: Long) : BoostFieldError {
        internal fun edit(language: String) = boostEditDailyLimit(input, stored, language)
    }
    data class Message(val input: String) : BoostFieldError {
        internal fun edit(language: String) = boostEditMessage(input, language)
    }
    data class SenderName(val input: String) : BoostFieldError {
        internal fun edit(language: String) = boostEditSenderName(input, language)
    }

    fun text(language: String): String? = when (this) {
        is Amount -> (edit(language) as? BoostNumberEdit.Invalid)?.text
        is MinimumPlaySeconds -> (edit(language) as? BoostNumberEdit.Invalid)?.text
        is DailyLimit -> (edit(language) as? BoostNumberEdit.Invalid)?.text
        is Message -> (edit(language) as? BoostTextEdit.Invalid)?.text
        is SenderName -> (edit(language) as? BoostTextEdit.Invalid)?.text
    }
}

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
    val minimumPlaySeconds: BoostField,
    val stationsAndLiveItems: Boolean,
    val episodesWithoutSongs: Boolean,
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
            minimumPlaySeconds = BoostField(settings.minimumPlaySeconds.toString()),
            stationsAndLiveItems = settings.stationsAndLiveItems,
            episodesWithoutSongs = settings.episodesWithoutSongs,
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
            val error = BoostFieldError.Amount(text, sheet.openAmount).ifInvalid()
            state.copy(overrideSheet = sheet.copy(amount = BoostField(text, error), saveError = false))
        }
    }

    fun saveOverride() {
        val sheet = state.value.overrideSheet ?: return
        if (!sheet.canSave) return
        val choice = when (sheet.selection) {
            OverrideSelection.Default -> null
            OverrideSelection.Never -> BoostOverrideChoice.Never
            OverrideSelection.Amount -> {
                val edit = boostEditAmount(sheet.amount.text, sheet.openAmount, "en")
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
            senderName = stored.senderName) }
    }
    fun openAutoBoost() {
        val stored = read()
        mutable.update { it.copy(minimumPlaySeconds = stored.minimumPlaySeconds,
            customLimit = stored.customLimit, spentSats = stored.spentSats) }
    }

    suspend fun observeSpent() { limits.changes().collect { refreshSpent() } }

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
        val error = BoostFieldError.Amount(text, settings.amountSats).ifInvalid()
        mutable.update { it.copy(amountSats = BoostField(text, error)) }
    }

    fun commitAmountSats() {
        val error = BoostFieldError.Amount(state.value.amountSats.text, settings.amountSats)
        val edit = error.edit("en")
        if (edit is BoostNumberEdit.Valid) settings.amountSats = edit.value
        mutable.update { it.copy(amountSats = it.amountSats.copy(error = error.takeIf { edit is BoostNumberEdit.Invalid }),
            storedAmountSats = settings.amountSats) }
    }

    fun editMessage(text: String) {
        val refused = BoostFieldError.Message(text)
        val error = when (val edit = refused.edit("en")) {
            is BoostTextEdit.Valid -> { settings.message = edit.value; null }
            is BoostTextEdit.Invalid -> refused
        }
        mutable.update { it.copy(message = BoostField(text, error)) }
    }

    fun editSenderName(text: String) {
        val refused = BoostFieldError.SenderName(text)
        val error = when (val edit = refused.edit("en")) {
            is BoostTextEdit.Valid -> { settings.senderName = edit.value; null }
            is BoostTextEdit.Invalid -> refused
        }
        mutable.update { it.copy(senderName = BoostField(text, error)) }
    }

    fun editMinimumPlaySeconds(text: String) {
        val error = BoostFieldError.MinimumPlaySeconds(text, settings.minimumPlaySeconds).ifInvalid()
        mutable.update { it.copy(minimumPlaySeconds = BoostField(text, error)) }
    }

    fun commitMinimumPlaySeconds() {
        val error = BoostFieldError.MinimumPlaySeconds(state.value.minimumPlaySeconds.text, settings.minimumPlaySeconds)
        val edit = error.edit("en")
        if (edit is BoostNumberEdit.Valid) settings.minimumPlaySeconds = edit.value
        mutable.update { it.copy(minimumPlaySeconds = it.minimumPlaySeconds.copy(error = error.takeIf { edit is BoostNumberEdit.Invalid })) }
    }

    fun setStationsAndLiveItems(value: Boolean) { settings.stationsAndLiveItems = value; mutable.update { it.copy(stationsAndLiveItems = value) } }

    fun setEpisodesWithoutSongs(value: Boolean) { settings.episodesWithoutSongs = value; mutable.update { it.copy(episodesWithoutSongs = value) } }

    fun setOncePerSongEachDay(value: Boolean) { settings.oncePerSongEachDay = value; mutable.update { it.copy(oncePerSongEachDay = value) } }

    fun setMusic(value: Boolean) { settings.music = value; mutable.update { it.copy(music = value) } }

    fun setChapter(value: Boolean) { settings.chapter = value; mutable.update { it.copy(chapter = value) } }

    fun setPodcast(value: Boolean) { settings.podcast = value; mutable.update { it.copy(podcast = value) } }

    fun setOther(value: Boolean) { settings.other = value; mutable.update { it.copy(other = value) } }

    fun editCustomLimit(text: String) {
        val error = BoostFieldError.DailyLimit(text, limits.storedDailySats()).ifInvalid()
        mutable.update { it.copy(customLimit = BoostField(text, error)) }
    }

    fun commitCustomLimit() {
        if (state.value.limitChoice != LimitChoice.Custom) return
        val error = BoostFieldError.DailyLimit(state.value.customLimit.text, limits.storedDailySats())
        val edit = error.edit("en")
        if (edit is BoostNumberEdit.Valid) limits.setDailyLimit(DailyLimit.Sats(edit.value))
        mutable.update { it.copy(customLimit = it.customLimit.copy(error = error.takeIf { edit is BoostNumberEdit.Invalid })) }
    }
}

private fun BoostFieldError.ifInvalid(): BoostFieldError? = takeIf { text("en") != null }
