package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.ArtistNamesView
import uniffi.musicindex_ffi.LibraryNameRow
import uniffi.musicindex_ffi.SearchFieldChoice
import uniffi.musicindex_ffi.SearchFieldList
import uniffi.musicindex_ffi.SearchFieldListRow
import uniffi.musicindex_ffi.SearchNameRequest

data class FieldPanelRow(
    val id: String,
    val title: String,
    val values: String,
    val detail: String,
    val spoken: String,
    val choice: SearchFieldChoice,
)

fun fieldPanelRows(
    fields: SearchFieldList,
    names: Pair<SearchNameRequest, ArtistNamesView>?,
    source: String,
    libraryNames: Pair<SearchNameRequest, List<LibraryNameRow>>? = null,
    librarySource: String = "",
): List<FieldPanelRow> = buildList {
    fields.rows.forEach { row ->
        val title: String
        val values: String
        val detail: String
        val id: String
        when (row) {
            is SearchFieldListRow.Field -> {
                id = "field:${row.field.token}"
                title = row.field.token
                values = row.field.valuesText
                detail = row.field.description
            }
            is SearchFieldListRow.Value -> {
                id = "value:${row.token}:${row.value.word}"
                title = row.value.word
                values = ""
                detail = row.value.description
            }
        }
        add(FieldPanelRow(id, title, values, detail,
            listOf(title, values, detail).filter { it.isNotEmpty() }.joinToString(", "), SearchFieldChoice.Row(row)))
    }
    // musicindex ADR 0112 R-QUERY-19 items 2 and 3: each name row states its source, and equal names stay two rows.
    if (fields.error == null && libraryNames != null && libraryNames.first == fields.names) {
        libraryNames.second.forEach { row ->
            add(FieldPanelRow(row.id, row.name, "", librarySource, "${row.name}, $librarySource", SearchFieldChoice.Name(row.name)))
        }
    }
    if (fields.error == null && names != null && names.first == fields.names) {
        names.second.rows.forEach { row ->
            add(FieldPanelRow("name:${row.id}", row.name, "", source, "${row.name}, $source", SearchFieldChoice.Name(row.name)))
        }
    }
}
