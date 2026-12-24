package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    val words = text.split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val lines = mutableListOf<String>()
    var line = ""
    for ((index, word) in words.withIndex()) {
        val joined = if (line.isEmpty()) word else "$line $word"
        if (line.isEmpty() || measure(joined) <= width) {
            line = joined
            continue
        }
        if (lines.size == maxLines - 1) {
            // The last permitted line holds the remaining words and shows the ellipsis.
            lines += (listOf(line) + words.drop(index)).joinToString(" ")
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
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.clearAndSetSemantics { this.text = AnnotatedString(spoken) }) {
        val width = constraints.maxWidth
        val lines = remember(text, width, maxLines, style) {
            if (width == Constraints.Infinity) listOf(text)
            else wordLines(text, width, maxLines) { measurer.measure(it, style, softWrap = false).size.width }
        }
        Column {
            lines.forEachIndexed { index, line ->
                Text(line, style = style, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (index == lines.lastIndex) onLastLineEnd(it.size.width.toFloat()) })
            }
        }
    }
}
