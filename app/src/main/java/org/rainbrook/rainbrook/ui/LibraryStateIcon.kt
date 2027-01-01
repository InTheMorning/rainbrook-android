package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick as semanticsClick
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.DownloadTap
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.libraryItemTap

/** The accessibility label of a state (musicindex ADR 0126 R-LIBRARY-3). */
@Composable
internal fun libraryStateLabel(state: LibraryItemState, waitReason: String? = null): String =
    uniffi.musicindex_ffi.libraryItemWordWithReason(state, waitReason, stringResource(R.string.language_tag))

/** The name of a tap action. The crate gives the action (`libraryItemTap`, and `playerItemTap` on the player screen). */
@Composable
internal fun libraryTapLabel(tap: DownloadTap): String = stringResource(when (tap) {
    DownloadTap.ADD_TO_LIBRARY -> R.string.library_add
    DownloadTap.MORE -> R.string.more
    DownloadTap.STOP_DOWNLOAD -> R.string.stop_download
    DownloadTap.RETRY_DOWNLOAD -> R.string.try_again
})

internal val LIBRARY_STATE_FRAME_SIZE = 48.dp

internal val LocalLibraryList = staticCompositionLocalOf { false }

@Composable
fun LibraryStateIcon(state: LibraryItemState, onClick: (() -> Unit)?, tap: DownloadTap = libraryItemTap(state),
    waitReason: String? = null) {
    if (LocalLibraryList.current && state == LibraryItemState.InLibrary) {
        Box(Modifier.size(LIBRARY_STATE_FRAME_SIZE).testTag("library-state-frame"))
        return
    }
    val description = libraryStateLabel(state, waitReason)
    val onClickLabel = libraryTapLabel(tap)
    Row(verticalAlignment = Alignment.CenterVertically) {
        LibraryPartlyCount(state)
        Box(Modifier.size(LIBRARY_STATE_FRAME_SIZE).testTag("library-state-frame")
            .then(if (onClick == null) Modifier else Modifier.clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick))
            .semantics(mergeDescendants = true) {}
            .then(Modifier.clearAndSetSemantics {
                contentDescription = description
                if (onClick != null) {
                    role = Role.Button
                    semanticsClick(label = onClickLabel) { onClick(); true }
                }
            }), contentAlignment = Alignment.Center) {
            LibraryStateSymbol(state, Modifier.size(24.dp).testTag("library-state-symbol"))
        }
    }
}

@Composable
internal fun LibraryPartlyCount(state: LibraryItemState) {
    if (state is LibraryItemState.Partly) {
        Text(
            stringResource(R.string.library_partly_count, state.downloaded.toInt(), state.of.toInt()),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

internal fun libraryStateDrawable(state: LibraryItemState): Int? = when (state) {
    LibraryItemState.NotInLibrary -> R.drawable.add_default
    LibraryItemState.InLibrary -> R.drawable.library_music_fill1
    LibraryItemState.Downloaded -> R.drawable.arrow_downward_default
    LibraryItemState.Failed -> R.drawable.priority_high_default
    LibraryItemState.Queued, is LibraryItemState.Downloading, is LibraryItemState.Partly -> null
}

/** A release button uses a ring with no square (musicindex ADR 0179 R-LIBRARY-7 item 5). */
@Composable
internal fun LibraryStateSymbol(state: LibraryItemState, modifier: Modifier, releaseButton: Boolean = false, tint: Color? = null) {
    val color = tint ?: when (uniffi.musicindex_ffi.libraryItemColorRole(state)) {
        uniffi.musicindex_ffi.ItemColorRole.SECONDARY -> MaterialTheme.colorScheme.onSurfaceVariant
        uniffi.musicindex_ffi.ItemColorRole.WARNING -> SuiteColors.warning(isSystemInDarkTheme())
        uniffi.musicindex_ffi.ItemColorRole.ACCENT -> MaterialTheme.colorScheme.primary
    }
    val drawable = libraryStateDrawable(state)
    if (drawable != null) Icon(painterResource(drawable), null, modifier = modifier, tint = color)
    else Canvas(modifier) {
        val stroke = if (state == LibraryItemState.Queued) size.minDimension * (80f / 960f) else 2.dp.toPx()
        val diameter = 20.dp.toPx() - stroke
        val start = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
        val ring = Size(diameter, diameter)
        when (state) {
            LibraryItemState.Queued -> {
                // Twelve equal dashes fill the circle with no short dash at its start.
                val step = (Math.PI * diameter / 12).toFloat()
                drawCircle(color, diameter / 2, style = Stroke(stroke,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(step * .6f, step * .4f))))
            }
            is LibraryItemState.Downloading -> {
                drawCircle(color.copy(alpha = .25f), diameter / 2, style = Stroke(stroke))
                drawArc(color, -90f, state.fraction.progress() * 360f, false, start, ring, style = Stroke(stroke))
                if (!releaseButton) {
                    val side = 6.dp.toPx()
                    drawRect(color, Offset((size.width - side) / 2, (size.height - side) / 2), Size(side, side))
                }
            }
            else -> drawCircle(color, diameter / 2, style = Stroke(stroke))
        }
    }
}

private fun Double.progress() = if (isFinite()) coerceIn(0.0, 1.0).toFloat() else 0f
