package org.rainbrook.rainbrook

import android.app.Application
import android.content.res.Configuration
import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.combine
import org.rainbrook.rainbrook.push.*
import uniffi.musicindex_ffi.pushStationFeeds
import org.rainbrook.rainbrook.node.NodeCenter
import org.rainbrook.rainbrook.node.NodeStore
import org.rainbrook.rainbrook.relay.HttpUrlConnectionTransport
import org.rainbrook.rainbrook.audio.AudioCache
import org.rainbrook.rainbrook.audio.MoodbarStore
import org.rainbrook.rainbrook.audio.Moodbars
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
    internal val audioCache by lazy { AudioCache(cacheDir.resolve("audio")) }
    internal val moodbars by lazy { Moodbars(audioCache, MoodbarStore(cacheDir.resolve("moodbar"))) }
    val labelLanguage by lazy { LabelLanguage(getString(R.string.language_tag)) }
    val node by lazy { NodeCenter(NodeStore.create(this), HttpUrlConnectionTransport()) }
    val savedFilter by lazy { SavedFilterStore.create(this) }
    internal val pushServices by lazy { UnifiedPushServices(this) }
    internal val push by lazy {
        PushCenter(scope, object : PushTime {
            override fun elapsedMs() = SystemClock.elapsedRealtime().toULong()
            override fun unixSeconds() = System.currentTimeMillis() / 1000
        }, PushHttp(), PushChoicesStore(this), PushRegistrationStore(this), pushServices,
            permission = { PushPermission.allowed(this) },
            sources = {
                StationsModel.initialize(this)
                val stations = StationsModel.shared.views
                val library = libraryContent
                object : PushSources {
                    override suspend fun awaitLoaded() = library.awaitLoaded()
                    override val changes = combine(node.services, node.pushKnown, savedFilter.showExplicit, stations, library.views) {
                            _, _, _, _, _ -> Unit
                    }
                    override fun read(): PushCatalog {
                        val view = library.views.value
                        return PushCatalog(node.services.value.push, node.pushKnown.value, savedFilter.showExplicit.value,
                            pushStationFeeds(stations.value.rows), view.artistPushFeeds, view.artistPushFeedsKnown)
                    }
                    override suspend fun pushArtists(on: Boolean) = library.pushArtists(on)
                }
            })
    }
    val libraryOptions = MutableStateFlow<Pair<String, NodeOptions>?>(null)
    /** A connection link that waits for its question. It has the wallet secret, so it stays in memory only (ADR 0011). */
    val walletLink = MutableStateFlow<String?>(null)
    /** The action of a Play or Stop link until [MainActivity] runs it. */
    internal val radioLink = MutableStateFlow<RadioLink?>(null)
    internal val livePushTap = MutableStateFlow<LivePushPage?>(null)
    val libraryContent by lazy {
        LibraryContent.create(this, savedFilter, node, libraryOptions, labelLanguage.tag,
            restoreUpNext = { PlaybackCenter.queue(QueueEvent.RestoreUpNext(it)) },
            removeAddedFromUpNext = { PlaybackCenter.queue(QueueEvent.RemoveAdded(it)) },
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
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = push.opened()
        })
    }
}
