package org.rainbrook.rainbrook.library

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uniffi.musicindex_ffi.*

class PlaylistsFilesTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun fixture() = File(requireNotNull(System.getProperty("musicindex.iphonePlaylists"))).readBytes()

    private fun jsonValue(value: Any?): Any? = when (value) {
        is JSONObject -> value.keys().asSequence().associateWith { jsonValue(value.get(it)) }
        is JSONArray -> (0 until value.length()).map { jsonValue(value.get(it)) }
        is Number -> value.toDouble()
        else -> value
    }

    @Test fun additionPreservesTheIphoneDocument() {
        PlaylistsModel().use { model ->
            val bytes = fixture()
            model.update(PlaylistsEvent.Load(bytes))
            val playlist = model.view().playlists.first()
            val effects = model.update(PlaylistsEvent.Add(playlist.id,
                listOf(PersonalPlaylistEntry("added-entry", playlist.entries.first().track))))
            val saved = JSONObject((effects.single() as PlaylistsEffect.SavePlaylists).json.toString(Charsets.UTF_8))
            val entries = saved.getJSONArray("playlists").getJSONObject(0).getJSONArray("entries")
            assertEquals("added-entry", entries.getJSONObject(entries.length() - 1).getString("id"))
            entries.remove(entries.length() - 1)
            assertEquals(jsonValue(JSONObject(bytes.toString(Charsets.UTF_8))), jsonValue(saved))
        }
    }

    @Test fun restoreSavesTheViewBeforeRemoval() {
        PlaylistsModel().use { model ->
            model.update(PlaylistsEvent.Load(fixture()))
            val before = model.view()
            val snapshot = model.snapshot()
            val playlist = before.playlists.first()
            model.update(PlaylistsEvent.Remove(playlist.id, listOf(playlist.entries.first().id)))
            assertTrue(model.view().playlists.first().entries.isEmpty())
            assertTrue(model.restore(snapshot).single() is PlaylistsEffect.SavePlaylists)
            assertEquals(before, model.view())
            model.update(PlaylistsEvent.Delete(playlist.id))
            assertTrue(model.view().playlists.isEmpty())
            assertTrue(model.restore(snapshot).single() is PlaylistsEffect.SavePlaylists)
            assertEquals(before, model.view())
        }
    }

    @Test fun playlistFilesKeepExactBytes() {
        val files = LibraryFiles(temporary.root)
        assertNull(files.readPlaylists())
        files.savePlaylists(byteArrayOf(1, 2))
        files.savePlaylists(fixture())
        assertArrayEquals(fixture(), files.readPlaylists())
        assertEquals(setOf("playlists.json"), temporary.root.list()!!.toSet())
    }
}
