package org.rainbrook.rainbrook.library

import java.io.File
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.search.LibraryBinding
import uniffi.musicindex_ffi.*

class LibraryRestoreTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun fixture(): LibraryView = LibraryModel().use {
        it.update(LibraryEvent.Load(File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes(), null))
        it.view("en")
    }

    private fun release(seed: LibraryRelease, suffix: String) = seed.copy(feedGuid = "release-$suffix",
        tracks = seed.tracks.map { it.copy(feedGuid = "release-$suffix", trackGuid = "${it.trackGuid}-$suffix") })

    @Test fun restoresBytesAndOrderWithLaterAdditionsAndOneWrite() {
        val seed = fixture()
        for (kind in listOf("release", "release-track", "single")) {
            for (addLater in listOf(false, true)) {
                val libraryFolder = temporary.newFolder()
                val files = LibraryFiles(libraryFolder)
                LibraryModel().use { model ->
                    val binding = LibraryBinding(model, files)
                    val releases = listOf(seed.releases.first(), release(seed.releases.first(), "second"))
                    val tracks = seed.singleTracks + seed.singleTracks.first().copy(trackGuid = "third-single")
                    binding.update(releases.map { LibraryEvent.AddRelease(it) } + tracks.map { LibraryEvent.AddTrack(it) })
                    val before = model.view("en")
                    val original = files.readLibrary()
                    binding.update(when (kind) {
                        "release" -> LibraryEvent.RemoveRelease(releases.first().feedGuid)
                        "release-track" -> LibraryEvent.RemoveTrack(releases.first().tracks.first().trackGuid)
                        else -> LibraryEvent.RemoveTrack(tracks[1].trackGuid)
                    })
                    val removal = LibraryBeforeRemoval(before, model.view("en"))
                    val laterRelease = release(releases.first(), "later")
                    val laterTrack = tracks.first().copy(trackGuid = "later-single")
                    if (addLater) binding.update(listOf(LibraryEvent.AddRelease(laterRelease), LibraryEvent.AddTrack(laterTrack)))
                    temporary.root.toPath().fileSystem.newWatchService().use { watcher ->
                        libraryFolder.toPath().register(watcher, ENTRY_CREATE)
                        binding.update(restoreEvents(removal, model.view("en")))
                        val events = mutableListOf<java.nio.file.WatchEvent<*>>()
                        var key = watcher.poll(1, TimeUnit.SECONDS)
                        while (key != null) {
                            events.addAll(key.pollEvents())
                            key.reset()
                            key = watcher.poll(100, TimeUnit.MILLISECONDS)
                        }
                        assertEquals("$kind, added=$addLater", 1,
                            events.filter { it.context().toString().endsWith(".tmp") }.sumOf { it.count() })
                    }
                    if (addLater) {
                        assertEquals(releases + laterRelease, model.view("en").releases)
                        assertEquals(tracks + laterTrack, model.view("en").singleTracks)
                        LibraryModel().use { expected ->
                            expected.update(LibraryEvent.Load(original, null))
                            expected.update(LibraryEvent.AddRelease(laterRelease))
                            val bytes = expected.update(LibraryEvent.AddTrack(laterTrack)).filterIsInstance<LibraryEffect.SaveLibrary>().single().json
                            assertArrayEquals(bytes, files.readLibrary())
                        }
                    } else assertArrayEquals(original, files.readLibrary())
                }
            }
        }
    }

    @Test fun keepsCurrentValuesAndAvoidsRemovingTracksInsidePresentReleases() {
        val seed = fixture()
        LibraryModel().use { model ->
            val release = seed.releases.first()
            model.update(LibraryEvent.AddRelease(release))
            val before = model.view("en")
            model.update(LibraryEvent.AddRelease(release.copy(title = "New title")))
            val now = model.view("en")
            assertTrue(restoreEvents(LibraryBeforeRemoval(before, now), now).isEmpty())
        }
    }

    @Test fun publicAndPrivateShowsKeepTheirLastEpisodeRemovalAndRestoreIt() {
        for (privateFeed in listOf(false, true)) {
            val seed = fixture().releases.first()
            val feedGuid = if (privateFeed) "private:show" else "show"
            val group = if (privateFeed) MediumGroup.MUSIC else MediumGroup.PODCAST
            val source = if (privateFeed) """{"privateFeed":{}}""" else null
            val episode = seed.tracks.first().copy(feedGuid = feedGuid, group = group, medium = "podcast", source = source)
            val show = seed.copy(feedGuid = feedGuid, group = group, medium = "podcast", source = source, tracks = listOf(episode))
            LibraryModel().use { model ->
                model.update(LibraryEvent.AddRelease(show))
                val before = model.view("en")
                model.update(LibraryEvent.RemoveTrack(episode.trackGuid))
                val after = model.view("en")
                assertEquals(feedGuid, after.releases.single().feedGuid)
                assertTrue(after.releases.single().tracks.isEmpty())
                assertEquals(1, after.releases.single().removedEpisodes.size)
                if (!privateFeed) assertTrue(after.lists.podcasts.shows.single().isSavedShow)

                val events = restoreEvents(LibraryBeforeRemoval(before, after), after)
                assertEquals(listOf(LibraryEvent.RestoreEpisodes(before.releases.single(), listOf(episode.trackGuid))), events)
                events.forEach(model::update)
                assertEquals(before.releases, model.view("en").releases)
            }
        }
    }

    @Test fun undoRestoresOnlyEpisodesRemovedByItsAction() {
        val seed = fixture().releases.first()
        val show = seed.copy(group = MediumGroup.PODCAST, tracks = seed.tracks.take(2).map { it.copy(group = MediumGroup.PODCAST) })
        val (first, second) = show.tracks
        LibraryModel().use { model ->
            model.update(LibraryEvent.AddRelease(show))
            val before = model.view("en")
            model.update(LibraryEvent.RemoveTrack(first.trackGuid))
            val removal = LibraryBeforeRemoval(before, model.view("en"))
            model.update(LibraryEvent.RemoveTrack(second.trackGuid))
            restoreEvents(removal, model.view("en")).forEach(model::update)
            val restored = model.view("en").releases.single()
            assertEquals(listOf(first.trackGuid), restored.tracks.map { it.trackGuid })
            assertEquals(listOf(second.trackGuid), restored.removedEpisodes)
        }
    }

}
