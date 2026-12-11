package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.ArtistBrowseRow
import uniffi.musicindex_ffi.ArtistBrowseGroup

sealed interface BrowseItem {
    val key: String
    data class Heading(val letter: String, val groupId: String) : BrowseItem {
        override val key get() = "heading:$groupId"
    }
    data class Row(val row: ArtistBrowseRow) : BrowseItem {
        override val key get() = row.id
    }
}

fun browseItems(rows: List<ArtistBrowseRow>, groups: List<ArtistBrowseGroup>): List<BrowseItem> = buildList {
    val headings = groups.associateBy { it.firstRow.toInt() }
    rows.forEachIndexed { index, row ->
        headings[index]?.let { add(BrowseItem.Heading(it.letter, it.id)) }
        add(BrowseItem.Row(row))
    }
}

fun jumpIndex(items: List<BrowseItem>, rowId: String): Int? {
    val index = items.indexOfFirst { it is BrowseItem.Row && it.row.id == rowId }
    if (index < 0) return null
    return if (items.getOrNull(index - 1) is BrowseItem.Heading) index - 1 else index
}
