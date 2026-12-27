package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.SeekRange
import uniffi.musicindex_ffi.TransportSource
import uniffi.musicindex_ffi.transportHasWindow
import uniffi.musicindex_ffi.transportSeekRange

/** The height of the slider and of the line of the times below it. */
@Composable
internal fun seekSlotHeight(): Dp = 48.dp + textLineHeight(LocalTextStyle.current)

/** The height of one line. Android scales a large font less than a small one, and Compose keeps the line in proportion. */
@Composable
internal fun textLineHeight(style: TextStyle): Dp =
    with(LocalDensity.current) { style.fontSize.toDp() } * (style.lineHeight.value / style.fontSize.value)

/** With [keepsSlot], the row keeps its height when the source has no seek range (musicindex ADR 0165 R-VIDEO-4). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerSeekRow(
    state: PlayerScreenView,
    source: TransportSource,
    duration: Double?,
    mediaId: String?,
    onSeek: (Double) -> Unit,
    modifier: Modifier = Modifier,
    keepsSlot: Boolean = true,
    colors: SeekColors = SeekColors(
        played = MaterialTheme.colorScheme.primary,
        rest = SuiteColors.value("button-fill", isSystemInDarkTheme()),
    ),
    textColor: Color = Color.Unspecified,
    onDraggingChange: ((Boolean) -> Unit)? = null,
    marks: List<Double> = emptyList(),
    songsButton: (@Composable () -> Unit)? = null,
) {
    val seekRow = state.seekRow
    val windowRow = state.windowRow
    val hasRange = transportSeekRange(source) == SeekRange.ITEM || transportHasWindow(source)
    val start = windowRow?.start?.toFloat() ?: 0f
    val end = windowRow?.latestPosition?.toFloat() ?: duration?.toFloat() ?: 0f
    val position = windowRow?.barPosition?.toFloat() ?: ((seekRow?.fraction ?: 0.0) * (duration ?: 0.0)).toFloat()
    var draft by remember(mediaId) { mutableStateOf<Float?>(null) }
    val slider = if (hasRange && (seekRow != null || windowRow != null) && end > start) {
        remember(start, end) { SliderState((draft ?: position).coerceIn(start, end), trackRange = start..end) }
    } else null

    if (onDraggingChange != null) {
        val notifyDragging by rememberUpdatedState(onDraggingChange)
        LaunchedEffect(slider) {
            snapshotFlow { slider?.isDragging == true }.collect { notifyDragging(it) }
        }
    }

    if (!hasRange || (seekRow == null && windowRow == null) || (slider == null && !keepsSlot)) {
        if (keepsSlot) Spacer(modifier.height(seekSlotHeight()))
        return
    }
    val spoken = seekRow?.spokenValue ?: windowRow?.spokenBehindLive.orEmpty()
    val positionLabel = stringResource(R.string.position)
    Column(modifier.fillMaxWidth().heightIn(min = if (keepsSlot) seekSlotHeight() else 0.dp)) {
        if (slider != null) {
            SideEffect { slider.value = (draft ?: position).coerceIn(start, end) }
            Slider(
                state = slider,
                onValueChange = {
                    draft = it
                    slider.value = it
                },
                onValueChangeFinished = {
                    draft?.let { onSeek(it.toDouble()) }
                    draft = null
                },
                thumb = {
                    // The slider takes input only at the height of its parts, so the area of the knob is 48 dp high.
                    Box(Modifier.size(KNOB.width, 48.dp), Alignment.Center) {
                        Box(Modifier.size(KNOB).shadow(3.dp, CircleShape).background(colors.knob, CircleShape))
                    }
                },
                track = { SeekTrack(marks, colors) { (it.value - start) / (end - start) } },
                modifier = Modifier.fillMaxWidth().height(48.dp).semantics {
                    contentDescription = positionLabel
                    if (spoken.isNotEmpty()) stateDescription = spoken
                },
            )
        } else Spacer(Modifier.height(48.dp))
        if (seekRow != null && songsButton != null) {
            SeekTimes(seekRow.elapsed, seekRow.remaining, textColor, songsButton)
        } else if (seekRow != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(seekRow.elapsed, color = textColor)
                Text(seekRow.remaining, color = textColor)
            }
        } else windowRow?.behindLive?.let { Text(it, color = textColor) }
    }
}

/** The colors of the seek bar. The played part and the song marks have one color. */
internal data class SeekColors(val played: Color, val rest: Color, val knob: Color = Color.White)

/** The iPhone slider has no size in its code. These sizes come from a screenshot of it (ADR 0012 R-LOOK-5 item 10). */
private val KNOB = DpSize(37.dp, 24.dp)
private val TRACK = 6.dp

/**
 * The thin track, with one mark at the start of each song (Rainbrook ADR 0035 §The songs of an episode item 7).
 *
 * The slider makes this area narrower than itself by the width of the knob, and the center of the knob moves along the
 * full width of the area. Thus a fraction of the width is the center of the knob, and the track continues for half a
 * knob at each end. The marks are below the track, so the knob does not hide them. They have no semantics and no input.
 */
@Composable
private fun SeekTrack(marks: List<Double>, colors: SeekColors, played: () -> Float) {
    Canvas(Modifier.fillMaxWidth().height(TRACK)) {
        val rtl = layoutDirection == LayoutDirection.Rtl
        fun center(fraction: Float) = size.width * if (rtl) 1 - fraction else fraction
        val end = KNOB.width.toPx() / 2
        val round = CornerRadius(size.height / 2)
        val knob = center(played())
        drawRoundRect(colors.rest, Offset(-end, 0f), Size(size.width + 2 * end, size.height), round)
        val from = if (rtl) knob else -end
        drawRoundRect(colors.played, Offset(from, 0f),
            Size(if (rtl) size.width + end - knob else knob + end, size.height), round)
        val mark = Size(2.dp.toPx(), 10.dp.toPx())
        for (fraction in marks) {
            drawRoundRect(colors.played,
                Offset(center(fraction.toFloat()) - mark.width / 2, size.height / 2 + 13.dp.toPx() - mark.height / 2),
                mark, CornerRadius(mark.width / 2))
        }
    }
}

/**
 * The two times with [button] between them. The line keeps the height of the times, and the target of the button
 * goes above and below it. When a large text leaves no room, the button is below the times.
 */
@Composable
private fun SeekTimes(elapsed: String, remaining: String, textColor: Color, button: @Composable () -> Unit) {
    Layout({
        Text(elapsed, color = textColor)
        Text(remaining, color = textColor)
        Box { button() }
    }, Modifier.fillMaxWidth()) { (first, last, middle), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val start = first.measure(loose)
        val end = last.measure(loose)
        val times = maxOf(start.height, end.height)
        // The button stays at the center, so a new time does not move it.
        val room = constraints.maxWidth - 2 * maxOf(start.width, end.width)
        val between = middle.maxIntrinsicWidth(Constraints.Infinity) <= room
        val center = middle.measure(if (between) loose.copy(maxWidth = room) else loose)
        layout(constraints.maxWidth, if (between) times else times + center.height) {
            start.placeRelative(0, 0)
            end.placeRelative(constraints.maxWidth - end.width, 0)
            center.placeRelative((constraints.maxWidth - center.width) / 2,
                if (between) (times - center.height) / 2 else times)
        }
    }
}
