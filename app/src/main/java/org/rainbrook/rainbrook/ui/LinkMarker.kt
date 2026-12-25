package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import uniffi.musicindex_ffi.LinkMarker
import uniffi.musicindex_ffi.LinkState
import uniffi.musicindex_ffi.linkRowText
import uniffi.musicindex_ffi.linkStateView

internal data class LinkMarkerPresentation(val marker: LinkMarker, val label: String?, val helpText: String?, val word: String? = null)

// The word after the credit dot is the lib row text with no role word, for example "role from the release"
// (musicindex ADR 0143 R-LINKSTATE-2 item 2).
internal fun creditStateLabel(state: LinkState?, language: String): String? =
    state?.takeUnless { it == LinkState.CONFIRMED || it == LinkState.NAME }?.let { linkRowText(it, "", language) }

internal fun linkMarkerPresentation(state: LinkState?, hollow: Boolean?, hasTypeWord: Boolean, language: String): LinkMarkerPresentation {
    if (state != null) {
        val view = linkStateView(state, language)
        return LinkMarkerPresentation(view.marker, view.label, view.helpText, if (hasTypeWord) null else creditStateLabel(state, language))
    }
    return LinkMarkerPresentation(when (hollow) {
        true -> LinkMarker.HOLLOW
        false -> LinkMarker.FILLED
        null -> LinkMarker.NONE
    }, null, null)
}

/**
 * The dot is not the only sign of the type. A type word shows, or the heading of the list gives the type (musicindex
 * ADR 0032 R-DOT-1 item 5). An empty word is no word.
 */
internal fun showsTypeDot(word: String?, typeFromHeading: Boolean): Boolean = !word.isNullOrEmpty() || typeFromHeading

@Composable
internal fun LinkStateMarker(view: LinkMarkerPresentation, color: Color, modifier: Modifier = Modifier) {
    if (view.marker == LinkMarker.NONE) return
    Canvas(modifier.size(EntityColors.dotSize.dp).testTag("type-dot").semantics {
        // TalkBack adds a period after the description, so the description has no period of its own.
        view.helpText?.let { contentDescription = it.trimEnd().trimEnd('.') }
    }) {
        when (view.marker) {
            LinkMarker.FILLED -> drawCircle(color)
            LinkMarker.HOLLOW, LinkMarker.HOLLOW_WITH_CLAIM -> {
                val width = EntityColors.ringWidth.dp.toPx()
                drawCircle(color, radius = (size.minDimension - width) / 2, style = Stroke(width))
            }
            LinkMarker.NONE -> Unit
        }
    }
}
