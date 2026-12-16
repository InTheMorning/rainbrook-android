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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

@Composable
fun <T> Tray(
    segments: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    accessibilityLabel: @Composable (T) -> String = label,
) {
    if (segments.isEmpty()) return
    val labels = segments.map { label(it) }
    val spoken = segments.map { accessibilityLabel(it) }
    val dark = isSystemInDarkTheme()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.bodyMedium
    val labelWidth = with(density) {
        labels.maxOf { measurer.measure(AnnotatedString(it), style.copy(fontWeight = FontWeight.SemiBold), maxLines = 1).size.width }.toDp()
    }
    val shape = RoundedCornerShape(SuiteShapes.segmentRadius)
    val highlight = SuiteColors.value("selected-highlight", dark)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = (maxWidth - SuiteShapes.trackSpace * 2) / segments.size
        val padding = if (available >= labelWidth + SuiteShapes.labelSpace * 2) SuiteShapes.labelSpace
            else SuiteShapes.minimumLabelSpace
        val width = maxOf(available, labelWidth + padding * 2)
        Row(Modifier.horizontalScroll(rememberScrollState())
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
                Box(Modifier.width(width).heightIn(min = 48.dp).clip(shape).then(fill)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(segment) })
                    .semantics {
                        contentDescription = spoken[index]
                        collectionItemInfo = CollectionItemInfo(0, 1, index, 1)
                    }.padding(horizontal = padding), contentAlignment = Alignment.Center) {
                    Text(labels[index], maxLines = 1, style = style,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
