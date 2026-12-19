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

    /** A stored track with no candidates reads as one candidate from its audioURL, and the save writes it. */
    private fun withStoredCandidates(track: JSONObject): JSONObject = track.apply {
        if (!has("candidates")) put("candidates", JSONArray().put(JSONObject().put("kind", "enclosure")
            .put("mimeType", JSONObject.NULL).put("sources", JSONArray().put(getString("audioURL")))))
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
            val expected = JSONObject(bytes.toString(Charsets.UTF_8))
            expected.getJSONArray("playlists").let { lists -> (0 until lists.length()).forEach { list ->
                lists.getJSONObject(list).getJSONArray("entries").let { entries -> (0 until entries.length()).forEach {
                    withStoredCandidates(entries.getJSONObject(it).getJSONObject("track"))
                } }
            } }
            assertEquals(jsonValue(expected), jsonValue(saved))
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
