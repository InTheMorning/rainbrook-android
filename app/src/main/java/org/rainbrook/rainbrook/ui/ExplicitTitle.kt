package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import org.rainbrook.rainbrook.R
import kotlin.math.ceil

@Composable
internal fun String.withExplicitLabel(isExplicit: Boolean): String =
    if (isExplicit) "$this, ${stringResource(R.string.explicit_content_mark)}" else this

/**
 * A title and the mark of an explicit item (musicindex ADR 0164 R-EXPLICIT-5). The mark follows the last line of the
 * title and has its own space, so a long title gets its ellipsis before the mark. TalkBack reads the word, not the
 * letter. A blocked row gives its gray as [markColor]. [titleText] draws the title with the given modifier and gives
 * the end of its last line in pixels.
 */
@Composable
internal fun ExplicitTitle(
    title: String,
    isExplicit: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    markColor: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    titleText: @Composable (Modifier, onLastLineEnd: (Float) -> Unit) -> Unit = { titleModifier, onLastLineEnd ->
        Text(title, titleModifier, style = style, color = color, maxLines = maxLines,
            fontWeight = fontWeight, textAlign = textAlign, overflow = TextOverflow.Ellipsis,
            onTextLayout = { onLastLineEnd(it.getLineRight(it.lineCount - 1)) })
    },
) {
    if (!isExplicit) {
        titleText(modifier) {}
        return
    }
    val label = title.withExplicitLabel(true)
    var lastLineEnd by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    Layout(
        content = {
            titleText(Modifier) { lastLineEnd = it }
            Text("E", Modifier.border(1.dp, markColor.takeOrElse { MaterialTheme.colorScheme.outline }, RoundedCornerShape(3.dp))
                .padding(horizontal = 3.dp), style = MaterialTheme.typography.labelSmall,
                color = markColor.takeOrElse { MaterialTheme.colorScheme.onSurface }, maxLines = 1)
        },
        modifier = modifier.clearAndSetSemantics { text = AnnotatedString(label) },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val mark = measurables[1].measure(loose)
        val space = 4.dp.roundToPx()
        val text = measurables[0].measure(loose.offset(horizontal = -(mark.width + space)))
        val markTop = (text[LastBaseline] - mark[LastBaseline]).coerceAtLeast(0)
        layout(constraints.constrainWidth(text.width + space + mark.width),
            constraints.constrainHeight(maxOf(text.height, markTop + mark.height))) {
            text.placeRelative(0, 0)
            mark.placeRelative(minOf(ceil(lastLineEnd).toInt(), text.width) + space, markTop)
        }
    }
}
