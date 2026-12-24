package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.SeekRange
import uniffi.musicindex_ffi.TransportSource
import uniffi.musicindex_ffi.transportHasWindow
import uniffi.musicindex_ffi.transportSeekRange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerSeekRow(
    state: PlayerScreenView,
    source: TransportSource,
    duration: Double?,
    mediaId: String?,
    onSeek: (Double) -> Unit,
    modifier: Modifier = Modifier,
    showPlaceholder: Boolean = true,
    colors: SliderColors = SliderDefaults.colors(),
    textColor: Color = Color.Unspecified,
    onDraggingChange: ((Boolean) -> Unit)? = null,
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

    if (!hasRange || (slider == null && !showPlaceholder)) return
    val spoken = seekRow?.spokenValue ?: windowRow?.spokenBehindLive.orEmpty()
    val positionLabel = stringResource(R.string.position)
    Column(modifier.fillMaxWidth()) {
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
                colors = colors,
                track = { SliderDefaults.Track(sliderState = it, colors = colors, drawStopIndicator = null) },
                modifier = Modifier.fillMaxWidth().height(48.dp).semantics {
                    contentDescription = positionLabel
                    if (spoken.isNotEmpty()) stateDescription = spoken
                },
            )
        } else Spacer(Modifier.height(48.dp))
        if (seekRow != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(seekRow.elapsed, color = textColor)
                Text(seekRow.remaining, color = textColor)
            }
        } else Text(windowRow?.behindLive ?: " ", color = textColor)
    }
}
