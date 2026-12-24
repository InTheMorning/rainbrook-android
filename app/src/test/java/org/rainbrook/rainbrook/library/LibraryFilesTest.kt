package org.rainbrook.rainbrook.library

import java.io.File
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.search.LibraryBinding
import uniffi.musicindex_ffi.*

class LibraryFilesTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun bindingSavesExactBytesAndReplacesBothFilesAtomically() {
        val folder = temporary.root
        val files = LibraryFiles(folder)
        assertNull(files.readLibrary())
        assertNull(files.readFollows())
        LibraryModel().use { actual -> LibraryModel().use { expected ->
            val binding = LibraryBinding(actual, files)
            val bytes = File(requireNotNull(System.getProperty("musicindex.iphoneLibrary"))).readBytes()
            val events = listOf(LibraryEvent.Load(bytes, null),
                LibraryEvent.Follow(Follow(FollowKind.CURATOR, "curator", "Curator")),
                LibraryEvent.Follow(Follow(FollowKind.CURATOR, "other", "Other")),
                LibraryEvent.RemoveRelease(""))
            events.forEach { event ->
                val effects = expected.update(event)
                binding.update(event)
                effects.forEach { effect -> when (effect) {
                    is LibraryEffect.SaveLibrary -> assertArrayEquals(effect.json, files.readLibrary())
                    is LibraryEffect.SaveFollows -> assertArrayEquals(effect.json, files.readFollows())
                    else -> Unit
                } }
            }
            val guid = actual.view("en").releases.first().feedGuid
            listOf(LibraryEvent.RemoveRelease(guid), LibraryEvent.RemoveTrack(actual.view("en").singleTracks.first().trackGuid))
                .forEach { event ->
                    val effects = expected.update(event)
                    binding.update(event)
                    val save = effects.single { it is LibraryEffect.SaveLibrary } as LibraryEffect.SaveLibrary
                    assertArrayEquals(save.json, files.readLibrary())
                }
        } }
        assertEquals(setOf("library.json", "follows.json"), folder.list()!!.toSet())
    }

    @Test fun clockUsesTheLocalStartOfDayAcrossTheDaylightSavingChange() {
        val noon = Instant.parse("2024-03-10T18:00:00Z").epochSecond
        val midnight = Instant.parse("2024-03-10T05:00:00Z").epochSecond
        LibraryModel().use { model ->
            val binding = LibraryBinding(model, LibraryFiles(temporary.root), { noon },
                { ZoneId.of("America/Montreal") })
            assertEquals(LibraryEvent.Clock(123uL, noon, midnight), binding.clock(123uL))
        }
    }

    @Test fun constructorUsesSuppliedFileNames() {
        val files = LibraryFiles(temporary.root, "music.json", "people.json")
        files.saveLibrary(byteArrayOf(1, 2))
        files.saveLibrary(byteArrayOf(3))
        files.saveFollows(byteArrayOf(4))
        assertArrayEquals(byteArrayOf(3), files.readLibrary())
        assertArrayEquals(byteArrayOf(4), files.readFollows())
        assertEquals(setOf("music.json", "people.json"), temporary.root.list()!!.toSet())
    }
}
