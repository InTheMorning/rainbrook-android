package org.rainbrook.rainbrook

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LabelLanguage(initial: String) {
    private val state = MutableStateFlow(initial)
    val tag: StateFlow<String> = state.asStateFlow()

    fun update(tag: String) {
        state.value = tag
    }
}
