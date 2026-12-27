package org.rainbrook.rainbrook.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.times

/** The margin of a page, at each side of the player content. */
internal val PLAYER_MARGIN = 16.dp
internal val PLAYER_GAP = 8.dp
internal val PLAYER_MAIN_BUTTON = 80.dp
internal val PLAYER_SMALL_MAIN_BUTTON = 56.dp
internal val PLAYER_BUTTON = 48.dp

/** Below this size of the cover, the player screen scrolls. */
private val MIN_COVER = 120.dp

/** Six buttons and the small main button on one line. */
private val ONE_LINE_CONTROLS = 6 * PLAYER_BUTTON + PLAYER_SMALL_MAIN_BUTTON

/**
 * The layout of the player screen (musicindex ADR 0165 R-VIDEO-4). It uses only the window and the text size. The
 * source is not an input, so a change between Icecast and HLS moves nothing.
 */
internal data class PlayerLayout(
    val cover: Dp,
    /** The space for the title. The space stays when the title is shorter. */
    val titleLines: Int,
    /** In a low landscape window, the cover is at the start and the controls are at the end. */
    val sideBySide: Boolean,
)

internal fun playerLayout(
    width: Dp, height: Dp, titleLine: Dp, artistLine: Dp, albumLine: Dp, seekSlot: Dp, itemButtons: Dp,
): PlayerLayout {
    if (width > height && height < 480.dp) {
        val room = width - 3 * PLAYER_MARGIN - ONE_LINE_CONTROLS
        return PlayerLayout(min(height - 2 * PLAYER_GAP, room).coerceAtLeast(0.dp), 1, true)
    }
    val full = width - 2 * PLAYER_MARGIN
    // The line of the status and the source has the height of a button. Six gaps are around the five parts.
    val others = artistLine + albumLine + PLAYER_BUTTON + seekSlot + PLAYER_MAIN_BUTTON + itemButtons + 6 * PLAYER_GAP
    fun room(lines: Int) = height - others - lines * titleLine
    val lines = if (room(2) >= full) 2 else 1
    return PlayerLayout(min(full, room(lines).coerceAtLeast(MIN_COVER)).coerceAtLeast(0.dp), lines, false)
}
