package org.rainbrook.rainbrook.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import uniffi.musicindex_ffi.playTimeText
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
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.MoodbarPart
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
    onSeek: (SeekRequest) -> Unit,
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
    look: SeekLook = SeekLook.PLAIN,
    touch: SeekTouch? = null,
    moodParts: List<MoodbarPart> = emptyList(),
) {
    val seekRow = state.seekRow
    val windowRow = state.windowRow
    val itemRange = transportSeekRange(source) == SeekRange.ITEM
    val hasWindow = transportHasWindow(source)
    val hasRange = itemRange || hasWindow
    val startSeconds = windowRow?.start ?: 0.0
    val endSeconds = windowRow?.latestPosition ?: duration ?: 0.0
    val start = startSeconds.toFloat()
    val end = endSeconds.toFloat()
    val playbackPosition = windowRow?.barPosition ?: (seekRow?.fraction ?: 0.0) * (duration ?: 0.0)
    val position = playbackPosition.toFloat()
    val seekable = hasRange && (seekRow != null || windowRow != null) && end > start && end.isFinite()
    var draft by remember(mediaId, seekable) { mutableStateOf<Float?>(null) }
    val interaction = touch ?: remember { SeekTouch() }
    val eligible = seekable && look != SeekLook.THIN
    SideEffect { interaction.update(mediaId, eligible) }
    val active = interaction.state.takeIf { eligible && interaction.matches(mediaId) }
    val preview = when (active) {
        is SeekGesture.State.Drag -> active.position
        is SeekGesture.State.Lens -> active.position
        else -> null
    }
    val noSeek = if (active == SeekGesture.State.NoSeek) stringResource(R.string.seek_no_seek) else null
    val slider = if (seekable) {
        remember(mediaId, start, end) { SliderState((draft ?: position).coerceIn(start, end), trackRange = start..end) }
    } else null

    if (onDraggingChange != null) {
        val notifyDragging by rememberUpdatedState(onDraggingChange)
        LaunchedEffect(slider) {
            snapshotFlow { slider?.isDragging == true }.collect { notifyDragging(it) }
        }
    }

    if (!hasRange || (seekRow == null && windowRow == null) || (slider == null && !keepsSlot)) {
        if (keepsSlot) Spacer(modifier.fillMaxWidth().height(seekSlotHeight()))
        return
    }
    val spoken = seekRow?.spokenValue ?: windowRow?.spokenBehindLive.orEmpty()
    val positionLabel = stringResource(R.string.position)
    Column(modifier.fillMaxWidth().heightIn(min = if (keepsSlot) seekSlotHeight() else 0.dp)) {
        if (slider != null) {
            val touchPosition = preview?.toFloat() ?: position.takeIf { active == SeekGesture.State.NoSeek }
            SideEffect { slider.value = (touchPosition ?: draft ?: position).coerceIn(start, end) }
            val semantics = Modifier.fillMaxWidth().height(48.dp).semantics {
                contentDescription = positionLabel
                if (spoken.isNotEmpty()) stateDescription = spoken
            }
            val changeValue: (Float) -> Unit = {
                draft = it
                slider.value = it
            }
            val finishChange: () -> Unit = {
                draft?.let { onSeek(SeekRequest(mediaId, it.toDouble())) }
                draft = null
            }
            key(if (look == SeekLook.THIN) mediaId else null) {
                if (look == SeekLook.THIN) {
                    Slider(
                        state = slider,
                        onValueChange = changeValue,
                        onValueChangeFinished = finishChange,
                        thumb = {
                            Box(Modifier.size(KNOB.width, 48.dp), Alignment.Center) {
                                Box(Modifier.size(KNOB).shadow(3.dp, CircleShape).background(colors.knob, CircleShape))
                            }
                        },
                        track = { SeekTrack(marks, colors) { (it.value - start) / (end - start) } },
                        modifier = semantics,
                    )
                } else {
                    SliderWithTallBar(
                        slider, semantics, look, colors, marks, mediaId,
                        startSeconds..endSeconds, playbackPosition,
                        itemRange && !hasWindow && duration != null && duration.isFinite() && duration > 0,
                        interaction, onSeek, changeValue, finishChange, moodParts,
                    )
                }
            }
        } else Spacer(Modifier.height(48.dp))
        if (seekRow != null) {
            val touchEnd = interaction.gesture.activeRange?.endInclusive ?: endSeconds
            val elapsed = preview?.let { playTimeText(it) } ?: seekRow.elapsed
            val remaining = preview?.let { "-" + playTimeText(touchEnd - it) } ?: seekRow.remaining
            if (songsButton != null || noSeek != null) SeekTimes(elapsed, remaining, textColor, songsButton, noSeek)
            else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(elapsed, color = textColor)
                Text(remaining, color = textColor)
            }
        } else windowRow?.behindLive?.let {
            if (noSeek != null) SeekTimes(it, null, textColor, null, noSeek)
            else Text(it, color = textColor)
        }
    }
}

internal enum class SeekLook { THIN, GRAY, PLAIN }

internal class SeekTouch {
    val gesture = SeekGesture()
    var state by mutableStateOf<SeekGesture.State>(SeekGesture.State.Idle)
        private set
    var blocksParent = false
    private var valid = false
    private var mediaId: String? = null

    val lens: SeekGesture.State.Lens? get() = state as? SeekGesture.State.Lens

    fun matches(id: String?) = valid && mediaId == id

    fun update(id: String?, eligible: Boolean) {
        if ((!matches(id) && valid) || !eligible) {
            if (state != SeekGesture.State.Idle) blocksParent = true
            gesture.cancel()
            publish()
        }
        mediaId = id
        valid = eligible
    }

    fun publish() {
        state = gesture.state
        if (gesture.holdsParent) blocksParent = true
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliderWithTallBar(
    slider: SliderState,
    modifier: Modifier,
    look: SeekLook,
    colors: SeekColors,
    marks: List<Double>,
    mediaId: String?,
    range: ClosedFloatingPointRange<Double>,
    playbackPosition: Double,
    lensPermitted: Boolean,
    touch: SeekTouch,
    onSeek: (SeekRequest) -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    moodParts: List<MoodbarPart>,
) {
    val barColors = if (look == SeekLook.GRAY) colors.copy(played = MaterialTheme.colorScheme.onSurfaceVariant) else colors
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val haptics by rememberUpdatedState(LocalHapticFeedback.current)
    val currentId by rememberUpdatedState(mediaId)
    val currentRange by rememberUpdatedState(range)
    val currentPlaybackPosition by rememberUpdatedState(playbackPosition)
    val currentLensPermitted by rememberUpdatedState(lensPermitted)
    val seek by rememberUpdatedState(onSeek)
    val frameColor = MaterialTheme.colorScheme.onSurface
    val opaque = rememberOpaqueSeekCursor()
    val reduceMotion = rememberReduceMotion()
    val lens = touch.lens?.takeIf { touch.matches(mediaId) }
    var lastLens by remember(mediaId) { mutableStateOf<SeekGesture.State.Lens?>(null) }
    if (lens != null) SideEffect { lastLens = lens }
    val opacity by animateFloatAsState(if (lens != null) 1f else 0f,
        if (reduceMotion) snap() else tween(180), label = "seek lens")
    val frame = lens ?: lastLens?.takeIf { opacity > 0f && !reduceMotion }
    var width by remember { mutableStateOf(0) }
    var anchorTop by remember { mutableStateOf(0) }
    val shownRange = touch.gesture.activeRange?.takeUnless { touch.state == SeekGesture.State.NoSeek } ?: range
    val parts = if (look == SeekLook.GRAY) moodParts else emptyList()
    val moodBand = rememberMoodBand(parts, shownRange.start, shownRange.endInclusive, width, barColors)

    DisposableEffect(touch) {
        onDispose { touch.update(null, false) }
    }

    Box(Modifier.fillMaxWidth().height(48.dp).onGloballyPositioned {
        width = it.size.width
        anchorTop = it.positionInWindow().y.roundToInt()
    }) {
        Slider(
            state = slider,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            thumb = { Box(Modifier.height(48.dp)) },
            track = { Spacer(Modifier.fillMaxWidth()) },
            modifier = modifier,
        )
        // This layer gets touch input. The slider keeps keyboard and accessibility input.
        Canvas(Modifier.fillMaxSize().pointerInput(touch, isRtl, density) {
            val gesture = touch.gesture
            fun x(px: Float) = ((if (isRtl) size.width - px else px) / density.density).toDouble()
            fun y(px: Float) = (px / density.density).toDouble()
            // The limits of the pull start 12 dp outside the visible bar (musicindex ADR 0176 R-SEEKZOOM-1 item 2).
            val touchHeight = BAR_HEIGHT.value + 24.0
            fun barY(px: Float) = y(px - size.height / 2f) + touchHeight / 2
            val touchSlop = y(viewConfiguration.touchSlop)
            awaitEachGesture {
                val down = awaitFirstDown()
                val touchedId = currentId
                if (!touch.matches(touchedId)) return@awaitEachGesture
                touch.blocksParent = false
                gesture.down(touchedId, x(down.position.x), barY(down.position.y),
                    y(size.width.toFloat()), touchHeight, currentRange, currentLensPermitted)
                touch.publish()
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!touch.matches(touchedId) || gesture.state == SeekGesture.State.Idle) {
                            change.consume()
                            if (!change.pressed) break
                            continue
                        }
                        if (change.isConsumed) break
                        if (change.position != change.previousPosition) {
                            val hadLens = touch.lens != null
                            gesture.move(x(change.position.x), barY(change.position.y), touchSlop, currentPlaybackPosition)
                            touch.publish()
                            if (!hadLens && touch.lens != null) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                        if (gesture.state == SeekGesture.State.Idle) break
                        if (touch.blocksParent) change.consume()
                        if (!change.pressed) {
                            gesture.release()?.let(seek)
                            break
                        }
                    }
                } finally {
                    gesture.cancel()
                    touch.publish()
                }
            }
        }) {
            val height = BAR_HEIGHT.toPx()
            val top = (size.height - height) / 2
            val position = when (val state = touch.state) {
                is SeekGesture.State.Lens -> state.position
                is SeekGesture.State.Drag -> state.position
                SeekGesture.State.NoSeek -> playbackPosition
                SeekGesture.State.Idle -> slider.value.toDouble()
            }
            val fraction = ((position - shownRange.start) / (shownRange.endInclusive - shownRange.start))
                .coerceIn(0.0, 1.0).toFloat()
            fun center(at: Float) = size.width * if (isRtl) 1 - at else at
            seekBand(barColors, top, height, 6.dp.toPx(), 0f, 1f, fraction, moodBand)
            lens?.let {
                val left = minOf(center(it.frameStart.toFloat()), center(it.frameEnd.toFloat()))
                val right = maxOf(center(it.frameStart.toFloat()), center(it.frameEnd.toFloat()))
                val frameTop = top - 3.dp.toPx()
                val frameSize = Size(right - left, height + 6.dp.toPx())
                drawRoundRect(frameColor, Offset(left, frameTop), frameSize, CornerRadius(7.dp.toPx()),
                    style = Stroke(2.dp.toPx()))
            }
            glassCursor(Offset(center(fraction), size.height / 2), 18.dp.toPx(), 40.dp.toPx(), 6.dp.toPx(), opaque)
            for (mark in marks) {
                drawRoundRect(barColors.played, Offset(center(mark.toFloat()) - 1.dp.toPx(), size.height - 8.dp.toPx()),
                    Size(2.dp.toPx(), 8.dp.toPx()), CornerRadius(1.dp.toPx()))
            }
        }
        if (frame != null && width > 0) {
            SeekLensPopup(frame, width, anchorTop, barColors, opaque, if (reduceMotion) 1f else opacity, parts)
        }
    }
}

/** The colors of the seek bar. The played part and the song marks have one color. */
internal data class SeekColors(val played: Color, val rest: Color, val knob: Color = Color.White)

/** The iPhone slider has no size in its code. These sizes come from a screenshot of it (ADR 0012 R-LOOK-5 item 10). */
private val KNOB = DpSize(37.dp, 24.dp)
private val TRACK = 6.dp

/** The visible height of the tall bar. */
private val BAR_HEIGHT = 28.dp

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
 * [noSeek] replaces the line of the times for the time of a touch.
 */
@Composable
private fun SeekTimes(
    elapsed: String, remaining: String?, textColor: Color, button: (@Composable () -> Unit)?, noSeek: String?,
) {
    Layout({
        val timeSemantics = if (noSeek != null) Modifier.clearAndSetSemantics {} else Modifier
        Box(timeSemantics) { Text(elapsed, color = textColor) }
        Box(timeSemantics) { if (remaining != null) Text(remaining, color = textColor) }
        Box { button?.invoke() }
        if (noSeek != null) {
            val fontSize = LocalTextStyle.current.fontSize
            Text(noSeek, color = textColor, autoSize = TextAutoSize.StepBased(minOf(8f, fontSize.value).sp, fontSize),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }, Modifier.fillMaxWidth()) { children, constraints ->
        val (first, last, middle) = children
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val start = first.measure(loose)
        val end = last.measure(loose)
        val times = maxOf(start.height, end.height)
        // The button stays at the center, so a new time does not move it.
        val room = constraints.maxWidth - 2 * maxOf(start.width, end.width)
        val between = middle.maxIntrinsicWidth(Constraints.Infinity) <= room
        val center = middle.measure(if (between) loose.copy(maxWidth = room) else loose)
        val notice = children.getOrNull(3)?.measure(loose.copy(maxHeight = times))
        layout(constraints.maxWidth, if (between) times else times + center.height) {
            if (notice != null) {
                notice.placeRelative((constraints.maxWidth - notice.width) / 2, (times - notice.height) / 2)
            } else {
                start.placeRelative(0, 0)
                end.placeRelative(constraints.maxWidth - end.width, 0)
            }
            if (notice == null || !between) center.placeRelative((constraints.maxWidth - center.width) / 2,
                if (between) (times - center.height) / 2 else times)
        }
    }
}
