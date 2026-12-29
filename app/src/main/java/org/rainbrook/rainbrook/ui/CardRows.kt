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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.rainbrook.rainbrook.R

/** The space between the edge of a card and the content of its rows. */
internal val CARD_INSET = 20.dp

/** The space between the edge of the screen and a card. */
private val CARD_MARGIN = 16.dp

/** The label of a field row and the value of a link or menu row get their own width, with these limits. */
private val FIELD_LABEL_WIDTH = 170.dp
private val ROW_VALUE_WIDTH = 150.dp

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
    supportingText: String? = null, chevron: Boolean = true, supportingColor: Color? = null) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)
    val secondary = if (enabled) colors.onSurfaceVariant else foreground
    CardActionRow(onClick, enabled = enabled) {
        Column(Modifier.weight(1f)) {
            Text(label, color = foreground)
            supportingText?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = supportingColor ?: secondary) }
        }
        value?.let { Text(it, Modifier.widthIn(max = ROW_VALUE_WIDTH), color = secondary, textAlign = TextAlign.End) }
        if (chevron) Icon(painterResource(R.drawable.chevron_right_default), null, tint = secondary)
    }
}

@Suppress("DEPRECATION")
@Composable
internal fun CardTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    unit: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    testTag: String? = null,
) {
    val stack = label != null && LocalDensity.current.fontScale >= 1.8f
    val alignment = if (stack || label == null) TextAlign.Start else TextAlign.End
    val colors = MaterialTheme.colorScheme
    val foreground = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)
    val secondary = if (enabled) colors.onSurfaceVariant else foreground
    val style = MaterialTheme.typography.bodyLarge
    Column {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier
                .then(if (testTag == null) Modifier else Modifier.testTag(testTag))
                .semantics {
                    (label ?: placeholder)?.let { contentDescription = it }
                    if (error != null) error(error)
                },
            enabled = enabled,
            singleLine = singleLine,
            textStyle = style.copy(color = foreground, textAlign = alignment),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            cursorBrush = SolidColor(colors.primary),
            decorationBox = { inner ->
                val field: @Composable () -> Unit = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f), propagateMinConstraints = true) {
                            if (value.isEmpty() && placeholder != null) {
                                Text(placeholder, Modifier.fillMaxWidth().clearAndSetSemantics {},
                                    color = secondary, style = style, textAlign = alignment)
                            }
                            inner()
                        }
                        if (unit != null) Text(unit, color = secondary, style = style)
                    }
                }
                if (stack) {
                    Column(Modifier.cardRowContent(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(label.orEmpty(), Modifier.clearAndSetSemantics {}, color = foreground, style = style)
                        field()
                    }
                } else {
                    Row(Modifier.cardRowContent(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (label != null) Text(label, Modifier.widthIn(max = FIELD_LABEL_WIDTH).clearAndSetSemantics {},
                            color = foreground, style = style)
                        Box(Modifier.weight(1f)) { field() }
                    }
                }
            },
        )
        if (error != null) {
            Text(error, Modifier.padding(start = CARD_INSET, end = CARD_INSET, bottom = 8.dp).politeLiveRegion(),
                color = colors.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun <T> CardMenuRow(
    title: String,
    value: T,
    choices: List<T>,
    choiceLabel: @Composable (T) -> String,
    help: String? = null,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val valueWidth = rememberTextMeasurer().measure(choiceLabel(value), LocalTextStyle.current, softWrap = false).size.width
    // A value that does not fit on one line goes below the help text, because it makes the text column too narrow.
    val stack = density.fontScale >= 1.8f || valueWidth > with(density) { ROW_VALUE_WIDTH.toPx() }
    val colors = MaterialTheme.colorScheme
    val foreground = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)
    val secondary = if (enabled) colors.onSurfaceVariant else foreground
    Box {
        Row(
            Modifier.clickable(enabled = enabled, role = Role.DropdownList) { expanded = true }.cardRowContent(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = foreground)
                if (help != null) Text(help, color = secondary, style = MaterialTheme.typography.bodyMedium)
                if (stack) Text(choiceLabel(value), Modifier.padding(top = 4.dp), color = secondary)
            }
            if (!stack) Text(choiceLabel(value), Modifier.widthIn(max = ROW_VALUE_WIDTH), color = secondary, textAlign = TextAlign.End)
            Icon(painterResource(R.drawable.unfold_more_default), null, tint = secondary)
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            choices.forEach { choice ->
                val isSelected = choice == value
                DropdownMenuItem(
                    text = { Text(choiceLabel(choice)) },
                    modifier = Modifier.semantics { selected = isSelected },
                    onClick = {
                        expanded = false
                        onSelect(choice)
                    },
                    trailingIcon = if (isSelected) {
                        { Icon(painterResource(R.drawable.check_default), null) }
                    } else null,
                )
            }
        }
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
internal fun CardHeader(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Box(modifier.fillMaxWidth().padding(horizontal = CARD_MARGIN)) {
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) {
            action?.invoke()
        }
        Text(text, Modifier.padding(start = CARD_INSET, end = if (action == null) CARD_INSET else 56.dp)
            .padding(vertical = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The help text below a card. */
@Composable
internal fun CardFooter(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, modifier.padding(horizontal = CARD_MARGIN + CARD_INSET, vertical = 8.dp), fontSize = 13.sp, lineHeight = 18.sp,
        color = color)
}
