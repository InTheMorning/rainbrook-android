package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.library.LibraryItem

internal enum class Removal { PLAYLIST, QUEUE, LIBRARY, PRIVATE_RELEASE, DOWNLOAD, DELETE_PLAYLIST, DELETE_STATION }

internal fun Removal.drawable(): Int? = when (this) {
    Removal.PLAYLIST -> R.drawable.playlist_off
    Removal.QUEUE -> R.drawable.queue_off
    Removal.LIBRARY -> R.drawable.library_off
    Removal.DOWNLOAD -> R.drawable.file_download_off_default
    Removal.PRIVATE_RELEASE, Removal.DELETE_PLAYLIST, Removal.DELETE_STATION -> null
}

internal fun LibraryItem.libraryRemoval(): Removal =
    if (this is LibraryItem.Release && keyCoverSource(feedGuid) == CoverSource.PrivateFeed) Removal.PRIVATE_RELEASE
    else Removal.LIBRARY
