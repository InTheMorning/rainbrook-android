package org.rainbrook.rainbrook.search

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uniffi.musicindex_ffi.NodeOptions
import uniffi.musicindex_ffi.NodeOptionsEvent
import uniffi.musicindex_ffi.NodeOptionsRead
import uniffi.musicindex_ffi.NodeOptionsView

class NodeOptionsModel(
    val base: String,
    http: ListHttp,
    clock: () -> Long,
    scope: CoroutineScope,
    events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    language: StateFlow<String>,
) {
    private val runner = ListRunner(NodeOptionsBinding(NodeOptionsRead(base)), http, clock, scope, events, io, language)
    val views = runner.views
    private val optionsJob = SupervisorJob(scope.coroutineContext[Job])
    val options: StateFlow<NodeOptions?> = views.map { it.options }
        .stateIn(CoroutineScope(scope.coroutineContext + optionsJob), SharingStarted.Eagerly, views.value.options)

    fun open() = runner.send(NodeOptionsEvent.Open)
    fun pause() = runner.pause()
    fun resume() = runner.resume()
    fun close() {
        optionsJob.cancel()
        runner.close()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NodeOptionsOwner(
    initialBase: String,
    bases: Flow<String>,
    scope: CoroutineScope,
    private val create: (String) -> NodeOptionsModel,
) {
    private val current = MutableStateFlow(create(initialBase).also { it.open() })
    val model = current.asStateFlow()
    private val started = MutableStateFlow(false)
    val processStarted = started.asStateFlow()
    private var paused = false

    init {
        scope.launch {
            bases.collect { base ->
                if (base != current.value.base) {
                    current.value.close()
                    val replacement = create(base)
                    if (paused) replacement.pause()
                    current.value = replacement
                    replacement.open()
                }
            }
        }
    }

    fun viewsFor(base: String) = model.flatMapLatest {
        if (it.base == base) it.views else flowOf<NodeOptionsView?>(null)
    }

    val catalog = model.flatMapLatest { model -> model.options.map { model.base to it } }.distinctUntilChanged()

    fun pause() {
        paused = true
        started.value = false
        current.value.pause()
    }

    fun resume() {
        paused = false
        started.value = true
        current.value.resume()
    }
}
