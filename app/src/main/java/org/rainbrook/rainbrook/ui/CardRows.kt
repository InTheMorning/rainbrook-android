package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The space between the edge of a card and the content of its rows. */
internal val CARD_INSET = 20.dp

/** The space between the edge of the screen and a card. */
private val CARD_MARGIN = 16.dp

/** The corners of the iPhone card, measured on a screenshot of iOS (ADR 0012 R-LOOK-2 item 9). */
private val CARD_RADIUS = 26.dp

/**
 * One row of a card (ADR 0012 R-LOOK-2 item 9). A card has one lazy item for each row, so only the [first] row and the
 * [last] row have round corners. The separator starts at [separatorStart], and the last row has no separator.
 */
@Composable
internal fun CardRow(first: Boolean, last: Boolean, modifier: Modifier = Modifier, separatorStart: Dp = CARD_INSET,
    content: @Composable () -> Unit) {
    val top = if (first) CARD_RADIUS else 0.dp
    val bottom = if (last) CARD_RADIUS else 0.dp
    Column(modifier.padding(horizontal = CARD_MARGIN).fillMaxWidth()
        .clip(RoundedCornerShape(top, top, bottom, bottom))
        .background(MaterialTheme.colorScheme.surfaceContainer)) {
        content()
        if (!last) HorizontalDivider(Modifier.padding(start = separatorStart, end = CARD_INSET),
            color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** A card with one text. */
@Composable
internal fun CardText(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    CardRow(first = true, last = true, modifier = modifier) {
        Text(text, Modifier.padding(horizontal = CARD_INSET, vertical = 14.dp), color = color)
    }
}

/** The section name above a card. */
@Composable
internal fun CardHeader(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = CARD_MARGIN + CARD_INSET, vertical = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The help text below a card. */
@Composable
internal fun CardFooter(text: String) {
    Text(text, Modifier.padding(horizontal = CARD_MARGIN + CARD_INSET, vertical = 8.dp), fontSize = 13.sp, lineHeight = 18.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
