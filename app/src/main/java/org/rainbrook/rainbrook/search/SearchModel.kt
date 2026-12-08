package org.rainbrook.rainbrook.search

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.relay.Abort
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import uniffi.musicindex_ffi.SearchList
import uniffi.musicindex_ffi.SearchListEvent
import uniffi.musicindex_ffi.SearchListOptions
import uniffi.musicindex_ffi.SearchListScope
import uniffi.musicindex_ffi.SearchListSort
import uniffi.musicindex_ffi.SearchPlanOptions

class SearchModel(
    get: (String, Abort) -> HttpResult,
    private val clock: () -> Long,
    events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    // The app supplies the process lifecycle. Tests supply a LifecycleRegistry.
    @SuppressLint("StaticFieldLeak") private val lifecycle: Lifecycle,
) : ViewModel() {
    companion object {
        fun create(): SearchModel {
            val transport = HttpUrlConnectionTransport()
            return SearchModel({ url, abort -> transport.get(url, "application/json", 15.0, abort) },
                SystemClock::elapsedRealtime, Dispatchers.Default.limitedParallelism(1), Dispatchers.IO,
                ProcessLifecycleOwner.get().lifecycle)
        }
    }

    val options = SearchListOptions(SearchPlanOptions(false, false, false), false)
    private val runner = SearchListRunner(SearchList("https://api.musicindex.org", options), get, clock,
        viewModelScope, events, io)
    private val textState = MutableStateFlow("")
    val text = textState.asStateFlow()
    private val delayState = MutableStateFlow(false)
    val typingDelay = delayState.asStateFlow()
    private val openedState = MutableStateFlow<String?>(null)
    val openedText = openedState.asStateFlow()
    val views = runner.views
    private var typing: Job? = null
    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> runner.send(SearchListEvent.AppPaused)
            Lifecycle.Event.ON_START -> runner.send(SearchListEvent.AppResumed(clock().toULong()))
            else -> Unit
        }
    }

    init {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) runner.send(SearchListEvent.AppPaused)
        lifecycle.addObserver(observer)
    }

    fun onText(value: String) = change(value, false)
    fun submit(value: String) = change(value, true)

    private fun change(value: String, submit: Boolean) {
        textState.value = value
        typing?.cancel()
        delayState.value = false
        val query = value.trim()
        if (query.isEmpty()) {
            if (openedState.value != null) {
                openedState.value = null
                runner.send(SearchListEvent.Closed)
            }
        } else if (submit || query != openedState.value) {
            if (submit) open(query) else {
                delayState.value = true
                typing = viewModelScope.launch { delay(500); open(query) }
            }
        }
    }

    private fun open(query: String) {
        runner.send(SearchListEvent.Open(query))
        openedState.value = query
        delayState.value = false
    }

    fun sort(value: SearchListSort) = runner.send(SearchListEvent.Sort(value))
    fun loadMore(scope: SearchListScope) = runner.send(SearchListEvent.LoadMore(scope))

    override fun onCleared() {
        lifecycle.removeObserver(observer)
        runner.close()
    }
}
