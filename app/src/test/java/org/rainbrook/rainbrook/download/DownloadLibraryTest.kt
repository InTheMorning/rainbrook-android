package org.rainbrook.rainbrook.download

import androidx.lifecycle.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.library.*
import org.rainbrook.rainbrook.search.LibraryBinding
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadLibraryTest {
    @get:Rule val temporary = TemporaryFolder()
    private class Owner : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
    private class Tasks : DownloadTasks {
        val jobs = linkedMapOf<String, DownloadJob>()
        val canceled = mutableListOf<String>()
        override fun create(job: DownloadJob) = UUID.randomUUID().toString().also { jobs[it] = job }
        override fun resume(id: String) = Unit
        override fun cancel(id: String) { canceled += id }
        override fun recovered() = emptyList<ExistingTask>()
    }
    @Test fun removePageDownloadsStopsRunningAndQueuedTransfersAndUndoRestartsThem() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val files = LibraryFiles(temporary.newFolder())
        val tracks = LibraryModel().use { seed ->
            seed.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
            val first = seed.view("en").allTracks.first()
            listOf(first, first.copy(trackGuid = "queued-track"))
        }
        LibraryModel().use { model ->
            LibraryBinding(model, files).update(tracks.map { LibraryEvent.AddTrack(it) })
        }
        val tasks = Tasks()
        val center = DownloadCenter(DownloadFiles(temporary.newFolder()), tasks, backgroundScope) { testScheduler.currentTime }
        center.start()
        val library = LibraryContent(files, { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), downloads = center, language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("library", library) }
        val (running, queued) = tracks.map { it.trackGuid }
        try {
            runCurrent()
            center.enqueue(tracks)
            val firstId = tasks.jobs.keys.single()
            assertTrue(center.trackState(running, true) is LibraryItemState.Downloading)
            assertEquals(LibraryItemState.Queued, center.trackState(queued, true))
            library.removePageDownloads(listOf(running, queued), "Release", all = true)
            runCurrent()
            assertEquals(listOf(firstId), tasks.canceled)
            assertEquals(1, tasks.jobs.size)
            assertTrue(tracks.all { center.trackState(it.trackGuid, true) == LibraryItemState.InLibrary })
            assertEquals(tracks, library.views.value.allTracks)
            library.undo(requireNotNull(library.pill.value?.undo))
            runCurrent()
            val restartedId = tasks.jobs.keys.last()
            assertNotEquals(firstId, restartedId)
            assertEquals(running, tasks.jobs.getValue(restartedId).trackGuid)
            assertEquals(LibraryItemState.Queued, center.trackState(queued, true))
            center.send(DownloadEvent.Completed(running, restartedId, DownloadOutcome.Stored, center.now()))
            assertEquals(queued, tasks.jobs.values.last().trackGuid)
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    @Test fun libraryRemovalAndDownloadRemovalKeepFilesUntilUndoEnds() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val files = LibraryFiles(temporary.newFolder())
        LibraryModel().use { seed ->
            seed.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
            LibraryModel().use { model ->
                LibraryBinding(model, files).update(seed.view("en").releases.map { LibraryEvent.AddRelease(it) } +
                    seed.view("en").singleTracks.map { LibraryEvent.AddTrack(it) })
            }
        }
        val downloadFiles = DownloadFiles(temporary.newFolder())
        val tasks = Tasks()
        val center = DownloadCenter(downloadFiles, tasks, backgroundScope) { testScheduler.currentTime }
        center.start(); runCurrent()
        val library = LibraryContent(files, { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), downloads = center, language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("library", library) }
        try {
            runCurrent()
            val track = library.views.value.allTracks.first()
            val item = LibraryItem.Track(track.feedGuid, track.trackGuid)
            val job = downloadJob(track)
            center.send(DownloadEvent.Enqueue(listOf(job), center.now()))
            val id = tasks.jobs.keys.single()
            assertTrue(center.store(downloadFiles.temporary().apply { writeText("audio") }, job, id))
            center.send(DownloadEvent.Completed(track.trackGuid, id, DownloadOutcome.Stored, center.now()))
            library.removeTrack(track.trackGuid); runCurrent()
            assertNotNull(downloadFiles.file(track.trackGuid))
            assertEquals(listOf(track.trackGuid), readPendingDeletions(downloadFiles.read("pending-deletions.json")!!))
            val removal = requireNotNull(library.pill.value?.undo)
            var bellOn = true
            library.bellChanged("feed", "Show") { bellOn = false }
            runCurrent()
            val bell = requireNotNull(library.pill.value?.undo)
            assertNotEquals(removal, bell)
            library.undo(bell); runCurrent()
            assertFalse(bellOn)
            assertEquals(removal, library.pill.value?.undo)
            assertFalse(library.views.value.allTracks.any { it.trackGuid == track.trackGuid })
            assertEquals(listOf(track.trackGuid), readPendingDeletions(downloadFiles.read("pending-deletions.json")!!))
            library.undo(removal); runCurrent()
            assertEquals(LibraryItemState.Downloaded, library.itemState(item))
            library.removeDownload(item); runCurrent()
            assertEquals(LibraryItemState.InLibrary, library.itemState(item))
            assertNotNull(downloadFiles.file(track.trackGuid))
            library.undo(requireNotNull(library.pill.value?.undo)); runCurrent()
            assertEquals(LibraryItemState.Downloaded, library.itemState(item))
            library.removeDownload(item); runCurrent()
            advanceTimeBy(10000); runCurrent()
            assertNotNull(downloadFiles.file(track.trackGuid))
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP); runCurrent()
            assertNull(downloadFiles.file(track.trackGuid))
            assertTrue(library.views.value.allTracks.any { it.trackGuid == track.trackGuid })
            library.removeTrack(track.trackGuid); runCurrent()
            FeedPage("https://example.com").use { page ->
                assertTrue(library.add(LibraryAddTarget.Tracks(listOf(track)), page.view("en"), download = true))
            }
            runCurrent()
            assertTrue(library.views.value.allTracks.any { it.trackGuid == track.trackGuid })
            assertEquals(2, tasks.jobs.size)
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }
}
