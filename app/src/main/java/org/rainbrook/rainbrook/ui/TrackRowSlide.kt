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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import uniffi.musicindex_ffi.TrackRowAction
import uniffi.musicindex_ffi.TrackRowActions
import uniffi.musicindex_ffi.TrackRowItem
import kotlin.math.roundToInt

private enum class SlidePosition { Closed, Leading, Trailing, FullLeading, FullTrailing }

@Composable
internal fun TrackRowSlide(
    actions: TrackRowActions?,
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
            SlideButtons(actions.leading, buttonWidth, Modifier.matchParentSize(),
                Arrangement.Start, state.settledValue == SlidePosition.Leading, ::runAction)
        } else if (offset < 0) {
            SlideButtons(actions.trailing.asReversed(), buttonWidth, Modifier.matchParentSize(),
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

@Composable
private fun SlideButtons(
    items: List<TrackRowItem>,
    width: Dp,
    modifier: Modifier,
    arrangement: Arrangement.Horizontal,
    open: Boolean,
    onAction: (TrackRowAction) -> Unit,
) {
    Row(modifier, horizontalArrangement = arrangement) {
        items.forEach { item ->
            val colors = MaterialTheme.colorScheme
            Box(Modifier.width(width).fillMaxHeight()
                .background(if (item.destructive) colors.error else colors.primary)
                .then(if (open) Modifier.clickable { onAction(item.action) } else Modifier.clearAndSetSemantics {}),
                contentAlignment = Alignment.Center) {
                Text(item.label, Modifier.padding(horizontal = 4.dp), textAlign = TextAlign.Center,
                    color = if (item.destructive) colors.onError else colors.onPrimary,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
