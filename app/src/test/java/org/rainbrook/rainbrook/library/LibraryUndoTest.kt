package org.rainbrook.rainbrook.library

import androidx.lifecycle.*
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.search.LibraryBinding
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryUndoTest {
    @get:Rule val temporary = TemporaryFolder()
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }
    private fun TestScope.withLibrary(time: UndoPillTime = UndoPillTime.Usual,
        restoreUpNext: (List<IndexedQueueItem>) -> Unit = {},
        playlists: Boolean = false,
        test: TestScope.(LibraryContent, LibraryFiles, Owner) -> Unit) {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = Owner()
        owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        val files = LibraryFiles(temporary.newFolder())
        if (playlists) files.savePlaylists(File(requireNotNull(System.getProperty("musicindex.iphonePlaylists"))).readBytes())
        LibraryModel().use { seed ->
            seed.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
            LibraryModel().use { model ->
                val binding = LibraryBinding(model, files)
                binding.update(seed.view("en").releases.map { LibraryEvent.AddRelease(it) } +
                    seed.view("en").singleTracks.map { LibraryEvent.AddTrack(it) })
            }
        }
        val library = LibraryContent(files, { _, _, _ -> error("Unexpected request") },
            { testScheduler.currentTime }, { 1800000000 }, dispatcher, dispatcher, owner.lifecycle,
            MutableStateFlow(""), MutableStateFlow(null), { time }, restoreUpNext, language = MutableStateFlow("en"))
        val store = ViewModelStore().apply { put("library", library) }
        try {
            runCurrent()
            test(library, files, owner)
        } finally {
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun removalUndoRestoresBytesAndASecondRemovalReplacesUndo() = runTest {
        withLibrary { library, files, _ ->
            val original = files.readLibrary()
            val release = library.views.value.releases.first()
            library.removeRelease("absent")
            library.removeTrack("absent")
            runCurrent()
            assertNull(library.pill.value)
            library.removeRelease(release.feedGuid)
            runCurrent()
            val first = requireNotNull(library.pill.value)
            assertEquals("Removed \"${release.title}\"", first.text)
            library.undo(requireNotNull(first.undo))
            runCurrent()
            assertNull(library.pill.value)
            assertArrayEquals(original, files.readLibrary())
            library.removeTrack(release.tracks.first().trackGuid)
            runCurrent()
            val earlier = requireNotNull(library.pill.value)
            val afterFirst = files.readLibrary()
            val single = library.views.value.singleTracks.first()
            library.removeTrack(single.trackGuid)
            runCurrent()
            val later = requireNotNull(library.pill.value)
            assertTrue(later.number > earlier.number)
            assertTrue(library.firstShow(earlier.number))
            assertFalse(library.firstShow(earlier.number))
            assertTrue(library.firstShow(later.number))
            library.undo(requireNotNull(earlier.undo))
            runCurrent()
            assertEquals(later, library.pill.value)
            library.undo(requireNotNull(later.undo))
            runCurrent()
            assertArrayEquals(afterFirst, files.readLibrary())
        }
    }

    // Rainbrook ADR 0044 items 23 and 24: a selection removal gives one pill with the count, and one undo puts each item back.
    @Test fun selectionRemovalShowsOnePillWithTheCountAndUndoRestoresEachItem() = runTest {
        withLibrary { library, files, _ ->
            val original = files.readLibrary()
            val tracks = library.views.value.allTracks.take(2)
            assertEquals(2, tracks.size)
            library.removeSelection(LibrarySelectionItems.Tracks(tracks.map { it.trackGuid }, tracks.map { it.title }))
            runCurrent()
            val pill = requireNotNull(library.pill.value)
            assertEquals("Removed 2 tracks", pill.text)
            assertTrue(library.views.value.allTracks.none { track -> tracks.any { it.trackGuid == track.trackGuid } })
            library.undo(requireNotNull(pill.undo))
            runCurrent()
            assertArrayEquals(original, files.readLibrary())
        }
    }

    @Test fun artistSelectionRemovesTheReleasesAndSingleTracksOfItsFeeds() = runTest {
        withLibrary { library, _, _ ->
            val view = library.views.value
            val artist = view.lists.artists.first { it.singleTrackIds.isNotEmpty() || it.releaseIds.size > 1 }
            library.removeSelection(LibrarySelectionItems.Artists(artist.feedGuids.toSet(), listOf(artist.title)))
            runCurrent()
            val after = library.views.value
            assertTrue(after.releases.none { it.feedGuid in artist.feedGuids })
            assertTrue(after.singleTracks.none { it.feedGuid in artist.feedGuids })
            assertEquals("Removed \"${artist.title}\"", library.pill.value?.text)
        }
    }

    @Test fun timerUsesRecommendedTimeAndReplacementCancelsEarlierTimer() = runTest {
        for (duration in listOf(10000L, 25000L)) {
            withLibrary(UndoPillTime.AtLeast(duration.toULong())) { library, _, _ ->
                library.removeTrack(library.views.value.singleTracks.first().trackGuid)
                runCurrent()
                assertEquals((testScheduler.currentTime + duration).toULong(), library.pill.value?.endsAtMs)
                advanceTimeBy(5000)
                library.removeTrack(library.views.value.singleTracks.first().trackGuid)
                runCurrent()
                val replacement = library.pill.value
                advanceTimeBy(duration - 1)
                runCurrent()
                assertEquals(replacement, library.pill.value)
                advanceTimeBy(1)
                runCurrent()
                assertNull(library.pill.value)
            }
        }
    }

    @Test fun backgroundDiscardsUndoAndNextActionHidesUntimedPill() = runTest {
        withLibrary(UndoPillTime.UntilNextAction) { library, files, owner ->
            val release = library.views.value.releases.first()
            val page = FeedPage("https://node.example").use { it.view("en") }
            library.removeRelease(release.feedGuid)
            runCurrent()
            assertNotNull(library.pill.value)
            assertNull(library.pill.value?.endsAtMs)
            advanceTimeBy(60000)
            runCurrent()
            assertNotNull(library.pill.value)
            assertTrue(library.add(LibraryAddTarget.Release(release), page))
            runCurrent()
            assertNull(library.pill.value)
            for (action in listOf<() -> Unit>(
                { library.action() },
                { library.follow(Follow(FollowKind.CURATOR, "curator", "Curator")) },
                { library.unfollow(Follow(FollowKind.CURATOR, "curator", "Curator")) },
            )) {
                library.removeRelease(release.feedGuid)
                runCurrent()
                assertNotNull(library.pill.value)
                action()
                runCurrent()
                assertNull(library.pill.value)
                library.add(LibraryAddTarget.Release(release), page)
                runCurrent()
            }
            library.removeRelease(release.feedGuid)
            runCurrent()
            val number = requireNotNull(library.pill.value?.undo)
            val removed = files.readLibrary()
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            runCurrent()
            assertNull(library.pill.value)
            owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
            library.undo(number)
            runCurrent()
            assertArrayEquals(removed, files.readLibrary())
        }
    }

    @Test fun undoKeepsAnAdditionThroughTheOwner() = runTest {
        withLibrary { library, _, _ ->
            val before = library.views.value
            val release = before.releases.first()
            library.removeTrack(release.tracks.first().trackGuid)
            runCurrent()
            val number = requireNotNull(library.pill.value?.undo)
            val added = before.singleTracks.first().copy(trackGuid = "new-single")
            val page = FeedPage("https://node.example").use { it.view("en") }
            library.add(LibraryAddTarget.Tracks(listOf(added)), page)
            library.undo(number)
            runCurrent()
            assertEquals(before.releases, library.views.value.releases)
            assertEquals(before.singleTracks + added, library.views.value.singleTracks)
        }
    }
    @Test fun upNextRemovalKeepsIndexesAndUndoThroughAnAddition() = runTest {
        val restored = mutableListOf<List<IndexedQueueItem>>()
        withLibrary(restoreUpNext = { restored.add(it) }) { library, _, _ ->
            val items = listOf(1u, 3u).map { index ->
                IndexedQueueItem(index, QueueItem(group = MediumGroup.MUSIC, id = "id-$index", feedGuid = "feed",
                    trackGuid = "track-$index", title = "Track $index", artist = "Artist",
                    imageUrl = null, audioUrl = "https://example.org/$index.mp3", candidates = emptyList(),
                        durationSeconds = 60.0, isExplicit = false, versions = emptyList()))
            }
            library.removedFromUpNext(items)
            runCurrent()
            val removal = requireNotNull(library.pill.value)
            assertEquals("Removed 2 tracks", removal.text)
            val undo = requireNotNull(removal.undo)
            library.addedToUpNext(UpNextPlace.NEXT, listOf("added"))
            runCurrent()
            assertEquals("Plays next", library.pill.value?.text)
            assertNull(library.pill.value?.undo)
            advanceTimeBy(3000)
            runCurrent()
            assertEquals(removal.text, library.pill.value?.text)
            assertEquals(undo, library.pill.value?.undo)
            library.undo(undo)
            runCurrent()
            assertEquals(listOf(items), restored)
            assertNull(library.pill.value)
            library.undo(undo)
            runCurrent()
            assertEquals(1, restored.size)
        }
    }

    @Test fun upNextAdditionShowsShortPillWithoutUndo() = runTest {
        withLibrary { library, _, _ ->
            library.addedToUpNext(UpNextPlace.NEXT, listOf("added"))
            runCurrent()
            assertEquals("Plays next", library.pill.value?.text)
            assertNull(library.pill.value?.undo)
            advanceTimeBy(3000)
            runCurrent()
            assertNull(library.pill.value)
        }
    }

    @Test fun playlistRemovalAndDeletionUndoThroughTheSharedPill() = runTest {
        withLibrary(playlists = true) { library, files, _ ->
            val before = library.playlists.value
            val playlist = before.playlists.first()
            library.removePlaylistEntry(playlist.id, playlist.entries.first())
            runCurrent()
            assertTrue(library.playlists.value.playlists.first().entries.isEmpty())
            val undo = requireNotNull(library.pill.value?.undo)
            library.undo(undo)
            runCurrent()
            assertEquals(before, library.playlists.value)
            PlaylistsModel().use { stored ->
                stored.update(PlaylistsEvent.Load(files.readPlaylists()))
                assertEquals(before, stored.view())
            }
            library.deletePlaylist(playlist)
            runCurrent()
            assertTrue(library.playlists.value.playlists.isEmpty())
            library.undo(requireNotNull(library.pill.value?.undo))
            runCurrent()
            assertEquals(before, library.playlists.value)
        }
    }

    @Test fun invalidPlaylistTrackRestoresTheStoredViewAndShowsFailure() = runTest {
        withLibrary(playlists = true) { library, files, _ ->
            val before = library.playlists.value
            val bytes = files.readPlaylists()
            val playlist = before.playlists.first()
            launch { assertFalse(library.addToPlaylist(playlist.id,
                listOf(playlist.entries.first().track.copy(valueBlocks = "{")))) }
            runCurrent()
            assertEquals(before, library.playlists.value)
            assertArrayEquals(bytes, files.readPlaylists())
            assertTrue(library.playlistError.value)
            assertNull(library.pill.value)
        }
    }

    @Test fun playlistWriteFailureDoesNotPublishTheUnsavedPlaylist() = runTest {
        withLibrary { library, _, _ ->
            val folder = temporary.root.listFiles()!!.single()
            assertTrue(File(folder, "playlists.json").mkdir())
            launch { assertFalse(library.createPlaylist("Unsaved")) }
            runCurrent()
            assertTrue(library.playlistError.value)
            assertTrue(library.playlists.value.playlists.isEmpty())
            assertTrue(File(folder, "playlists.json").isDirectory)
        }
    }

}
