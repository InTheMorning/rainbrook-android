package org.rainbrook.rainbrook

import android.app.Application
import org.rainbrook.rainbrook.download.DownloadCenter
import org.rainbrook.rainbrook.library.LibraryContent
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.search.SavedFilterStore
import org.rainbrook.rainbrook.station.StationsModel
import kotlinx.coroutines.flow.MutableStateFlow
import uniffi.musicindex_ffi.NodeOptions
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.StationEvent

class RainbrookApplication : Application() {
    val savedFilter by lazy { SavedFilterStore.create(this) }
    val libraryOptions = MutableStateFlow<NodeOptions?>(null)
    val libraryContent by lazy {
        LibraryContent.create(this, savedFilter.text, libraryOptions,
            restoreUpNext = { PlaybackCenter.queue(QueueEvent.RestoreUpNext(it)) },
            restoreStation = { StationsModel.shared.send(StationEvent.Restore(it)) })
    }

    override fun onCreate() {
        super.onCreate()
        DownloadCenter.get(this)
    }
}
