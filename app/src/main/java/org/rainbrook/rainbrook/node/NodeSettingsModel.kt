package org.rainbrook.rainbrook.node

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class NodeSettingsState(
    val fields: NodeFields,
    val checking: Boolean = false,
    val result: NodeResult? = null,
)

class NodeSettingsModel(private val center: NodeCenter) : ViewModel() {
    private val stateFlow = MutableStateFlow(NodeSettingsState(center.fields.value))
    val state = stateFlow.asStateFlow()
    val services = center.services

    fun edit(fields: NodeFields) {
        if (!state.value.checking) stateFlow.value = NodeSettingsState(fields)
    }

    fun save() = submit(state.value.fields, reset = false)
    fun reset() = submit(NodeFields(), reset = true)

    private fun submit(fields: NodeFields, reset: Boolean) {
        if (state.value.checking) return
        stateFlow.value = NodeSettingsState(fields, checking = true)
        viewModelScope.launch {
            stateFlow.value = NodeSettingsState(fields, result = center.save(fields, reset))
        }
    }
}
