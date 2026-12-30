package org.rainbrook.rainbrook.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.TrackRowActions
import uniffi.musicindex_ffi.TrackRowItem
import kotlin.math.roundToInt

private enum class SlidePosition { Closed, Leading, Trailing, FullLeading, FullTrailing }

@Composable
internal fun TrackRowSlide(
    actions: TrackRowActions?,
    privateItem: Boolean,
    onAction: (TrackRowAction) -> Unit,
    modifier: Modifier = Modifier,
    extraActions: List<CustomAccessibilityAction> = emptyList(),
    content: @Composable (Modifier) -> Unit,
) {
    if (actions == null || (actions.leading.isEmpty() && actions.trailing.isEmpty())) {
        Box(modifier) { content(Modifier) }
        return
    }

    val state = remember { AnchoredDraggableState(SlidePosition.Closed) }
    val currentActions by rememberUpdatedState(actions)
    val currentOnAction by rememberUpdatedState(onAction)
    val scope = rememberCoroutineScope()
    fun runAction(action: TrackRowAction) {
        scope.launch { state.animateTo(SlidePosition.Closed) }
        currentOnAction(action)
    }
    LaunchedEffect(state.settledValue) {
        val action = when (state.settledValue) {
            SlidePosition.FullLeading -> currentActions.leadingFull
            SlidePosition.FullTrailing -> currentActions.trailingFull
            else -> null
        }
        if (action != null) {
            state.snapTo(SlidePosition.Closed)
            currentOnAction(action)
        }
    }
    val accessibility = Modifier.semantics(mergeDescendants = true) {
        customActions = (actions.leading + actions.trailing).accessibilityActions(::runAction) + extraActions
    }
    BoxWithConstraints(modifier.fillMaxWidth().clipToBounds()) {
        val buttonWidth = minOf(112.dp, maxWidth / 3)
        val leadingWidth = buttonWidth * actions.leading.size
        val trailingWidth = buttonWidth * actions.trailing.size
        val rowWidth = constraints.maxWidth.toFloat()
        val anchors = with(LocalDensity.current) {
            DraggableAnchors {
                SlidePosition.Closed at 0f
                if (actions.leading.isNotEmpty()) SlidePosition.Leading at leadingWidth.toPx()
                if (actions.trailing.isNotEmpty()) SlidePosition.Trailing at -trailingWidth.toPx()
                if (actions.leadingFull != null) SlidePosition.FullLeading at rowWidth
                if (actions.trailingFull != null) SlidePosition.FullTrailing at -rowWidth
            }
        }
        val fling = remember(state, anchors) {
            object : FlingBehavior {
                override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                    val offset = state.requireOffset()
                    val fullLeading = anchors.positionOf(SlidePosition.FullLeading)
                    val fullTrailing = anchors.positionOf(SlidePosition.FullTrailing)
                    val target = when {
                        offset >= fullLeading * .75f -> fullLeading
                        offset <= fullTrailing * .75f -> fullTrailing
                        offset >= anchors.positionOf(SlidePosition.Leading) / 2 -> anchors.positionOf(SlidePosition.Leading)
                        offset <= anchors.positionOf(SlidePosition.Trailing) / 2 -> anchors.positionOf(SlidePosition.Trailing)
                        else -> 0f
                    }
                    animate(offset, target, animationSpec = tween(180)) { value, _ ->
                        scrollBy(value - state.requireOffset())
                    }
                    return 0f
                }
            }
        }
        SideEffect { state.updateAnchors(anchors) }

        val offset = state.offset.takeUnless { it.isNaN() } ?: 0f
        if (offset > 0) {
            SlideButtons(actions.leading, privateItem, buttonWidth, Modifier.matchParentSize(),
                Arrangement.Start, state.settledValue == SlidePosition.Leading, ::runAction)
        } else if (offset < 0) {
            SlideButtons(actions.trailing.asReversed(), privateItem, buttonWidth, Modifier.matchParentSize(),
                Arrangement.End, state.settledValue == SlidePosition.Trailing, ::runAction)
        }
        Box(Modifier.fillMaxWidth().offset { IntOffset((state.offset.takeUnless { it.isNaN() } ?: 0f).roundToInt(), 0) }
            .background(MaterialTheme.colorScheme.surface)
            .anchoredDraggable(state, Orientation.Horizontal, flingBehavior = fling)) {
            content(accessibility)
        }
    }
}

internal fun List<TrackRowItem>.accessibilityActions(onAction: (TrackRowAction) -> Unit) = map { item ->
    CustomAccessibilityAction(item.label) {
        onAction(item.action)
        true
    }
}

internal data class TrackActionGlyph(val drawable: Int?, val color: Color)

internal fun TrackRowAction.glyph(privateItem: Boolean = false): TrackActionGlyph = when (this) {
    TrackRowAction.PLAY_NEXT -> TrackActionGlyph(R.drawable.queue_first, Color(0xFFBF5AF2))
    TrackRowAction.ADD_TO_QUEUE -> TrackActionGlyph(R.drawable.queue_last, Color(0xFFC45F00))
    TrackRowAction.DOWNLOAD -> TrackActionGlyph(R.drawable.download_default, Color(0xFF0A84FF))
    TrackRowAction.ADD_TO_LIBRARY -> TrackActionGlyph(R.drawable.add_default, Color(0xFF248A3D))
    TrackRowAction.REMOVE_DOWNLOAD -> TrackActionGlyph(requireNotNull(Removal.DOWNLOAD.drawable()), Color(0xFF636366))
    TrackRowAction.REMOVE_FROM_LIBRARY -> TrackActionGlyph(
        (if (privateItem) Removal.PRIVATE_ITEM else Removal.LIBRARY).drawable(), Color(0xFF636366))
    TrackRowAction.REMOVE_FROM_PLAYLIST -> TrackActionGlyph(requireNotNull(Removal.PLAYLIST.drawable()), Color(0xFFFF453A))
    TrackRowAction.REMOVE_FROM_UP_NEXT -> TrackActionGlyph(requireNotNull(Removal.QUEUE.drawable()), Color(0xFFFF453A))
    TrackRowAction.ADD_TO_PLAYLIST -> TrackActionGlyph(R.drawable.playlist_add_default, Color(0xFF0A84FF))
    TrackRowAction.INFORMATION -> TrackActionGlyph(R.drawable.info_default, Color(0xFF636366))
    TrackRowAction.REPORT -> TrackActionGlyph(R.drawable.feedback_default, Color(0xFF636366))
    TrackRowAction.MARK_HEARD -> TrackActionGlyph(R.drawable.hearing_default, Color(0xFF636366))
    TrackRowAction.COPY_RSS_URL -> TrackActionGlyph(R.drawable.content_copy_default, Color(0xFF636366))
}

@Composable
internal fun SlideButtons(
    items: List<TrackRowItem>,
    privateItem: Boolean,
    width: Dp,
    modifier: Modifier,
    arrangement: Arrangement.Horizontal,
    open: Boolean,
    onAction: (TrackRowAction) -> Unit,
) {
    Row(modifier, horizontalArrangement = arrangement) {
        items.forEach { item ->
            val glyph = item.action.glyph(privateItem)
            Box(Modifier.width(width).fillMaxHeight()
                .background(glyph.color)
                .then(if (open) Modifier.clickable { onAction(item.action) } else Modifier.clearAndSetSemantics {}),
                contentAlignment = Alignment.Center) {
                if (glyph.drawable == null) {
                    Text(item.label, Modifier.padding(horizontal = 6.dp, vertical = 4.dp), color = Color.White,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = TextUnit.Unspecified),
                        autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 14.sp))
                } else {
                    Icon(painterResource(glyph.drawable), item.label, Modifier.size(24.dp), tint = Color.White)
                }
            }
        }
    }
}
