package org.rainbrook.rainbrook.ui

import android.content.Context
import android.app.UiModeManager
import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager.LayoutParams
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.content.ContextCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import java.text.DecimalFormatSymbols
import kotlin.math.roundToInt
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.MoodbarPart
import uniffi.musicindex_ffi.moodbarStepsPerSecond

@Composable
internal fun rememberOpaqueSeekCursor(): Boolean {
    if (Build.VERSION.SDK_INT < 34) return false
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager }
    var opaque by remember(manager) { mutableStateOf(manager.contrast >= 0.5f) }
    DisposableEffect(manager, context) {
        val listener = UiModeManager.ContrastChangeListener { contrast -> opaque = contrast >= 0.5f }
        manager.addContrastChangeListener(ContextCompat.getMainExecutor(context), listener)
        opaque = manager.contrast >= 0.5f
        onDispose { manager.removeContrastChangeListener(listener) }
    }
    return opaque
}

internal class MoodBand(val played: ImageBitmap, val rest: ImageBitmap)

@Composable
internal fun rememberMoodBand(
    parts: List<MoodbarPart>, start: Double, end: Double, width: Int, colors: SeekColors,
): MoodBand? {
    val columns = remember(parts, start, end, width) {
        if (parts.isEmpty() || width <= 0) null
        else moodColumns(parts, moodbarStepsPerSecond(), start, end, width).takeUnless { it.all { argb -> argb == 0 } }
    } ?: return null
    return remember(columns, colors.played, colors.rest) {
        fun image(gap: Color, alpha: Float): ImageBitmap {
            val gapArgb = gap.toArgb()
            val alphaBits = (alpha * 255).roundToInt() shl 24
            val pixels = IntArray(width) { x ->
                val argb = columns[x]
                if (argb == 0) gapArgb else (argb and 0x00FFFFFF) or alphaBits
            }
            return Bitmap.createBitmap(pixels, width, 1, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
        MoodBand(image(colors.played, 1f), image(colors.rest, 0.42f))
    }
}

internal fun DrawScope.seekBand(
    colors: SeekColors, top: Float, height: Float, radius: Float,
    start: Float, end: Float, playedTo: Float, moodBand: MoodBand? = null,
) {
    val rtl = layoutDirection == LayoutDirection.Rtl
    val left = size.width * if (rtl) 1 - end else start
    val right = size.width * if (rtl) 1 - start else end
    if (right <= left) return
    val position = (size.width * if (rtl) 1 - playedTo else playedTo).coerceIn(left, right)
    val corner = CornerRadius(radius)
    if (moodBand == null) drawRoundRect(colors.rest, Offset(left, top), Size(right - left, height), corner)
    val outline = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(left, top, right, top + height, corner))
    }
    clipPath(outline) {
        val fillStart = if (rtl) position else left
        val fillEnd = if (rtl) right else position
        if (moodBand == null) {
            drawRect(colors.played, Offset(fillStart, top), Size(fillEnd - fillStart, height))
        } else {
            fun drawColumns(image: ImageBitmap, from: Float, to: Float) {
                if (to <= from) return
                clipRect(from, top, to, top + height) {
                    val bandWidth = size.width
                    withTransform({
                        translate(if (rtl) bandWidth else 0f, top)
                        scale(if (rtl) -1f else 1f, height, Offset.Zero)
                    }) {
                        drawImage(image, srcOffset = IntOffset.Zero, filterQuality = FilterQuality.None)
                    }
                }
            }
            drawColumns(moodBand.played, fillStart, fillEnd)
            drawColumns(moodBand.rest, if (rtl) left else position, if (rtl) position else right)
        }
    }
}

internal fun DrawScope.glassCursor(center: Offset, width: Float, height: Float, radius: Float, opaque: Boolean) {
    val origin = center - Offset(width / 2, height / 2)
    val shape = CornerRadius(radius)
    val bounds = Size(width, height)
    drawRoundRect(Color.Black.copy(alpha = 0.18f), origin + Offset(0f, 2.dp.toPx()), bounds, shape)
    drawRoundRect(Color.White.copy(alpha = if (opaque) 1f else 0.44f), origin, bounds, shape)
    drawRoundRect(Color.White.copy(alpha = 0.85f), origin, bounds, shape, style = Stroke(1.dp.toPx()))
    val inset = 1.dp.toPx()
    drawRoundRect(Color.Black.copy(alpha = 0.55f), origin + Offset(inset, inset),
        Size(width - 2 * inset, height - 2 * inset), CornerRadius(radius - inset), style = Stroke(inset))
    val lineTop = origin.y + 3.dp.toPx()
    val lineBottom = origin.y + height - 3.dp.toPx()
    drawLine(Color.White.copy(alpha = 0.8f), Offset(center.x, lineTop), Offset(center.x, lineBottom), 3.dp.toPx())
    drawLine(Color(0xFF222222), Offset(center.x, lineTop), Offset(center.x, lineBottom), 1.5.dp.toPx())
}

@Composable
internal fun SeekLensPopup(
    lens: SeekGesture.State.Lens,
    barWidth: Int,
    anchorTop: Int,
    colors: SeekColors,
    opaque: Boolean,
    opacity: Float,
    moodParts: List<MoodbarPart>,
) {
    val density = LocalDensity.current
    val horizontalInset = with(density) { 12.dp.roundToPx() }
    val gap = with(density) { (22 - 10 - 10).dp.roundToPx() }
    var anchorOffset by remember { mutableIntStateOf(0) }
    val provider = remember(horizontalInset, gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
                layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val x = (anchorBounds.left - horizontalInset)
                    .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                val space = (anchorBounds.top - gap).coerceIn(0, windowSize.height)
                val y = (space - popupContentSize.height).coerceAtLeast(0)
                anchorOffset = anchorBounds.left - x
                return IntOffset(x, y)
            }
        }
    }
    val flags = LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE
    val width = with(density) { (barWidth + 2 * horizontalInset).toDp() }
    val windowWidth = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val panel = MaterialTheme.colorScheme.surfaceContainer
    // The popup window cuts a shadow at its edge, and a shadow does not show in the dark theme.
    val edge = MaterialTheme.colorScheme.outline
    val text = MaterialTheme.colorScheme.onSurface
    val hint = MaterialTheme.colorScheme.onSurfaceVariant
    val locale = labelLocale()
    val decimal = DecimalFormatSymbols.getInstance(locale).decimalSeparator
    val change = stringResource(R.string.seek_lens_change, lens.changeValue(decimal))
    Popup(popupPositionProvider = provider, properties = PopupProperties(flags = flags)) {
        val height = with(density) { (anchorTop - gap).coerceAtLeast(0).toDp() }
        val pointerHeight = minOf(10.dp, height)
        Column(Modifier.width(minOf(width, windowWidth)).heightIn(max = height).clipToBounds().alpha(opacity)
            .clearAndSetSemantics { hideFromAccessibility() }) {
            Surface(Modifier.heightIn(max = height - pointerHeight),
                shape = RoundedCornerShape(16.dp), color = panel, border = BorderStroke(1.dp, edge)) {
                val header: @Composable (Float) -> Unit = { scale ->
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                        Text(lens.timeText(decimal), Modifier.align(Alignment.CenterVertically),
                            fontFamily = FontFamily.Monospace, fontSize = (28 * scale).sp, letterSpacing = 0.sp, color = text,
                            maxLines = 1)
                        Text(change, Modifier.align(Alignment.CenterVertically), fontSize = (13 * scale).sp, color = hint,
                            maxLines = 1)
                    }
                }
                SubcomposeLayout(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp)) {
                    val item = Constraints(maxWidth = it.maxWidth)
                    val marks = subcompose("marks") { LensMarks(lens, hint) }.single().measure(item)
                    val fullHeader = subcompose("time") { header(1f) }.single().measure(item)
                    val maxBand = 64.dp.roundToPx()
                    val minBand = 24.dp.roundToPx()
                    val cursorExtra = 12.dp.roundToPx()
                    val bandHeight = (it.maxHeight - marks.height - fullHeader.height - cursorExtra)
                        .coerceIn(minBand, maxBand)
                    val timeSpace = it.maxHeight - marks.height - bandHeight - cursorExtra
                    val time = if (timeSpace >= fullHeader.height) fullHeader else {
                        val scale = (timeSpace.toFloat() / fullHeader.height).coerceIn(0.5f, 1f)
                        subcompose("small time") { header(scale) }.single().measure(item)
                    }
                    val bar = subcompose("bar") {
                        SeekLensBand(lens, it.maxWidth, bandHeight, colors, opaque, moodParts)
                    }.single().measure(item.copy(minHeight = bandHeight + cursorExtra, maxHeight = bandHeight + cursorExtra))
                    val contentHeight = time.height + bar.height + marks.height
                    layout(it.maxWidth, contentHeight.coerceIn(it.minHeight, it.maxHeight)) {
                        time.placeRelative((it.maxWidth - time.width) / 2, 0)
                        bar.placeRelative(0, time.height)
                        marks.placeRelative(0, time.height + bar.height)
                    }
                }
            }
            Canvas(Modifier.fillMaxWidth().height(pointerHeight)) {
                val fraction = (lens.position / lens.duration).toFloat()
                val physical = if (layoutDirection == LayoutDirection.Rtl) 1 - fraction else fraction
                val half = minOf(10.dp.toPx(), size.width / 2)
                val x = (anchorOffset + physical * barWidth).coerceIn(0f, size.width)
                // The base stays on the straight part of the border, also when the tip points at an end of the bar.
                val corner = minOf(16.dp.toPx(), size.width / 2 - half)
                val base = x.coerceIn(corner + half, size.width - corner - half)
                val line = 1.dp.toPx()
                // The pointer covers the border of the panel, and its two sides continue that border.
                val pointer = Path().apply {
                    moveTo(base - half, -line)
                    lineTo(x, size.height - line)
                    lineTo(base + half, -line)
                }
                drawPath(pointer, panel)
                drawPath(pointer, edge, style = Stroke(line))
            }
        }
    }
}

@Composable
internal fun SeekLensBand(
    lens: SeekGesture.State.Lens, width: Int, bandHeight: Int, colors: SeekColors, opaque: Boolean,
    moodParts: List<MoodbarPart>, modifier: Modifier = Modifier,
) {
    val moodBand = rememberMoodBand(moodParts, lens.windowStart,
        lens.windowStart + SeekGesture.WINDOW_SECONDS, width, colors)
    Canvas(modifier.fillMaxWidth()) {
        val start = (-lens.windowStart / SeekGesture.WINDOW_SECONDS).coerceIn(0.0, 1.0)
        val end = ((lens.duration - lens.windowStart) / SeekGesture.WINDOW_SECONDS).coerceIn(0.0, 1.0)
        seekBand(colors, (size.height - bandHeight) / 2, bandHeight.toFloat(), 8.dp.toPx(),
            start.toFloat(), end.toFloat(), 0.5f, moodBand)
        glassCursor(center, 22.dp.toPx(), size.height, 7.dp.toPx(), opaque)
    }
}

@Composable
private fun LensMarks(lens: SeekGesture.State.Lens, color: Color) {
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val marks = lens.marks
        val labels = subcompose("labels") {
            marks.forEach {
                Text(it.text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = color, maxLines = 1)
            }
        }.map { it.measure(Constraints()) }
        val width = constraints.maxWidth
        val labelWidth = labels.maxOfOrNull { it.width } ?: 0
        val shown = if (width > 0) lens.shownMarks(labelWidth.toDouble() / width, 4.dp.toPx().toDouble() / width)
            else emptyList()
        val placements = shown.map { mark ->
            val label = labels[marks.indexOf(mark)]
            val left = (mark.fraction * width - label.width / 2.0).roundToInt()
            label to left
        }
        val ticks = subcompose("ticks") {
            Canvas(Modifier) {
                for ((label, left) in placements) {
                    val center = left + label.width / 2f
                    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - center else center
                    drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                }
            }
        }.single().measure(Constraints.fixed(width, 3.dp.roundToPx()))
        layout(width, ticks.height + (labels.maxOfOrNull { it.height } ?: 0)) {
            ticks.place(0, 0)
            for ((label, left) in placements) label.placeRelative(left, ticks.height)
        }
    }
}
