package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.ClipEntry
import android.content.ClipData
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.*

@Composable
private fun RouteBar(fraction: Double, fee: Boolean, modifier: Modifier) {
    val dark = isSystemInDarkTheme()
    val color = SuiteColors.value("share", dark)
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

// musicindex ADR 0082 R-ROUTES-1 item 6 and R-ROUTES-4 item 3 give the sizes of the summary bar.
private val routeBarHeight = 8.dp
private val routeBarGap = 2.dp
private val routeBarMinimum = 3.dp
private val routeBarStripe = 2.dp

/**
 * The widths of the segments of the summary bar (musicindex ADR 0082 R-ROUTES-1 item 6).
 * Each segment gets at least [minimum]. The rest of the width, without the gaps, is shared by fraction.
 * The Rainbrook iPhone bar uses the same rule (BoostSheetSections.swift, BoostRoutesBar).
 */
fun routeSegmentWidths(fractions: List<Double>, width: Float, gap: Float, minimum: Float): List<Float> {
    if (fractions.isEmpty()) return emptyList()
    val available = maxOf(0f, width - (fractions.size - 1) * gap)
    val least = minOf(minimum, available / fractions.size)
    val widths = MutableList(fractions.size) { 0f }
    val remaining = fractions.indices.toMutableList()
    var space = available
    while (remaining.isNotEmpty()) {
        val total = maxOf(remaining.sumOf { fractions[it] }, 0.000001)
        val small = remaining.filter { space * fractions[it] / total < least }
        if (small.isEmpty()) {
            for (index in remaining) widths[index] = (space * fractions[index] / total).toFloat()
            break
        }
        for (index in small) widths[index] = least
        space -= small.size * least
        remaining.removeAll(small)
    }
    return widths
}

private data class RouteSegment(val fraction: Double, val fee: Boolean, val isOther: Boolean)

@Composable
private fun RouteSummaryBar(segments: List<RouteSegment>, modifier: Modifier) {
    val dark = isSystemInDarkTheme()
    val share = SuiteColors.value("share", dark)
    val shareTrack = SuiteColors.value("share-track", dark)
    val muted = SuiteColors.value("text-muted", dark)
    Canvas(modifier.height(routeBarHeight).clip(CircleShape)) {
        val widths = routeSegmentWidths(segments.map { it.fraction }, size.width, routeBarGap.toPx(), routeBarMinimum.toPx())
        val stripe = routeBarStripe.toPx()
        var left = 0f
        segments.forEachIndexed { index, segment ->
            val right = left + widths[index]
            clipRect(left = left, right = right) {
                // musicindex ADR 0082 R-ROUTES-1 item 5: a fee segment has diagonal stripes of the share color
                // and the share track color, each one stripe wide. The share track color is translucent, so it
                // goes on the surface below the share stripes, as on musicindex.org.
                if (segment.fee) {
                    drawRect(shareTrack)
                    val step = stripe * 2 * sqrt(2f)
                    var x = left - size.height
                    while (x < right) {
                        drawLine(share, Offset(x, size.height), Offset(x + size.height, 0f), stripe)
                        x += step
                    }
                } else {
                    drawRect(if (segment.isOther) muted else share)
                }
            }
            left = right + routeBarGap.toPx()
        }
    }
}

@Composable
fun BoostRoutes(preview: ManualBoostPreview, target: ManualBoostTarget, amount: Long) {
    if (preview.shares.isEmpty()) return
    val tag = stringResource(R.string.language_tag)
    val routes = boostRoutes(preview.shares, tag)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.payments), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        RouteSummaryBar(routes.segments.filter { it.fraction > 0 }.map { RouteSegment(it.fraction, it.fee, it.isOther) },
            Modifier.fillMaxWidth().semantics { contentDescription = routes.accessibilityName })
        Text(routes.namesLine, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        for (group in routes.groups) {
            Text(group.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            if (group.rows.isEmpty()) Text(group.emptyText)
            for (row in group.rows) RouteRow(row)
        }
        Text(boostPaymentsFooter(target, amount, tag))
    }
}

@Composable
internal fun InformationRoutes(routes: PaymentRoutes, labels: InformationPayments) {
    RouteSummaryBar(routes.segments.filter { it.fraction > 0 }.map { RouteSegment(it.fraction, it.fee, it.isOther) },
        Modifier.fillMaxWidth().semantics { contentDescription = routes.accessibilityName })
    Text(routes.namesLine, Modifier.clearAndSetSemantics {}, color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium)
    for (group in routes.groups) {
        Text(group.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        if (group.rows.isEmpty()) Text(group.emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant)
        for (row in group.rows) {
            RouteRow(row, row.shortAddress, row.fullAddress, row.fraction, row.fee, labels.copyLabel,
                summary = {
                    Text(row.name, Modifier.weight(1f))
                    Text(row.feePercentageText ?: row.percentageText)
                },
                details = {
                    RouteFact(labels.typeLabel, row.typeText)
                    Text(row.sharesText)
                    row.customKey?.let { RouteFact(labels.customKeyLabel, it) }
                    row.customValue?.let { RouteFact(labels.customValueLabel, it) }
                })
        }
    }
    routes.feeNote?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
internal fun RouteRow(row: BoostRouteRow) {
    RouteRow(row, row.shortAddress, row.fullAddress, row.fraction, row.fee, stringResource(R.string.copy),
        summary = {
            Text(row.name, Modifier.weight(1f))
            if (row.fee) Text(stringResource(R.string.fee))
        },
        belowBar = { Row { Text(row.percentageText); Spacer(Modifier.weight(1f)); Text(row.satsText) } },
        details = {
            if (row.fee) row.feeText?.let { Text(it) } else {
                Text(row.typeText)
                Text(row.sharesText)
            }
            val destination = row.share.destination
            destination.customKey?.let { RouteFact(stringResource(R.string.route_custom_key), it) }
            destination.customValue?.let { RouteFact(stringResource(R.string.route_custom_value), it) }
        })
}

@Composable
private fun RouteRow(
    row: Any,
    shortAddress: String,
    fullAddress: String,
    fraction: Double,
    fee: Boolean,
    copyLabel: String,
    summary: @Composable RowScope.() -> Unit,
    belowBar: @Composable () -> Unit = {},
    details: @Composable () -> Unit,
) {
    var expanded by remember(row) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val toggleLabel = stringResource(if (expanded) R.string.route_hide_address else R.string.route_show_address)
    val stateLabel = stringResource(if (expanded) R.string.state_open else R.string.state_closed)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = toggleLabel) { expanded = !expanded }
            .semantics { stateDescription = stateLabel }.padding(vertical = 8.dp)) {
            Row(content = summary)
            Text(shortAddress, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace)
            RouteBar(fraction, fee, Modifier.fillMaxWidth())
            belowBar()
        }
        if (expanded) {
            Text(fullAddress, fontFamily = FontFamily.Monospace)
            TextButton(onClick = {
                scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("", fullAddress))) }
            }) { Text(copyLabel) }
            details()
        }
    }
}

@Composable
private fun RouteFact(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(value, Modifier.weight(2f))
    }
}
