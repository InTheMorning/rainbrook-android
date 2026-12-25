package org.rainbrook.rainbrook

import android.app.Application
import android.content.res.Configuration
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

open class RainbrookApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val labelLanguage by lazy { LabelLanguage(getString(R.string.language_tag)) }
    val node by lazy { NodeCenter(NodeStore.create(this), HttpUrlConnectionTransport()) }
    val savedFilter by lazy { SavedFilterStore.create(this) }
    val libraryOptions = MutableStateFlow<Pair<String, NodeOptions>?>(null)
    /** A connection link that waits for its question. It has the wallet secret, so it stays in memory only (ADR 0011). */
    val walletLink = MutableStateFlow<String?>(null)
    /** The action of a Play or Stop link until [MainActivity] runs it. */
    internal val radioLink = MutableStateFlow<RadioLink?>(null)
    val libraryContent by lazy {
        LibraryContent.create(this, savedFilter, node, libraryOptions, labelLanguage.tag,
            restoreUpNext = { PlaybackCenter.queue(QueueEvent.RestoreUpNext(it)) },
            restoreStation = { StationsModel.shared.send(StationEvent.Restore(it)) })
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        labelLanguage.update(getString(R.string.language_tag))
    }

    override fun onCreate() {
        super.onCreate()
        labelLanguage.update(getString(R.string.language_tag))
        scope.launch { node.refreshAtStart() }
        DownloadCenter.get(this)
    }
}
