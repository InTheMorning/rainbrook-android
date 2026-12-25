package org.rainbrook.rainbrook.search

import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.SearchListRowTarget

fun SearchListRowTarget.page(): Page? = when (this) {
    is SearchListRowTarget.Search -> null
    is SearchListRowTarget.Release -> Page.Release(feedGuid, title)
    is SearchListRowTarget.Track -> Page.Release(feedGuid, title, trackGuid)
    is SearchListRowTarget.Playlist -> Page.Playlist(feedGuid, title)
    is SearchListRowTarget.Curator -> Page.Curator(feedGuid, name)
    is SearchListRowTarget.ArtistPublisher -> Page.ArtistPublisher(feedGuid, name)
    is SearchListRowTarget.ArtistName -> Page.ArtistName(artistKey, name)
    is SearchListRowTarget.Show -> Page.Podcast(feedGuid, null, title)
    is SearchListRowTarget.Episode -> Page.Podcast(feedGuid, trackGuid, title)
}

fun SearchListRowTarget.open(onPage: (Page) -> Unit, onSearch: (String) -> Unit) {
    when (this) {
        is SearchListRowTarget.Search -> onSearch(query)
        else -> page()?.let(onPage)
    }
}
