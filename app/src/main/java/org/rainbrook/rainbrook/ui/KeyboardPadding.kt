package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity

/**
 * The pixels of the keyboard that are below the top of the keyboard and above the bottom of the node. All values are
 * in the pixels of the root. A node that ends above the keyboard gets 0.
 */
internal fun keyboardCover(imeBottom: Int, rootHeight: Int, nodeBottom: Int): Int =
    (nodeBottom - (rootHeight - imeBottom)).coerceAtLeast(0)

/**
 * Bottom padding for the part of the keyboard that covers this node. A page of the app frame ends above the mini
 * player and the navigation bar. The full keyboard height of `imePadding` then is too large: on a low screen it
 * leaves no height for the page (iPhone defect check of 2026-12-15). Put a scroll container inside this node. That
 * container keeps the focused field in view when the keyboard makes the node smaller.
 */
internal fun Modifier.keyboardPadding(): Modifier = composed {
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    var rootHeight by remember { mutableIntStateOf(0) }
    var nodeBottom by remember { mutableIntStateOf(0) }
    val cover = keyboardCover(imeBottom, rootHeight, nodeBottom)
    onGloballyPositioned {
        rootHeight = it.findRootCoordinates().size.height
        nodeBottom = it.boundsInRoot().bottom.toInt()
    }.padding(bottom = with(density) { cover.toDp() })
}
