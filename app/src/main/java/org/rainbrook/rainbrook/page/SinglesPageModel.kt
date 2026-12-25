package org.rainbrook.rainbrook.page

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import uniffi.musicindex_ffi.SinglesPage

/**
 * The open page of a group of singles (musicindex ADR 0169 R-SINGLES-6). It keeps the group that the person opened,
 * so a newer single in the list does not change the page (item 6).
 */
class SinglesPageModel(
    groupId: String,
    read: suspend (groupId: String, language: String) -> SinglesPage?,
    scope: CoroutineScope,
    language: StateFlow<String>,
) : OpenPage {
    private val state = MutableStateFlow<SinglesPage?>(null)
    val views = state.asStateFlow()
    private val missingState = MutableStateFlow(false)
    /** The list no longer has the group, for example after the system stopped the app. */
    val missing = missingState.asStateFlow()

    private val job = scope.launch {
        language.collect { tag ->
            val next = read(groupId, tag)
            val shown = state.value
            when {
                // The group can change in the list after the open. A language change then keeps the texts of the page.
                shown != null -> if (next != null && next.rows.map { it.feedGuid } == shown.rows.map { it.feedGuid }) state.value = next
                next != null -> state.value = next
                else -> missingState.value = true
            }
        }
    }

    override fun pause() = Unit
    override fun resume() = Unit
    override fun close() = job.cancel()
}
