package org.rainbrook.rainbrook.search

import uniffi.musicindex_ffi.ArtistBrowseRow
import uniffi.musicindex_ffi.ArtistBrowseGroup

sealed interface BrowseItem {
    val key: String
    data class Heading(val letter: String, val groupId: String) : BrowseItem {
        override val key get() = "heading:$groupId"
    }
    data class Row(val row: ArtistBrowseRow, val second: ArtistBrowseRow? = null) : BrowseItem {
        override val key get() = row.id
        val entries get() = listOfNotNull(row, second)
    }
}

fun browseItems(rows: List<ArtistBrowseRow>, groups: List<ArtistBrowseGroup>, tiles: Boolean = false): List<BrowseItem> = buildList {
    val headings = groups.associateBy { it.firstRow.toInt() }
    var index = 0
    while (index < rows.size) {
        headings[index]?.let { add(BrowseItem.Heading(it.letter, it.id)) }
        val second = if (tiles && index + 1 !in headings) rows.getOrNull(index + 1) else null
        add(BrowseItem.Row(rows[index], second))
        index += if (second == null) 1 else 2
    }
}

fun jumpIndex(items: List<BrowseItem>, rowId: String): Int? {
    val index = items.indexOfFirst { it is BrowseItem.Row && (it.row.id == rowId || it.second?.id == rowId) }
    if (index < 0) return null
    return if (items.getOrNull(index - 1) is BrowseItem.Heading) index - 1 else index
}
