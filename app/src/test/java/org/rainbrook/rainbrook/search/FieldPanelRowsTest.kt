package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class FieldPanelRowsTest {
    private val plan = nodeOptions(0u, ByteArray(0)).list.plan
    private val names = ArtistNamesView(false, FilterState.Off,
        listOf(ArtistNameListRow(false, "name:ab", "Ab Artist", null, null)), ListState.Idle)

    private fun fields(text: String) = fieldListRows(text, text.length.toUInt(), SearchLibrary.ABSENT, plan, "en")

    @Test fun termsWithNoLettersHaveNoRows() {
        for (text in listOf("", " ", "foo ")) {
            assertTrue(fieldPanelRows(fields(text), null, "Music Index").isEmpty())
        }
    }

    @Test fun fieldRowsShowTheValuesAndExampleAndSpeakTheDescription() {
        val fields = fields("art")
        val row = fields.rows.first() as SearchFieldListRow.Field
        val panel = fieldPanelRows(fields, null, "Music Index").single()
        assertEquals("field:artist:", panel.id)
        assertEquals("artist:", panel.title)
        assertEquals("${row.field.valuesText} · ${row.field.example}", panel.detail)
        assertEquals("artist:, ${row.field.valuesText}, ${row.field.example}, ${row.field.description}", panel.spoken)
        assertEquals(SearchFieldChoice.Row(row), panel.choice)
    }

    @Test fun kindWithNoValueShowsAllFixedValues() {
        val fields = fields("kind:")
        val rows = fieldPanelRows(fields, null, "Music Index")
        assertTrue(rows.isNotEmpty())
        assertEquals(fields.rows.map { SearchFieldChoice.Row(it) }, rows.map { it.choice })
        rows.zip(fields.rows).forEach { (row, fieldRow) ->
            val value = fieldRow as SearchFieldListRow.Value
            assertEquals("value:kind::${value.value.word}", row.id)
            assertEquals(value.value.word, row.title)
            assertEquals(value.value.description, row.detail)
            assertEquals("${row.title}, ${row.detail}", row.spoken)
        }
    }

    @Test fun aFieldErrorShowsNoNameRows() {
        val fields = fields("after:x")
        val request = requireNotNull(fields("artist:ab").names)
        val library = LibraryNameRow(id = "Library:ab artist", name = "Ab Artist", isExplicit = false)
        assertNotNull(fields.error)
        assertTrue(fieldPanelRows(fields, request to names, "Music Index", request to listOf(library), "Library").isEmpty())
    }

    @Test fun namesRequireTheMatchingFieldAndPrefix() {
        val fields = fields("artist:ab")
        val request = requireNotNull(fields.names)
        assertFalse(fieldPanelRows(fields, request.copy(prefix = "a") to names, "Music Index").any { it.id.startsWith("name:") })
        assertFalse(fieldPanelRows(fields, null, "Music Index").any { it.id.startsWith("name:") })
        val row = fieldPanelRows(fields, request to names, "Music Index").last()
        assertEquals(FieldPanelRow("name:name:ab", "Ab Artist", "Music Index", "Ab Artist, Music Index", SearchFieldChoice.Name("Ab Artist")), row)
        val releases = fields("release:ab")
        assertFalse(fieldPanelRows(releases, request to names, "Music Index").any { it.id.startsWith("name:") })
    }

    @Test fun libraryNamesComeFirstAndKeepTheirBindingKeys() {
        val name = "Ab Artist"
        val library = LibraryNameRow(id = "Library:ab artist", name = name, isExplicit = false)
        for (text in listOf("artist:ab", "release:ab")) {
            val fields = fields(text)
            val request = requireNotNull(fields.names)
            val rows = fieldPanelRows(fields, request to names, "Music Index", request to listOf(library), "Library")
                .filter { it.title == name }
            assertEquals(listOf("Library", "Music Index"), rows.map { it.detail })
            assertEquals(listOf("$name, Library", "$name, Music Index"), rows.map { it.spoken })
            assertEquals(library.id, rows.first().id)
            assertNotEquals(rows.first().id, rows.last().id)
            assertEquals(SearchFieldChoice.Name(name), rows.first().choice)
        }
    }
}
