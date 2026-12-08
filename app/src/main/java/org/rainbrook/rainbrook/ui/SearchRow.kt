package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uniffi.musicindex_ffi.SearchListRow

@Composable
fun SearchRow(row: SearchListRow, onClick: () -> Unit) {
    val color = EntityColors.color(row.dot, isSystemInDarkTheme())
    val resources = LocalResources.current
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            TrackArtwork(row.imageUrl, 48.dp, MaterialTheme.shapes.small) {
                Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.surfaceVariant))
            }
        },
        supportingContent = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Canvas(Modifier.size(EntityColors.dotSize.dp)) {
                    if (row.hollow) {
                        val width = EntityColors.ringWidth.dp.toPx()
                        drawCircle(color, radius = (size.minDimension - width) / 2, style = Stroke(width))
                    } else drawCircle(color)
                }
                row.typeWord?.let { Text(it, maxLines = 1) }
                row.subtitle?.let {
                    Text((if (row.typeWord != null) "· " else "") + it,
                        color = if (row.subtitleIsFallback) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        trailingContent = row.durationSecs?.let { seconds -> {
            Text(PlayTimeText.text(seconds.toDouble()), style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.semantics { contentDescription = PlayTimeText.spoken(seconds.toDouble(), resources) })
        } },
    ) { Text(row.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
