package org.rainbrook.rainbrook.search

import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.SearchListRowTarget

fun SearchListRowTarget.page(): Page? = when (this) {
    is SearchListRowTarget.Search -> null
    is SearchListRowTarget.Release -> Page.Release(feedGuid, title)
    is SearchListRowTarget.Playlist -> Page.Playlist(feedGuid, title)
    is SearchListRowTarget.Curator -> Page.Curator(feedGuid, name)
    is SearchListRowTarget.ArtistPublisher -> Page.ArtistPublisher(feedGuid, name)
    is SearchListRowTarget.ArtistName -> Page.ArtistName(artistKey, name)
    // musicindex ADR 0149 R-PODSEARCH-1 item 5 needs a page in the group podcast. The crate has no such page yet
    // (docs/tasks/podcast-search-task-001.md §Open Points item 1).
    is SearchListRowTarget.Show, is SearchListRowTarget.Episode -> null
}

fun SearchListRowTarget.open(onPage: (Page) -> Unit, onSearch: (String) -> Unit) {
    when (this) {
        is SearchListRowTarget.Search -> onSearch(query)
        else -> page()?.let(onPage)
    }
}
