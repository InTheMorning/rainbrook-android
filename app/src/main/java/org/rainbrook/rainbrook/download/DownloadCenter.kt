package org.rainbrook.rainbrook.download

import android.content.Context
import android.os.SystemClock
import java.io.File
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.*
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
    fun create(job: DownloadJob): String
    fun resume(id: String)
    fun cancel(id: String)
    fun recovered(): List<ExistingTask>
}

class DownloadCenter(
    val files: DownloadFiles,
    private val tasks: DownloadTasks,
    private val scope: CoroutineScope,
    private val explicit: StateFlow<Boolean> = MutableStateFlow(false),
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    companion object {
        @Volatile private var instance: DownloadCenter? = null
        fun get(context: Context): DownloadCenter = instance ?: synchronized(this) {
            instance ?: DownloadCenter(DownloadFiles(File(context.applicationContext.noBackupFilesDir, "downloads")),
                WorkDownloadTasks(context.applicationContext), CoroutineScope(SupervisorJob() + Dispatchers.IO),
                explicit = (context.applicationContext as RainbrookApplication).savedFilter.showExplicit)
                .also { instance = it; it.start() }
        }
    }
    private val model = DownloadModel()
    private val lock = Any()
    private var wake: Job? = null
    private var showExplicit = false
    private val mutableRevision = MutableStateFlow(0L)
    val revision = mutableRevision.asStateFlow()
    val ready = CompletableDeferred<Unit>()

    fun start() {
        send(DownloadEvent.ExplicitItems(explicit.value, now()))
        val typeSettings = DownloadTypeSettings(autoDownload = false, wifiOnly = false)
        send(DownloadEvent.Settings(DownloadSettings(music = typeSettings, podcasts = typeSettings), now()))
        send(DownloadEvent.Launch(files.read("queue.json"), files.read("pending-deletions.json"), files.guids(),
            podcastGuids = emptyList()))
        scope.launch { explicit.collect { synchronized(lock) { syncExplicitItems() } } }
        scope.launch {
            try {
                val recovered = tasks.recovered()
                synchronized(lock) {
                    syncExplicitItems()
                    run(model.update(DownloadEvent.Recovered(recovered, now())))
                    ready.complete(Unit)
                    mutableRevision.value++
                }
            } catch (error: Exception) { ready.completeExceptionally(error); throw error }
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

    fun send(event: DownloadEvent) = synchronized(lock) {
        if (event is DownloadEvent.ExplicitItems) showExplicit = event.show else syncExplicitItems()
        val input = when (event) {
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
                val task = if (valid && playable) runCatching { tasks.create(effect.job) }.getOrNull() else null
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
    fun enqueueBatch(undo: ULong, tracks: List<LibraryTrack>) =
        send(DownloadEvent.EnqueueBatch(undo, tracks.map(::downloadJob), now()))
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
