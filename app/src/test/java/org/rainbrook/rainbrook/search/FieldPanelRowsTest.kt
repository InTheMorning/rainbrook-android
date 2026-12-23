package org.rainbrook.rainbrook.search

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class FieldPanelRowsTest {
    private val plan = nodeOptions(0u, ByteArray(0)).list.plan
    private val names = ArtistNamesView(FilterState.Off,
        listOf(ArtistNameListRow("name:ab", "Ab Artist", null, null)), ListState.Idle)

    @Test fun fieldAndValueRowsKeepTheirTextAndChoices() {
        val fields = fieldListRows("ar", 2u, SearchLibrary.ABSENT, plan)
        val row = fields.rows.first() as SearchFieldListRow.Field
        val panel = fieldPanelRows(fields, null, "Music Index").first()
        assertEquals("field:${row.field.token}", panel.id)
        assertEquals(row.field.token, panel.title)
        assertEquals(row.field.valuesText, panel.values)
        assertEquals(row.field.description, panel.detail)
        assertEquals("${panel.title}, ${panel.values}, ${panel.detail}", panel.spoken)
        assertEquals(SearchFieldChoice.Row(row), panel.choice)
        val values = fieldListRows("kind:", 5u, SearchLibrary.ABSENT, plan)
        val value = values.rows.first() as SearchFieldListRow.Value
        val item = fieldPanelRows(values, null, "Music Index").first()
        assertEquals("value:${value.token}:${value.value.word}", item.id)
        assertEquals(value.value.word, item.title)
        assertEquals("", item.values)
        assertEquals(value.value.description, item.detail)
        assertEquals("${item.title}, ${item.detail}", item.spoken)
        assertEquals(SearchFieldChoice.Row(value), item.choice)
    }

    @Test fun namesRequireTheMatchingFieldAndPrefix() {
        val fields = fieldListRows("artist:ab", 9u, SearchLibrary.ABSENT, plan)
        val request = requireNotNull(fields.names)
        assertFalse(fieldPanelRows(fields, request.copy(prefix = "a") to names, "Music Index").any { it.id.startsWith("name:") })
        assertFalse(fieldPanelRows(fields, null, "Music Index").any { it.id.startsWith("name:") })
        val row = fieldPanelRows(fields, request to names, "Music Index").last()
        assertEquals(FieldPanelRow("name:name:ab", "Ab Artist", "", "Music Index", "Ab Artist, Music Index", SearchFieldChoice.Name("Ab Artist")), row)
        val releases = fieldListRows("release:ab", 10u, SearchLibrary.ABSENT, plan)
        assertFalse(fieldPanelRows(releases, request to names, "Music Index").any { it.id.startsWith("name:") })
    }

    @Test fun libraryNamesComeFirstAndKeepTheirBindingKeys() {
        val name = "Ab Artist"
        val library = LibraryNameRow("Library:ab artist", name)
        for (text in listOf("artist:ab", "release:ab")) {
            val fields = fieldListRows(text, text.length.toUInt(), SearchLibrary.ABSENT, plan)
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
