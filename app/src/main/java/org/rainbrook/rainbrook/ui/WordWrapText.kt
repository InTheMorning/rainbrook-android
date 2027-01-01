package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints

/**
 * Puts whole words on each line. A line breaks only at a space. Only a word that is wider than the line gets an
 * ellipsis, and the last permitted line gets an ellipsis when more words follow.
 */
internal fun wordLines(text: String, width: Int, maxLines: Int, measure: (String) -> Int): List<String> {
    return wordLineRanges(text, width, maxLines) { measure(text.substring(it)) }.map { text.substring(it) }
}

private fun wordLineRanges(text: String, width: Int, maxLines: Int, measure: (IntRange) -> Int): List<IntRange> {
    val words = Regex("[^ ]+").findAll(text).map { it.range }.toList()
    val first = words.firstOrNull() ?: return emptyList()
    val lines = mutableListOf<IntRange>()
    var line = first
    for (word in words.drop(1)) {
        val joined = line.first..word.last
        if (measure(joined) <= width) {
            line = joined
            continue
        }
        if (lines.size == maxLines - 1) {
            lines += line.first..words.last().last
            return lines
        }
        lines += line
        line = word
    }
    lines += line
    return lines
}

@Composable
internal fun WordWrapText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    spoken: String = text,
    onLastLineEnd: (Float) -> Unit = {},
) {
    val words = remember(text) { text.split(' ').filter { it.isNotEmpty() }.joinToString(" ") }
    WordWrapText(AnnotatedString(words), modifier, style, color, maxLines, spoken, onLastLineEnd = onLastLineEnd)
}

@Composable
internal fun WordWrapText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    spoken: String = text.text,
    alignFirstLine: Boolean = false,
    onLastLineEnd: (Float) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.clearAndSetSemantics { this.text = AnnotatedString(spoken) }) {
        val width = constraints.maxWidth
        val lines = remember(text, width, maxLines, style, measurer) {
            if (width == Constraints.Infinity) listOf(text)
            else wordLineRanges(text.text, width, maxLines) {
                measurer.measure(text.subSequence(it.first, it.last + 1), style, softWrap = false).size.width
            }.map { text.subSequence(it.first, it.last + 1) }
        }
        Column {
            lines.forEachIndexed { index, line ->
                val alignment = if (index == 0 && alignFirstLine) Modifier.firstLineCenter() else Modifier
                Text(line, alignment, style = style, color = color, maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (index == lines.lastIndex) onLastLineEnd(it.size.width.toFloat()) })
            }
        }
    }
}

internal val FirstLineCenter = HorizontalAlignmentLine(::minOf)

private fun Modifier.firstLineCenter() = layout { measurable, constraints ->
    val line = measurable.measure(constraints)
    layout(line.width, line.height, mapOf(FirstLineCenter to line.height / 2)) { line.place(0, 0) }
}
