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
    val emptyEdit = fields.edit?.let { it.start == it.end } == true
    fields.rows.forEach { row ->
        when (row) {
            is SearchFieldListRow.Field -> {
                if (emptyEdit) return@forEach
                val field = row.field
                val detail = listOf(field.valuesText, field.example).filter { it.isNotEmpty() }.joinToString(" · ")
                val spoken = listOf(field.token, field.valuesText, field.example, field.description)
                    .filter { it.isNotEmpty() }.joinToString(", ")
                add(FieldPanelRow("field:${field.token}", field.token, detail, spoken, SearchFieldChoice.Row(row)))
            }
            is SearchFieldListRow.Value -> {
                val value = row.value
                val spoken = listOf(value.word, value.description).filter { it.isNotEmpty() }.joinToString(", ")
                add(FieldPanelRow("value:${row.token}:${value.word}", value.word, value.description, spoken,
                    SearchFieldChoice.Row(row)))
            }
        }
    }
    // musicindex ADR 0112 R-QUERY-19 items 2 and 3: each name row states its source, and equal names stay two rows.
    if (fields.error == null && libraryNames != null && libraryNames.first == fields.names) {
        libraryNames.second.forEach { row ->
            add(FieldPanelRow(row.id, row.name, librarySource, "${row.name}, $librarySource", SearchFieldChoice.Name(row.name)))
        }
    }
    if (fields.error == null && names != null && names.first == fields.names) {
        names.second.rows.forEach { row ->
            add(FieldPanelRow("name:${row.id}", row.name, source, "${row.name}, $source", SearchFieldChoice.Name(row.name)))
        }
    }
}
