package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.ArtistNamesView
import uniffi.musicindex_ffi.SearchFieldChoice
import uniffi.musicindex_ffi.SearchFieldList
import uniffi.musicindex_ffi.SearchFieldListRow

data class FieldPanelRow(
    val id: String,
    val title: String,
    val values: String,
    val detail: String,
    val spoken: String,
    val choice: SearchFieldChoice,
)

fun fieldPanelRows(fields: SearchFieldList, names: ArtistNamesView, namesPrefix: String?): List<FieldPanelRow> = buildList {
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
    if (namesPrefix != null && fields.names?.token == "artist:" && namesPrefix == fields.names?.prefix) {
        names.rows.forEach { row ->
            add(FieldPanelRow("name:${row.id}", row.name, "", "", row.name, SearchFieldChoice.Name(row.name)))
        }
    }
}
