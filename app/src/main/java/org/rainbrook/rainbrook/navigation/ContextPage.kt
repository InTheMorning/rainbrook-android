package org.rainbrook.rainbrook.navigation

import uniffi.musicindex_ffi.QueuePage
import uniffi.musicindex_ffi.SearchListRowTarget

/**
 * The stored page of a queue context that starts from this page (musicindex ADR 0173 R-PLAYERLINK-1). A page of the app
 * only gets an `App` value: a word, a colon and the key. A page that starts no queue gives null.
 */
internal fun Page.contextPage(title: String): QueuePage? = when (this) {
    is Page.Release -> QueuePage.Target(SearchListRowTarget.Release(feedGuid, title))
    is Page.Podcast -> QueuePage.Target(SearchListRowTarget.Show(feedGuid, title))
    is Page.Playlist -> QueuePage.Target(SearchListRowTarget.Playlist(feedGuid, title))
    is Page.Curator -> QueuePage.Target(SearchListRowTarget.Curator(feedGuid, name))
    is Page.ArtistPublisher -> QueuePage.Target(SearchListRowTarget.ArtistPublisher(feedGuid, name))
    is Page.ArtistName -> QueuePage.Target(SearchListRowTarget.ArtistName(key, name))
    is Page.PersonalPlaylist -> QueuePage.App("playlist:$id")
    is Page.PrivateRelease -> QueuePage.App("private:$feedGuid")
    is Page.LibraryShow -> QueuePage.App("show:$feedGuid")
    else -> null
}

/** The page of a stored `App` value, or null when the app cannot read the value. */
internal fun QueuePage.App.page(title: String): Page? {
    val key = value.substringAfter(':', "")
    if (key.isEmpty()) return null
    return when (value.substringBefore(':')) {
        "playlist" -> Page.PersonalPlaylist(key, title)
        "private" -> Page.PrivateRelease(key, title)
        "show" -> Page.LibraryShow(key, title)
        else -> null
    }
}

/** Closes the player and opens [page]. The same page at the top of the stack gets no second entry. */
internal fun NavState.openPlayerPage(page: Page, context: Boolean = false): NavState {
    val top = stacks.getValue(selected).last()
    val samePage = top.pageKey()?.let { it == page.pageKey() } == true
    val closed = closePlayer()
    return if (top == page || (samePage && (context || top.playerTrack() == page.playerTrack()))) closed
    else closed.push(page)
}

private fun Page.playerTrack(): String? = when (this) {
    is Page.Release -> trackGuid
    is Page.Podcast -> trackGuid
    else -> null
}

/** The stored page with no name, because the player and a list can write the name of one artist differently. */
private fun Page.pageKey(): QueuePage? = when (this) {
    is Page.Curator -> copy(name = "")
    is Page.ArtistPublisher -> copy(name = "")
    is Page.ArtistName -> copy(name = "")
    else -> this
}.contextPage("")
