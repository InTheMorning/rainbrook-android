package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** The width of the edge fade of a row that scrolls (musicindex ADR 0149 R-PODSEARCH-1 item 8). */
private val FADE_WIDTH = 32.dp

/**
 * The segmented tray of musicindex ADR 0051 R-SEG-1 and R-SELECT-1. The segments have equal widths when each label
 * fits. A row that does not fit scrolls sideways and moves the selected segment into view, out of the edge fades. With
 * [fitLabels], that row gives each segment the width of its own label (musicindex ADR 0149 R-PODSEARCH-1 item 7). An edge with a segment out of view
 * shows a fade from the tray fill to transparent (item 8). The fill is opaque over the page background, so the fade
 * covers the segment text.
 */
@Composable
fun <T> Tray(
    segments: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    accessibilityLabel: @Composable (T) -> String = label,
    fitLabels: Boolean = false,
    shrinkLabels: Boolean = false,
) {
    if (segments.isEmpty()) return
    val labels = segments.map { label(it) }
    val spoken = segments.map { accessibilityLabel(it) }
    val dark = isSystemInDarkTheme()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.bodyMedium
    val labelWidths = with(density) {
        labels.map { measurer.measure(AnnotatedString(it), style.copy(fontWeight = FontWeight.SemiBold), maxLines = 1).size.width.toDp() }
    }
    val labelWidth = labelWidths.max()
    val scroll = rememberScrollState()
    val shape = RoundedCornerShape(SuiteShapes.segmentRadius)
    val highlight = SuiteColors.value("selected-highlight", dark)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = (maxWidth - SuiteShapes.trackSpace * 2) / segments.size
        val padding = if (available >= labelWidth + SuiteShapes.labelSpace * 2) SuiteShapes.labelSpace
            else SuiteShapes.minimumLabelSpace
        val equalFits = available >= labelWidth + SuiteShapes.minimumLabelSpace * 2
        val innerWidth = maxWidth - SuiteShapes.trackSpace * 2 - with(density) { segments.size.toDp() }
        val minSpace = SuiteShapes.minimumLabelSpace
        var textStyle = style
        var measuredWidths = labelWidths
        var compact = shrinkLabels && !equalFits
        if (compact) {
            fun fits(widths: List<androidx.compose.ui.unit.Dp>) =
                widths.fold(0.dp) { sum, width -> sum + width + minSpace * 2 } <= innerWidth
            if (!fits(measuredWidths)) {
                val originalPx = with(density) { style.fontSize.toPx() }
                val minimumPx = with(Density(density.density, 1f)) { style.fontSize.toPx() }
                fun measureAt(px: Float): Pair<androidx.compose.ui.text.TextStyle, List<androidx.compose.ui.unit.Dp>> {
                    val size = with(density) { px.toSp() }
                    val lineHeight = if (style.lineHeight.isSp) {
                        with(density) { (style.lineHeight.toPx() * px / originalPx).toSp() }
                    } else style.lineHeight
                    val candidate = style.copy(fontSize = size, lineHeight = lineHeight)
                    val widths = with(density) {
                        labels.map { measurer.measure(AnnotatedString(it), candidate.copy(fontWeight = FontWeight.SemiBold), maxLines = 1).size.width.toDp() }
                    }
                    return candidate to widths
                }
                var low = minimumPx.coerceAtMost(originalPx)
                var high = originalPx
                repeat(18) {
                    val middle = (low + high) / 2
                    if (fits(measureAt(middle).second)) low = middle else high = middle
                }
                val result = measureAt(low)
                textStyle = result.first
                measuredWidths = result.second
            }
            compact = fits(measuredWidths)
        }
        val useLabelWidths = (fitLabels || shrinkLabels && !compact) && !equalFits
        val widths = when {
            compact -> {
                val remaining = (innerWidth - measuredWidths.fold(0.dp) { a, b -> a + b }) / segments.size
                measuredWidths.map { it + remaining }
            }
            useLabelWidths -> measuredWidths.map { it + SuiteShapes.labelSpace * 2 }
            else -> List(segments.size) { maxOf(available, labelWidth + padding * 2) }
        }
        val selectedIndex = segments.indexOf(selected)
        LaunchedEffect(selectedIndex, widths) {
            if (selectedIndex < 0) return@LaunchedEffect
            with(density) {
                val start = (SuiteShapes.trackSpace + widths.take(selectedIndex).fold(0.dp) { a, b -> a + b }).roundToPx()
                val end = start + widths[selectedIndex].roundToPx() + SuiteShapes.trackSpace.roundToPx()
                val viewport = scroll.viewportSize
                // The fade of an edge must not cover the selected segment. The scroll stops at the two ends of the row.
                val fade = FADE_WIDTH.roundToPx()
                when {
                    start - fade < scroll.value -> scroll.animateScrollTo(start - fade)
                    end + fade > scroll.value + viewport -> scroll.animateScrollTo(end + fade - viewport)
                }
            }
        }
        val fadeFill = SuiteColors.value("fill-soft", dark).compositeOver(MaterialTheme.colorScheme.background)
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Box {
            Row((if (shrinkLabels) Modifier.fillMaxWidth() else Modifier).horizontalScroll(scroll)
                .clip(RoundedCornerShape(SuiteShapes.trackRadius))
                .background(SuiteColors.value("fill-soft", dark))
                .padding(SuiteShapes.trackSpace)
                .selectableGroup().semantics { collectionInfo = CollectionInfo(1, segments.size) }) {
                segments.forEachIndexed { index, segment ->
                    val active = selected == segment
                    val fill = if (active) Modifier
                        .background(Brush.verticalGradient(listOf(
                            SuiteColors.value("selected-top", dark), SuiteColors.value("selected-bottom", dark))), shape)
                        .drawWithContent {
                            drawContent()
                            val inset = SuiteShapes.segmentRadius.toPx()
                            drawLine(highlight, Offset(inset, .5.dp.toPx()), Offset(size.width - inset, .5.dp.toPx()), 1.dp.toPx())
                        }
                        .border(1.dp, SuiteColors.value("selected-edge", dark), shape)
                        else Modifier
                    Box(Modifier.width(widths[index]).heightIn(min = 48.dp).clip(shape).then(fill)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(segment) })
                        .semantics {
                            contentDescription = spoken[index]
                            collectionItemInfo = CollectionItemInfo(0, 1, index, 1)
                        }.padding(horizontal = if (compact) minSpace else if (useLabelWidths) SuiteShapes.labelSpace else padding), contentAlignment = Alignment.Center) {
                        // The segment reads only its spoken label, so the text of the label is not merged a second time.
                        // The tag and the text layout stay for the test of a cut label.
                        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                        Text(labels[index], Modifier.clearAndSetSemantics {
                            testTag = "tray-label:${labels[index]}"
                            getTextLayoutResult { results -> layout?.let { results += it } != null }
                        }, maxLines = 1, style = textStyle, onTextLayout = { layout = it },
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (scroll.canScrollBackward) EdgeFade(fadeFill, start = true, rtl, Modifier.matchParentSize())
            if (scroll.canScrollForward) EdgeFade(fadeFill, start = false, rtl, Modifier.matchParentSize())
        }
    }
}

/** A fade of [FADE_WIDTH] at the start or the end edge of the tray. It takes no touch. */
@Composable
private fun EdgeFade(fill: Color, start: Boolean, rtl: Boolean, modifier: Modifier) {
    val atLeft = start != rtl
    Box(modifier.testTag(if (start) "tray-fade-start" else "tray-fade-end"), contentAlignment = if (atLeft) Alignment.CenterStart else Alignment.CenterEnd) {
        val colors = if (atLeft) listOf(fill, Color.Transparent) else listOf(Color.Transparent, fill)
        Box(Modifier.width(FADE_WIDTH).fillMaxHeight().background(Brush.horizontalGradient(colors)))
    }
}
