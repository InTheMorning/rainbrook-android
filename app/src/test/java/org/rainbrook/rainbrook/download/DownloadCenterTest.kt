package org.rainbrook.rainbrook.download

import java.io.File
import java.util.UUID
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadCenterTest {
    @get:Rule val temporary = TemporaryFolder()
    private class Tasks : DownloadTasks {
        val jobs = linkedMapOf<String, DownloadJob>()
        val unmetered = linkedMapOf<String, Boolean>()
        val resumes = mutableListOf<String>()
        val cancels = mutableListOf<String>()
        var existing = emptyList<ExistingTask>()
        override fun create(job: DownloadJob, needsUnmetered: Boolean): String = UUID.randomUUID().toString().also { jobs[it] = job; unmetered[it] = needsUnmetered }
        override fun resume(id: String) { resumes += id }
        override fun cancel(id: String) { cancels += id }
        override fun recovered() = existing
    }
    @Test fun musicAndPodcastJobsStartWithTheInitialUnmeteredNetwork() = runTest {
        val tasks = Tasks()
        val center = DownloadCenter(DownloadFiles(temporary.root), tasks, backgroundScope) { testScheduler.currentTime }
        center.start()
        runCurrent()
        center.ready.await()

        val jobs = listOf(
            DownloadJob(false, "album", "song", "https://example.com/song.mp3", emptyList(), 0u, MediumGroup.MUSIC),
            DownloadJob(false, "show", "episode", "https://example.com/episode.mp3", emptyList(), 0u, MediumGroup.PODCAST),
        )
        center.send(DownloadEvent.Enqueue(jobs, center.now()))

        assertEquals(jobs, tasks.jobs.values.toList())
        assertEquals(tasks.jobs.keys.toList(), tasks.resumes)
    }

    @Test fun effectsCreateResumeCancelSaveAndDelete() = runTest {
        val tasks = Tasks()
        val files = DownloadFiles(temporary.root)
        val center = DownloadCenter(files, tasks, backgroundScope) { testScheduler.currentTime }
        center.start(); runCurrent(); center.ready.await()
        val job = DownloadJob(false, "feed", "track", "https://example.com/a.mp3", emptyList(), 0u, group = null)
        center.send(DownloadEvent.Enqueue(listOf(job), center.now()))
        val id = tasks.jobs.keys.single()
        assertEquals(listOf(id), tasks.resumes)
        assertTrue(files.read("queue.json")!!.isNotEmpty())
        assertEquals(DownloadJobState.RUNNING, DownloadQueue.read(files.read("queue.json")!!).state("track"))
        center.send(DownloadEvent.Progress("track", id, 0.4))
        assertEquals(LibraryItemState.Downloading(0.4), center.trackState("track", true))
        val temp = files.temporary().apply { writeText("audio") }
        assertTrue(center.store(temp, job, id))
        center.send(DownloadEvent.Completed("track", id, DownloadOutcome.Stored, center.now()))
        assertEquals(LibraryItemState.Downloaded, center.trackState("track", true))
        center.send(DownloadEvent.MarkForDeletion(listOf("track"), center.now()))
        assertEquals(listOf("track"), readPendingDeletions(files.read("pending-deletions.json")!!))
        assertEquals(LibraryItemState.InLibrary, center.trackState("track", true))
        assertNotNull(files.file("track"))
        center.send(DownloadEvent.Keep(listOf("track"), center.now()))
        assertEquals(LibraryItemState.Downloaded, center.trackState("track", true))
        center.send(DownloadEvent.MarkForDeletion(listOf("track"), center.now()))
        center.send(DownloadEvent.Commit(listOf("track"), center.now()))
        assertNull(files.file("track"))
        center.send(DownloadEvent.Enqueue(listOf(job), center.now()))
        val next = tasks.jobs.keys.last()
        center.send(DownloadEvent.Stop(listOf("track"), center.now()))
        assertTrue(next in tasks.cancels)
        val late = files.temporary()
        try { assertFalse(center.store(late, job, next)) } finally { late.delete() }
    }
    @Test fun launchReadsFilesPendingBytesAndRecoversLiveTasks() = runTest {
        val files = DownloadFiles(temporary.root)
        val queue = DownloadQueue()
        queue.enqueue(listOf(DownloadJob(false, "f", "running", "https://example.com/a.mp3", emptyList(), 0u, group = null)))
        queue.start(0u)
        files.write("queue.json", queue.write())
        files.write("pending-deletions.json", writePendingDeletions(listOf("removed")))
        files.store(files.temporary().apply { writeText("audio") }, DownloadJob(false, "f", "removed", "https://example.com/r.mp3", emptyList(), 0u, group = null))
        files.store(files.temporary().apply { writeText("audio") }, DownloadJob(false, "f", "saved", "https://example.com/s.mp3", emptyList(), 0u, group = null))
        val tasks = Tasks().apply { existing = listOf(ExistingTask("running", "live-id", true), ExistingTask("other", "dead-id", false)) }
        val wifiOff = DownloadTypeSettings(false, false)
        val center = DownloadCenter(files, tasks, backgroundScope,
            settings = MutableStateFlow(DownloadSettings(wifiOff, wifiOff))) { 0 }
        center.start(); runCurrent(); center.ready.await()
        assertNull(files.file("removed"))
        assertEquals(LibraryItemState.Downloaded, center.trackState("saved", true))
        assertTrue("live-id" in tasks.resumes)
        assertTrue("dead-id" in tasks.cancels)
        assertTrue(tasks.jobs.isEmpty())
    }
    @Test fun nonHttpUrlFailsWithoutCreatingARequest() = runTest {
        val tasks = Tasks()
        val center = DownloadCenter(DownloadFiles(temporary.root), tasks, backgroundScope) { 0 }
        center.start(); runCurrent()
        center.send(DownloadEvent.Enqueue(listOf(DownloadJob(false, "f", "t", "file:///audio.mp3", emptyList(), 0u, group = null)), 0u))
        assertTrue(tasks.jobs.isEmpty())
        assertEquals(LibraryItemState.Failed, center.trackState("t", true))
    }
    @Test fun downloadStartsAtTheFirstPlayableType() = runTest {
        val tasks = Tasks()
        val center = DownloadCenter(DownloadFiles(temporary.root), tasks, backgroundScope) { 0 }
        center.start()
        runCurrent()
        val unsupported = "https://example.com/a.unsupported"
        val playable = "https://example.com/b.mp3"
        val alternate = "https://example.com/c.mp3"
        val candidates = listOf(
            MediaCandidate(kind = MediaCandidateKind.DEFAULT_ALTERNATE, mimeType = "audio/x-unknown",
                sources = listOf(unsupported), title = null, bitrate = null, height = null, lang = null, codecs = null,
                rel = null),
            MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = "audio/mpeg", sources = listOf(playable, alternate),
                title = null, bitrate = null, height = null, lang = null, codecs = null, rel = null),
        )
        center.send(DownloadEvent.Enqueue(listOf(DownloadJob(false, "f", "t", unsupported, candidates, 0u, group = null)), 0u))
        assertEquals(playable, tasks.jobs.values.single().audioUrl)
        center.send(DownloadEvent.Completed("t", tasks.jobs.keys.single(), DownloadOutcome.Failed(404u, null), 0u))
        assertEquals(alternate, tasks.jobs.values.last().audioUrl)
    }

    @Test fun failedCompletionCountsTheTryWithoutWorkerRetry() = runTest {
        val tasks = Tasks()
        val center = DownloadCenter(DownloadFiles(temporary.root), tasks, backgroundScope) { 0 }
        center.start(); runCurrent()
        center.send(DownloadEvent.Enqueue(listOf(DownloadJob(false, "f", "t", "https://example.com/a.mp3", emptyList(), 0u, group = null)), 0u))
        repeat(3) {
            center.send(DownloadEvent.Completed("t", tasks.jobs.keys.last(), DownloadOutcome.Failed(null, null), 0u))
        }
        assertEquals(3, tasks.jobs.size)
        assertEquals(LibraryItemState.Failed, center.trackState("t", true))
    }
    @Test fun systemCancellationAfterTheStoreReportsStoredToTheCenter() = runTest {
        val tasks = Tasks()
        val files = DownloadFiles(temporary.root)
        val center = DownloadCenter(files, tasks, backgroundScope) { 0 }
        center.start()
        runCurrent()
        val job = DownloadJob(false, "f", "t", "https://example.com/audio.mp3", emptyList(), 0u, group = null)
        center.send(DownloadEvent.Enqueue(listOf(job), 0u))
        val id = tasks.jobs.keys.single()
        var storedCallback = false
        val worker = launch {
            completeDownloadTask(center, job, id, onStored = {
                assertEquals(LibraryItemState.Downloaded, center.trackState("t", true))
                storedCallback = true
            }) { stored ->
                assertTrue(center.store(files.temporary().apply { writeText("audio") }, job, id))
                stored()
                awaitCancellation()
            }
        }
        runCurrent()
        worker.cancel()
        runCurrent()
        assertTrue(storedCallback)
        assertEquals("audio", files.file("t")?.readText())
        assertEquals(1, tasks.jobs.size)
    }

    @Test fun systemCancellationReportsFailureToTheCenter() = runTest {
        val tasks = Tasks()
        val center = DownloadCenter(DownloadFiles(temporary.root), tasks, backgroundScope) { 0 }
        center.start(); runCurrent()
        val job = DownloadJob(false, "f", "t", "https://example.com/audio.mp3", emptyList(), 0u, group = null)
        center.send(DownloadEvent.Enqueue(listOf(job), 0u))
        val worker = launch {
            completeDownloadTask(center, job, tasks.jobs.keys.single()) { awaitCancellation() }
        }
        runCurrent()
        worker.cancel(); runCurrent()
        assertEquals(2, tasks.jobs.size)
        assertEquals(LibraryItemState.Downloading(0.0), center.trackState("t", true))
    }


    @Test fun networkAndSettingChangesCancelAndRestartTheRequest() = runTest {
        val tasks = Tasks()
        val network = MutableStateFlow(DownloadNetwork.NOT_METERED)
        val settings = MutableStateFlow(defaultDownloadSettings())
        val center = DownloadCenter(DownloadFiles(temporary.root), tasks, backgroundScope,
            settings = settings, network = network) { testScheduler.currentTime }
        center.start()
        runCurrent()
        val job = DownloadJob(false, "f", "t", "https://example.com/a.mp3", emptyList(), 0u, MediumGroup.MUSIC)
        center.send(DownloadEvent.Enqueue(listOf(job), center.now()))
        val first = tasks.jobs.keys.single()
        assertEquals(true, tasks.unmetered[first])

        network.value = DownloadNetwork.METERED
        runCurrent()
        assertEquals(listOf(first), tasks.cancels)
        assertEquals("Waits for Wi-Fi", center.waitReason("t", "en"))

        network.value = DownloadNetwork.NOT_METERED
        runCurrent()
        val second = tasks.jobs.keys.last()
        assertNotEquals(first, second)
        assertEquals(second, tasks.resumes.last())
        assertNull(center.waitReason("t", "en"))

        network.value = DownloadNetwork.METERED
        runCurrent()
        settings.value = settings.value.copy(music = settings.value.music.copy(wifiOnly = false))
        runCurrent()
        val third = tasks.jobs.keys.last()
        assertNotEquals(second, third)
        assertEquals(third, tasks.resumes.last())
        assertEquals(false, tasks.unmetered[third])
    }

    @Test fun backgroundLaunchMigratesTheQueueAndSchedulesWaitingPodcasts() = runTest {
        val tasks = Tasks()
        val files = DownloadFiles(temporary.root)
        DownloadQueue().use { queue ->
            queue.enqueue(listOf(DownloadJob(false, "show", "episode", "https://example.com/a.mp3",
                emptyList(), 0u, null)))
            val modern = queue.write().decodeToString()
            val legacy = modern.replace(",\"group\":\"music\"", "")
            assertNotEquals(modern, legacy)
            files.write("queue.json", legacy.encodeToByteArray())
        }
        val settings = defaultDownloadSettings().let { it.copy(music = it.music.copy(wifiOnly = false)) }
        var migrations = 0
        val center = DownloadCenter(files, tasks, backgroundScope, settings = MutableStateFlow(settings),
            network = MutableStateFlow(DownloadNetwork.METERED), paused = MutableStateFlow(true),
            legacyPodcasts = { migrations++; listOf("episode") }) { 0 }
        center.start()
        runCurrent()
        assertTrue(center.ready.isCompleted)
        assertEquals(1, migrations)
        val first = tasks.jobs.keys.single()
        assertEquals(MediumGroup.PODCAST, tasks.jobs[first]?.group)
        assertEquals(true, tasks.unmetered[first])
        assertEquals(listOf(first), tasks.resumes)

        val recovered = Tasks().apply { existing = listOf(ExistingTask("episode", first, true)) }
        DownloadCenter(files, recovered, backgroundScope, settings = MutableStateFlow(settings),
            network = MutableStateFlow(DownloadNetwork.METERED), paused = MutableStateFlow(true),
            legacyPodcasts = { error("The queue already has its groups.") }) { 0 }.start()
        runCurrent()
        assertEquals(listOf(first), recovered.resumes)
        assertTrue(recovered.cancels.isEmpty())
    }

}
