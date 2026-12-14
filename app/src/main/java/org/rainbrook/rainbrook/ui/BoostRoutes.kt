package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.ClipEntry
import android.content.ClipData
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.*

@Composable
private fun RouteBar(fraction: Double, fee: Boolean, modifier: Modifier, other: Boolean = false) {
    val dark = isSystemInDarkTheme()
    val color = SuiteColors.value(if (other) "text-muted" else "share", dark)
    val track = SuiteColors.value("share-track", dark)
    Canvas(modifier.height(8.dp)) {
        drawRect(track)
        clipRect(right = size.width * fraction.toFloat()) {
            if (!fee) drawRect(color)
            if (fee) {
                var x = -size.height
                while (x < size.width) {
                    drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), 2.dp.toPx())
                    x += 6.dp.toPx()
                }
            }
        }
    }
}

@Composable
fun BoostRoutes(preview: ManualBoostPreview, target: ManualBoostTarget, amount: Long) {
    if (preview.shares.isEmpty()) return
    val routes = boostRoutes(preview.shares)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.payments), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().semantics { contentDescription = routes.accessibilityName }) {
            for (segment in routes.segments) {
                if (segment.fraction > 0) RouteBar(1.0, segment.fee, Modifier.weight(segment.fraction.toFloat()), segment.isOther)
            }
        }
        Text(routes.namesLine, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        for (group in routes.groups) {
            Text(group.title, style = MaterialTheme.typography.titleSmall)
            if (group.rows.isEmpty()) Text(group.emptyText)
            for (row in group.rows) RouteRow(row)
        }
        Text(boostPaymentsFooter(target, amount))
    }
}

@Composable
private fun RouteRow(row: BoostRouteRow) {
    var expanded by remember(row) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 8.dp)) {
            Row {
                Text(row.name, Modifier.weight(1f))
                if (row.fee) Text(stringResource(R.string.fee))
            }
            Text(row.shortAddress, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace)
            RouteBar(row.fraction, row.fee, Modifier.fillMaxWidth())
            Row { Text(row.percentageText); Spacer(Modifier.weight(1f)); Text(row.satsText) }
        }
        if (expanded) {
            Text(row.fullAddress, fontFamily = FontFamily.Monospace)
            TextButton(onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("", row.fullAddress))) } }) { Text(stringResource(R.string.copy)) }
            if (row.fee) row.feeText?.let { Text(it) } else {
                Text(row.typeText)
                Text(row.sharesText)
            }
        }
    }
}
