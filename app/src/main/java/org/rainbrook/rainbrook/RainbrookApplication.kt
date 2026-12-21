package org.rainbrook.rainbrook

import android.app.Application
import org.rainbrook.rainbrook.node.NodeCenter
import org.rainbrook.rainbrook.node.NodeStore
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.download.DownloadCenter
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.search.SavedFilterStore
import org.rainbrook.rainbrook.station.StationsModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uniffi.musicindex_ffi.NodeOptions
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.StationEvent

class RainbrookApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val node by lazy { NodeCenter(NodeStore.create(this), HttpUrlConnectionTransport()) }
    val savedFilter by lazy { SavedFilterStore.create(this) }
    val libraryOptions = MutableStateFlow<Pair<String, NodeOptions>?>(null)
    val libraryContent by lazy {
        LibraryContent.create(this, savedFilter.text, node, libraryOptions,
            restoreUpNext = { PlaybackCenter.queue(QueueEvent.RestoreUpNext(it)) },
            restoreStation = { StationsModel.shared.send(StationEvent.Restore(it)) })
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch { node.refreshAtStart() }
        DownloadCenter.get(this)
    }
}
