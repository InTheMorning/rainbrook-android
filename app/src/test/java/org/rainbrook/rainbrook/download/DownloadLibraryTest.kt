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
        override fun create(job: DownloadJob) = UUID.randomUUID().toString().also { jobs[it] = job }
        override fun resume(id: String) = Unit
        override fun cancel(id: String) = Unit
        override fun recovered() = emptyList<ExistingTask>()
    }
    @Test fun libraryRemovalAndDownloadRemovalKeepFilesUntilUndoEnds() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val files = LibraryFiles(temporary.newFolder())
        LibraryModel().use { seed ->
            seed.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
            LibraryModel().use { model ->
                LibraryBinding(model, files).update(seed.view().releases.map { LibraryEvent.AddRelease(it) } +
                    seed.view().singleTracks.map { LibraryEvent.AddTrack(it) })
            }
        }
        val downloadFiles = DownloadFiles(temporary.newFolder())
        val tasks = Tasks()
        val center = DownloadCenter(downloadFiles, tasks, backgroundScope) { testScheduler.currentTime }
        center.start(); runCurrent()
        val library = LibraryContent(files, { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), downloads = center)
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
            library.undo(requireNotNull(library.pill.value?.undo)); runCurrent()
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
                assertTrue(library.add(LibraryAddTarget.Tracks(listOf(track)), page.view(), download = true))
            }
            runCurrent()
            assertTrue(library.views.value.allTracks.any { it.trackGuid == track.trackGuid })
            assertEquals(2, tasks.jobs.size)
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }
}
