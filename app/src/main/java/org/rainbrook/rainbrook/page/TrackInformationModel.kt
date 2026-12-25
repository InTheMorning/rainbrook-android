package org.rainbrook.rainbrook.page

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.ListRunner
import org.rainbrook.rainbrook.search.TrackInformationBinding
import uniffi.musicindex_ffi.NodeOptions
import uniffi.musicindex_ffi.TrackInformation
import uniffi.musicindex_ffi.TrackInformationEvent

internal class TrackInformationModel(
    private val open: TrackInformationEvent.Open,
    http: ListHttp,
    options: StateFlow<NodeOptions?>,
    clock: () -> Long,
    scope: CoroutineScope,
    events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    initiallyPaused: Boolean,
    index: String,
    language: StateFlow<String>,
) : OpenPage {
    private val runner = ListRunner(TrackInformationBinding(TrackInformation(index)),
        http, clock, scope, events, io, language)
    val views = runner.views

    private val optionsWait = run {
        if (initiallyPaused) runner.pause()
        val known = options.value
        runner.send({ listOfNotNull(known?.let { TrackInformationEvent.NodeOptions(it) }, open) })
        if (known == null) scope.launch(events) {
            runner.send(TrackInformationEvent.NodeOptions(options.filterNotNull().first()))
        } else null
    }

    fun retry() = runner.send(open)
    override fun pause() = runner.pause()
    override fun resume() = runner.resume()
    override fun close() {
        optionsWait?.cancel()
        runner.close()
    }
}
