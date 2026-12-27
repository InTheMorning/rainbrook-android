package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.rainbrook.rainbrook.R

/** The space between the edge of a card and the content of its rows. */
internal val CARD_INSET = 20.dp

/** The space between the edge of the screen and a card. */
private val CARD_MARGIN = 16.dp

/** The corner radius of a card, from the grouped list of iOS. */
private val CARD_RADIUS = 26.dp

/**
 * Only the top corners of the [first] row and the bottom corners of the [last] row are round.
 * The separator starts at [separatorStart].
 * The last row has no separator.
 */
@Composable
internal fun CardRow(modifier: Modifier = Modifier, first: Boolean = true, last: Boolean = true, separatorStart: Dp = CARD_INSET,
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

internal fun Modifier.cardRowContent(verticalPadding: Dp = 8.dp) =
    fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = CARD_INSET, vertical = verticalPadding)

@Composable
internal fun CardActionRow(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit) {
    Row(modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick).cardRowContent(),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        content = content)
}

@Composable
internal fun CardLinkRow(label: String, onClick: () -> Unit, enabled: Boolean = true, value: String? = null,
    supportingText: String? = null, chevron: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)
    val secondary = if (enabled) colors.onSurfaceVariant else foreground
    CardActionRow(onClick, enabled = enabled) {
        Column(Modifier.weight(1f)) {
            Text(label, color = foreground)
            supportingText?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = secondary) }
        }
        value?.let { Text(it, Modifier.weight(1f), color = secondary, textAlign = TextAlign.End) }
        if (chevron) Icon(painterResource(R.drawable.chevron_right_default), null, tint = secondary)
    }
}

/** A card with one text. */
@Composable
internal fun CardText(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    textModifier: Modifier = Modifier) {
    CardRow(modifier = modifier) {
        Box(Modifier.cardRowContent(verticalPadding = 14.dp), contentAlignment = Alignment.CenterStart) {
            Text(text, textModifier, color = color)
        }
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
internal fun CardFooter(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = CARD_MARGIN + CARD_INSET, vertical = 8.dp), fontSize = 13.sp, lineHeight = 18.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
