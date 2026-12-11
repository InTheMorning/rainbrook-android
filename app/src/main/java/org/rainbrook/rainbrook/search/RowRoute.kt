package org.rainbrook.rainbrook.search

import org.rainbrook.rainbrook.navigation.Page
import uniffi.musicindex_ffi.SearchListRowTarget

fun SearchListRowTarget.page(): Page = when (this) {
    is SearchListRowTarget.Release -> Page.Release(feedGuid, title)
    is SearchListRowTarget.Playlist -> Page.Playlist(feedGuid, title)
    is SearchListRowTarget.Curator -> Page.Curator(feedGuid, name)
    is SearchListRowTarget.ArtistPublisher -> Page.ArtistPublisher(feedGuid, name)
    is SearchListRowTarget.ArtistName -> Page.ArtistName(artistKey, name)
}
