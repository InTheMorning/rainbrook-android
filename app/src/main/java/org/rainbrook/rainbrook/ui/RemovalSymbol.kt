package org.rainbrook.rainbrook.ui

import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.CoverSource
import org.rainbrook.rainbrook.cover.keyCoverSource
import org.rainbrook.rainbrook.library.LibraryItem

internal enum class Removal { PLAYLIST, QUEUE, LIBRARY, PRIVATE_ITEM, DOWNLOAD, DELETE_PLAYLIST, DELETE_STATION }

internal fun Removal.drawable(): Int? = when (this) {
    Removal.PLAYLIST -> R.drawable.playlist_off
    Removal.QUEUE -> R.drawable.queue_off
    Removal.LIBRARY -> R.drawable.library_off
    Removal.DOWNLOAD -> R.drawable.file_download_off_default
    Removal.PRIVATE_ITEM, Removal.DELETE_PLAYLIST, Removal.DELETE_STATION -> null
}

internal fun LibraryItem.libraryRemoval(): Removal =
    if (keyCoverSource(feedGuid) == CoverSource.PrivateFeed) Removal.PRIVATE_ITEM
    else Removal.LIBRARY
