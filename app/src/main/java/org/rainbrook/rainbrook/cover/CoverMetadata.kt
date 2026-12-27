@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.cover

import android.os.Bundle
import androidx.media3.common.MediaMetadata
import org.rainbrook.rainbrook.PlaybackService
import org.rainbrook.rainbrook.player.displayAlbum
import org.rainbrook.rainbrook.relay.ShownTrack

private const val SOURCE = "org.rainbrook.rainbrook.COVER_SOURCE"

/** The extras of a track that the app shows. They carry the cover source through the media session. */
fun coverExtras(source: CoverSource): Bundle = Bundle().apply {
    putString(SOURCE, source.name)
    putBoolean(PlaybackService.EXTRA_SHOWN_TRACK, true)
}

/** An unknown source is private, so that an error cannot send a private cover to the index (musicindex ADR 0124). */
fun MediaMetadata.coverSource(): CoverSource =
    extras?.getString(SOURCE)?.let { value -> CoverSource.entries.find { it.name == value } } ?: CoverSource.PrivateFeed

fun MediaMetadata.shownTrack(): ShownTrack = ShownTrack(
    artist?.toString()?.ifEmpty { null }, title?.toString().orEmpty(), artworkUri?.toString(), coverSource(),
    displayAlbum(),
)
