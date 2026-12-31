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
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.relay.HttpResult
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadLibraryTest {
    @get:Rule val temporary = TemporaryFolder()
    private class Owner : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
    private class Tasks : DownloadTasks {
        val jobs = linkedMapOf<String, DownloadJob>()
        val canceled = mutableListOf<String>()
        override fun create(job: DownloadJob, needsUnmetered: Boolean) = UUID.randomUUID().toString().also { jobs[it] = job }
        override fun resume(id: String) = Unit
        override fun cancel(id: String) { canceled += id }
        override fun recovered() = emptyList<ExistingTask>()
    }
    private fun tracks(count: Int): List<LibraryTrack> = LibraryModel().use { seed ->
        val fixture = File(requireNotNull(System.getProperty("musicindex.iphoneLibrary")))
        seed.update(LibraryEvent.Load(fixture.readBytes(), null))
        val track = seed.view("en").allTracks.first()
        List(count) { index -> track.copy(trackGuid = "track-$index") }
    }

    private suspend fun TestScope.withDownloads(
        saved: List<LibraryTrack> = emptyList(),
        downloaded: List<LibraryTrack> = emptyList(),
        autoDownload: Boolean = false,
        podcastAutoDownload: Boolean = false,
        options: NodeOptions? = null,
        http: ListHttp = { _, _, _ -> error("Unexpected request") },
        check: suspend (LibraryContent, DownloadCenter, Tasks, Owner) -> Unit,
    ) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner().apply { lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
        val files = LibraryFiles(temporary.newFolder())
        LibraryModel().use { model ->
            LibraryBinding(model, files).update(saved.map { LibraryEvent.AddTrack(it) })
        }
        val downloadFiles = DownloadFiles(temporary.newFolder())
        downloaded.forEach { track ->
            downloadFiles.store(downloadFiles.temporary().apply { writeText("audio") }, downloadJob(track))
        }
        val tasks = Tasks()
        val defaults = defaultDownloadSettings()
        val settings = MutableStateFlow(defaults.copy(music = defaults.music.copy(autoDownload = autoDownload),
            podcasts = defaults.podcasts.copy(autoDownload = podcastAutoDownload)))
        val center = DownloadCenter(downloadFiles, tasks, backgroundScope, settings = settings) { testScheduler.currentTime }
        val library = LibraryContent(files, http,
            { testScheduler.currentTime }, { 1_800_000_000 + testScheduler.currentTime / 1000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), options = MutableStateFlow(options), downloads = center,
            downloadSettings = settings, language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("library", library) }
        try {
            center.start()
            runCurrent()
            check(library, center, tasks, owner)
        } finally { store.clear(); runCurrent(); Dispatchers.resetMain() }
    }

    @Test fun aDownloadBatchRequestsAllTwelveTracksAndShowsOneNewDownload() = runTest {
        val tracks = tracks(12)
        withDownloads(saved = tracks, downloaded = tracks.dropLast(1)) { library, center, tasks, _ ->
            val before = 100uL
            center.enqueueBatch(before, emptyList())
            library.downloadTracks(tracks)
            runCurrent()
            val pill = requireNotNull(library.pill.value)
            assertEquals("Added 1 track to downloads", pill.text)
            assertEquals(1u, center.batchCount(requireNotNull(pill.undo)))
            assertEquals(tracks.map { it.trackGuid }.toSet(), center.laterDownloads(before).toSet())
            assertEquals(tracks.last().trackGuid, tasks.jobs.values.single().trackGuid)
        }
    }

    @Test fun undoKeepsTheTrackThatALaterBatchRequests() = runTest {
        val (retained, removed, saved) = tracks(3)
        withDownloads(saved = listOf(saved), downloaded = listOf(saved)) { library, center, tasks, _ ->
            library.downloadTracks(listOf(retained, removed))
            runCurrent()
            val undo = requireNotNull(library.pill.value?.undo)
            library.downloadTracks(listOf(retained, saved))
            runCurrent()
            assertEquals(undo, library.pill.value?.undo)
            assertEquals(listOf(retained.trackGuid, saved.trackGuid).sorted(), center.laterDownloads(undo))
            library.undo(undo)
            runCurrent()
            assertEquals(setOf(retained.trackGuid, saved.trackGuid), library.views.value.allTracks.map { it.trackGuid }.toSet())
            assertEquals(retained.trackGuid, tasks.jobs.values.single().trackGuid)
            assertTrue(tasks.canceled.isEmpty())
            assertTrue(center.trackState(retained.trackGuid, true) is LibraryItemState.Downloading)
            assertFalse(center.hasDownload(removed.trackGuid))
            assertNull(library.pill.value)
        }
    }

    @Test fun downloadKeepsAFileAfterTheRemovalUndoEnds() = runTest {
        val tracks = tracks(3)
        val pending = tracks.first()
        withDownloads(saved = tracks, downloaded = tracks) { library, center, tasks, owner ->
            library.removeDownload(LibraryItem.Track(pending.feedGuid, pending.trackGuid))
            runCurrent()
            assertNotNull(center.files.file(pending.trackGuid))
            assertFalse(center.hasDownload(pending.trackGuid))
            library.downloadTracks(tracks)
            runCurrent()
            assertEquals("Added 1 track to downloads", library.pill.value?.text)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            runCurrent()
            assertNotNull(center.files.file(pending.trackGuid))
            assertTrue(center.hasDownload(pending.trackGuid))
            assertTrue(tasks.jobs.isEmpty())
            assertNull(library.pill.value)
        }
    }

    @Test fun undoOfLibraryBatchStopsItsAutomaticDownloadsAndKeepsEarlierTracks() = runTest {
        val tracks = tracks(3)
        val saved = tracks.first()
        withDownloads(saved = listOf(saved), downloaded = listOf(saved), autoDownload = true) { library, center, tasks, _ ->
            library.add(LibraryAddTarget.Tracks(tracks))
            runCurrent()
            val pill = requireNotNull(library.pill.value)
            assertEquals("Added 2 tracks to Library", pill.text)
            assertEquals(tracks[1].trackGuid, tasks.jobs.values.single().trackGuid)
            library.undo(requireNotNull(pill.undo))
            runCurrent()
            assertEquals(listOf(saved.trackGuid), library.views.value.allTracks.map { it.trackGuid })
            assertTrue(center.hasDownload(saved.trackGuid))
            assertEquals(tasks.jobs.keys.toList(), tasks.canceled)
            assertFalse(center.hasDownload(tracks[1].trackGuid))
            assertFalse(center.hasDownload(tracks[2].trackGuid))
            assertNull(library.pill.value)
        }
    }

    @Test fun aBatchOfAlreadyDownloadedTracksShowsNoPill() = runTest {
        val tracks = tracks(2)
        withDownloads(saved = tracks, downloaded = tracks) { library, _, tasks, _ ->
            library.downloadTracks(tracks)
            runCurrent()
            assertNull(library.pill.value)
            assertTrue(tasks.jobs.isEmpty())
        }
    }

    @Test fun aBatchUsesOnlyPlayableCandidates() = runTest {
        val tracks = tracks(2)
        val unsupported = MediaCandidate(MediaCandidateKind.DEFAULT_ALTERNATE, "audio/x-unknown",
            listOf("https://example.com/unknown"), null, null, null, null, null, null)
        val playable = unsupported.copy(kind = MediaCandidateKind.ENCLOSURE, mimeType = "audio/mpeg",
            sources = listOf("https://example.com/track.mp3"))
        withDownloads(saved = tracks) { library, _, tasks, _ ->
            library.downloadTracks(tracks.map { it.copy(candidates = listOf(unsupported, playable)) })
            runCurrent()
            val job = tasks.jobs.values.single()
            assertEquals(listOf(playable), job.candidates)
            assertEquals(playable.sources.single(), job.audioUrl)
            assertNotNull(library.pill.value?.undo)
        }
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
            val added = listOf(track.copy(trackGuid = "new-first"), track.copy(trackGuid = "new-second"))
            library.add(LibraryAddTarget.Tracks(added))
            runCurrent()
            val addition = requireNotNull(library.pill.value?.undo)
            assertNotEquals(removal, addition)
            assertEquals("Added 2 tracks to Library", library.pill.value?.text)
            library.undo(addition); runCurrent()
            assertEquals(removal, library.pill.value?.undo)
            assertTrue(library.views.value.allTracks.none { item -> added.any { it.trackGuid == item.trackGuid } })
            assertNotNull(downloadFiles.file(track.trackGuid))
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

    @Test fun addingMusicAndOneEpisodeDownloadsButAddingTheShowDoesNot() = runTest {
        val seed = LibraryModel().use { model ->
            val fixture = File(requireNotNull(System.getProperty("musicindex.iphoneLibrary")))
            model.update(LibraryEvent.Load(fixture.readBytes(), null))
            model.view("en").releases.first()
        }
        val album = seed.copy(tracks = seed.tracks.take(2))
        val episode = seed.tracks.first().copy(feedGuid = "show", trackGuid = "old", group = MediumGroup.PODCAST)
        val show = seed.copy(feedGuid = "show", group = MediumGroup.PODCAST, tracks = listOf(episode))
        withDownloads(autoDownload = true, podcastAutoDownload = true, http = { _, _, _ -> HttpResult(404, byteArrayOf()) }) {
            library, center, tasks, _ ->
            assertTrue(library.add(LibraryAddTarget.Release(album)))
            runCurrent()
            for (track in album.tracks) {
                val task = tasks.jobs.entries.last()
                assertEquals(track.trackGuid, task.value.trackGuid)
                center.send(DownloadEvent.Completed(track.trackGuid, task.key, DownloadOutcome.Stored, center.now()))
            }
            assertEquals(album.tracks.size, tasks.jobs.size)

            assertTrue(library.add(LibraryAddTarget.Release(show)))
            runCurrent()
            assertEquals(album.tracks.size, tasks.jobs.size)
            val added = episode.copy(trackGuid = "added")
            assertTrue(library.add(LibraryAddTarget.Tracks(listOf(added))))
            runCurrent()
            assertEquals(listOf(added.trackGuid), tasks.jobs.values.filter { it.group == MediumGroup.PODCAST }.map { it.trackGuid })
        }
    }

    @Test fun theDownloadEffectEnqueuesANewEpisodeOnce() = runTest {
        var newEpisode = false
        val episode = tracks(1).single().copy(feedGuid = "show", trackGuid = "old", group = MediumGroup.PODCAST)
        val seed = LibraryModel().use { model ->
            val fixture = File(requireNotNull(System.getProperty("musicindex.iphoneLibrary")))
            model.update(LibraryEvent.Load(fixture.readBytes(), null))
            model.view("en").releases.first()
        }
        val show = seed.copy(feedGuid = "show", group = MediumGroup.PODCAST, tracks = listOf(episode))
        val options = nodeOptions(200u, """{"capabilities":["track_batch"]}""".toByteArray())
        withDownloads(podcastAutoDownload = true, options = options, http = { url, _, _ ->
            val data = if ("/tracks/new?" in url) {
                """{"feed_guid":"show","feed_title":"Show","track_guid":"new","title":"New","created_at":0,
                    "updated_at":0,"explicit":false,"enclosure_url":"https://audio.example/new.mp3"}"""
            } else {
                val newTrack = if (newEpisode) """,{"track_guid":"new","title":"New"}""" else ""
                """{"feed_guid":"show","title":"Show","feed_url":"https://example.org/show","copy_count":0,
                    "created_at":0,"updated_at":0,"explicit":false,"raw_medium":"podcast",
                    "tracks":[{"track_guid":"old","title":"Old"}$newTrack]}"""
            }
            HttpResult(200, """{"data":$data,"meta":{"api_version":"1","node_pubkey":"node"},
                "pagination":{"has_more":false,"cursor":null}}""".toByteArray())
        }) { library, center, tasks, _ ->
            assertTrue(library.add(LibraryAddTarget.Release(show)))
            runCurrent()
            assertTrue(tasks.jobs.isEmpty())
            newEpisode = true
            advanceTimeBy(1_000_000)
            library.readFollowedFeeds(refresh = true)
            runCurrent()
            assertTrue(library.views.value.allTracks.any { it.trackGuid == "new" })
            val task = tasks.jobs.entries.single()
            assertEquals("new", task.value.trackGuid)
            center.send(DownloadEvent.Stop(listOf("new"), center.now()))
            advanceTimeBy(1_000_000)
            library.readFollowedFeeds(refresh = true)
            runCurrent()
            assertEquals(1, tasks.jobs.size)
        }
    }

}
