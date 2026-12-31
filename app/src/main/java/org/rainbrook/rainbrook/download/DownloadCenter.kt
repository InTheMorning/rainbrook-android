package org.rainbrook.rainbrook.download

import android.content.Context
import android.os.SystemClock
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.io.File
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn
import org.rainbrook.rainbrook.library.LibraryFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.rainbrook.rainbrook.RainbrookApplication
import kotlinx.coroutines.flow.asStateFlow
import org.rainbrook.rainbrook.player.ItemSource
import org.rainbrook.rainbrook.player.streamSource
import org.rainbrook.rainbrook.player.firstSource
import org.rainbrook.rainbrook.player.playableCandidates
import uniffi.musicindex_ffi.*

interface DownloadTasks {
    fun create(job: DownloadJob, needsUnmetered: Boolean): String
    fun resume(id: String)
    fun cancel(id: String)
    fun recovered(): List<ExistingTask>
}

class DownloadCenter(
    val files: DownloadFiles,
    private val tasks: DownloadTasks,
    private val scope: CoroutineScope,
    private val explicit: StateFlow<Boolean> = MutableStateFlow(false),
    private val settings: StateFlow<DownloadSettings> = MutableStateFlow(defaultDownloadSettings()),
    private val network: StateFlow<DownloadNetwork> = MutableStateFlow(DownloadNetwork.NOT_METERED),
    private val paused: StateFlow<Boolean> = MutableStateFlow(false),
    private val legacyPodcasts: () -> List<String> = { emptyList() },
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    companion object {
        fun get(context: Context): DownloadCenter = (context.applicationContext as RainbrookApplication).downloads

        internal fun create(app: RainbrookApplication, paused: StateFlow<Boolean>): DownloadCenter {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val connectivity = app.getSystemService(ConnectivityManager::class.java)
            return DownloadCenter(
                DownloadFiles(File(app.noBackupFilesDir, "downloads")), WorkDownloadTasks(app), scope,
                explicit = app.savedFilter.showExplicit, settings = app.downloadSettings.settings,
                network = connectivity.downloadNetwork(scope), paused = paused,
                legacyPodcasts = {
                    val files = LibraryFiles(app.filesDir)
                    LibraryModel().use { model ->
                        model.update(LibraryEvent.Load(files.readLibrary(), files.readFollows()))
                        model.podcastTrackGuids()
                    }
                },
            ).also { it.start() }
        }
    }
    private val model = DownloadModel()
    private val lock = Any()
    private var wake: Job? = null
    private var showExplicit = false
    private var appliedSettings = defaultDownloadSettings()
    private val mutableRevision = MutableStateFlow(0L)
    val revision = mutableRevision.asStateFlow()
    val ready = CompletableDeferred<Unit>()

    fun start() {
        val initialSettings = settings.value
        val initialNetwork = network.value
        val initiallyPaused = paused.value
        send(DownloadEvent.ExplicitItems(explicit.value, now()))
        send(DownloadEvent.Settings(initialSettings, now()))
        send(DownloadEvent.Network(initialNetwork, now()))
        if (initiallyPaused) send(DownloadEvent.AppPaused(now()))
        val queue = files.read("queue.json")
        val migration = "podcast-groups-migrated"
        val migrate = queue != null && files.read(migration) == null
        send(DownloadEvent.Launch(queue, files.read("pending-deletions.json"), files.guids(),
            podcastGuids = if (migrate) legacyPodcasts() else emptyList()))
        scope.launch {
            try {
                val recovered = tasks.recovered()
                synchronized(lock) {
                    run(model.update(DownloadEvent.Recovered(recovered, now())))
                    syncExplicitItems()
                    syncSettings()
                    if (migrate) files.write(migration, byteArrayOf(1))
                    mutableRevision.value++
                    ready.complete(Unit)
                }
            } catch (error: Exception) { ready.completeExceptionally(error); throw error }

            launch { explicit.collect { synchronized(lock) { syncExplicitItems() } } }
            launch { settings.collect { synchronized(lock) { syncSettings() } } }
            launch {
                var previous = initialNetwork
                network.collect {
                    if (it != previous) {
                        send(DownloadEvent.Network(it, now()))
                        previous = it
                    }
                }
            }
            launch {
                var previous = initiallyPaused
                paused.collect {
                    if (it != previous) {
                        send(if (it) DownloadEvent.AppPaused(now()) else DownloadEvent.AppResumed(now()))
                        previous = it
                    }
                }
            }
        }
    }
    fun now() = clock().toULong()
    private fun syncExplicitItems() {
        val show = explicit.value
        if (show == showExplicit) return
        showExplicit = show
        run(model.update(DownloadEvent.ExplicitItems(show, now())))
        mutableRevision.value++
    }

    private fun syncSettings() {
        val value = settings.value
        if (value != appliedSettings) send(DownloadEvent.Settings(value, now()))
    }

    fun send(event: DownloadEvent) = synchronized(lock) {
        if (event is DownloadEvent.ExplicitItems) showExplicit = event.show else syncExplicitItems()
        val input = when (event) {
            is DownloadEvent.Settings -> event.also { appliedSettings = it.settings }
            is DownloadEvent.Enqueue -> event.copy(jobs = event.jobs.map(::playableJob))
            is DownloadEvent.EnqueueBatch -> event.copy(jobs = event.jobs.map(::playableJob))
            else -> event
        }
        run(model.update(input))
        mutableRevision.value++
    }
    private fun playableJob(job: DownloadJob): DownloadJob {
        if (job.candidates.isEmpty()) return job
        val candidates = playableCandidates(job.candidates)
        return job.copy(audioUrl = firstSource(candidates).orEmpty(), candidates = candidates, source = 0u)
    }

    private fun run(effects: List<DownloadEffect>) {
        val started = mutableListOf<Pair<DownloadJob, String>>()
        val invalid = mutableListOf<Pair<DownloadJob, String>>()
        effects.forEach { effect -> when (effect) {
            is DownloadEffect.StartDownload -> {
                val valid = runCatching { URI(effect.job.audioUrl).scheme?.lowercase() in listOf("http", "https") }.getOrDefault(false)
                val playable = effect.job.candidates.isEmpty() ||
                    playableCandidates(effect.job.candidates).any { effect.job.audioUrl in it.sources }
                val task = if (valid && playable) runCatching { tasks.create(effect.job, effect.needsUnmetered) }.getOrNull() else null
                val id = task ?: UUID.randomUUID().toString()
                started += effect.job to id
                if (task == null) invalid += effect.job to id
            }
            is DownloadEffect.ResumeTask -> tasks.resume(effect.taskId)
            is DownloadEffect.CancelTask -> tasks.cancel(effect.taskId)
            is DownloadEffect.DeleteFiles -> files.delete(effect.trackGuids)
            is DownloadEffect.SaveQueue -> files.write("queue.json", effect.json)
            is DownloadEffect.SavePendingDeletions -> files.write("pending-deletions.json", effect.json)
            is DownloadEffect.WakeAt -> {
                wake?.cancel()
                wake = scope.launch {
                    delay((effect.atMs.toLong() - clock()).coerceAtLeast(0))
                    send(DownloadEvent.Wake(now()))
                }
            }
        } }
        started.forEach { (job, id) -> run(model.update(DownloadEvent.TaskStarted(job.trackGuid, id))) }
        invalid.forEach { (job, id) -> run(model.update(DownloadEvent.Completed(job.trackGuid, id,
            DownloadOutcome.Failed(null, null), now()))) }
    }
    fun enqueue(tracks: List<LibraryTrack>) = send(DownloadEvent.Enqueue(tracks.map(::downloadJob), now()))
    fun enqueueAdded(items: List<LibraryAddItems>, undo: ULong? = null) = synchronized(lock) {
        syncExplicitItems()
        syncSettings()
        val jobs = items.flatMap(model::autoDownloadJobs)
        if (undo != null) send(DownloadEvent.EnqueueBatch(undo, jobs, now()))
        else if (jobs.isNotEmpty()) send(DownloadEvent.Enqueue(jobs, now()))
        else Unit
    }

    fun enqueueBatch(undo: ULong, tracks: List<LibraryTrack>) =
        send(DownloadEvent.EnqueueBatch(undo, tracks.map(::downloadJob), now()))
    fun waitReason(guid: String, language: String) = synchronized(lock) { model.waitReason(guid, language) }
    fun releaseWaitReason(guids: List<String>, language: String) =
        synchronized(lock) { model.releaseWaitReason(guids, language) }
    fun batchCount(undo: ULong) = synchronized(lock) { model.batchCount(undo) }
    fun laterDownloads(undo: ULong) = synchronized(lock) { model.laterDownloads(undo) }
    fun trackState(guid: String, member: Boolean) = synchronized(lock) { model.trackState(guid, member) }
    fun releaseState(member: Boolean, tracks: List<DownloadTrack>) = synchronized(lock) { model.releaseState(member, tracks) }
    fun hasDownload(guid: String) = synchronized(lock) { model.hasDownload(guid) }
    fun canDownload(guid: String) = synchronized(lock) { model.canDownload(guid) }
    internal fun mayTransfer(job: DownloadJob, id: String): Boolean = synchronized(lock) {
        syncExplicitItems()
        playBlock(job.isExplicit, showExplicit) == null && model.mayStore(job.trackGuid, id)
    }

    fun store(temporary: File, job: DownloadJob, id: String): Boolean = synchronized(lock) {
        syncExplicitItems()
        if (playBlock(job.isExplicit, showExplicit) != null || !model.mayStore(job.trackGuid, id)) false
        else { files.store(temporary, job); true }
    }
    fun source(item: QueueItem): ItemSource = synchronized(lock) {
        downloadPlaybackSource(item, files.guids().filter { model.playsFromFile(it) }, files, explicit.value)
    }
}

fun downloadPlaybackSource(item: QueueItem, downloaded: List<String>, files: DownloadFiles,
    showExplicit: Boolean): ItemSource =
    when (val source = playbackSource(item, downloaded, showExplicit)) {
        is PlaybackSource.NotPlayable -> ItemSource("", emptyList(), source.reason)
        is PlaybackSource.File -> ItemSource(requireNotNull(files.file(source.trackGuid)).toURI().toString(), emptyList())
        is PlaybackSource.Stream -> streamSource(source.candidates, item.audioUrl)
    }


internal fun ConnectivityManager.currentDownloadNetwork(): DownloadNetwork {
    val network = activeNetwork ?: return DownloadNetwork.NONE
    return getNetworkCapabilities(network).downloadNetwork()
}

private fun NetworkCapabilities?.downloadNetwork(): DownloadNetwork =
    if (this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true) DownloadNetwork.NOT_METERED
    else DownloadNetwork.METERED

private fun ConnectivityManager.downloadNetwork(scope: CoroutineScope): StateFlow<DownloadNetwork> = callbackFlow {
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(capabilities.downloadNetwork())
        }

        override fun onLost(network: Network) {
            trySend(DownloadNetwork.NONE)
        }
    }
    registerDefaultNetworkCallback(callback)
    trySend(currentDownloadNetwork())
    awaitClose { unregisterNetworkCallback(callback) }
}.stateIn(scope, SharingStarted.Eagerly, currentDownloadNetwork())
