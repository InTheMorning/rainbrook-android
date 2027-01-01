package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.push.PushCenter
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.RowPart
import uniffi.musicindex_ffi.MainControl
import uniffi.musicindex_ffi.RowDotColor

private val TARGET_SIZE = 48.dp
private val TEXT_END_INSET = 12.dp

@Composable
internal fun LiveSegmentRow(
    row: LiveTabRow,
    adding: Boolean,
    onPlay: () -> Unit,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
    push: PushCenter?,
    onNotifications: () -> Unit,
) {
    val showName = row.lines.firstNotNullOfOrNull { (it.parts.singleOrNull() as? RowPart.FeedName)?.text }
    val canPlay = row.canPlay
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 310.dp || LocalDensity.current.fontScale >= 1.5f
        // The play button is the one Play for TalkBack and the keyboard. This box only receives the tap on the row.
        if (canPlay) Box(Modifier.matchParentSize().clearAndSetSemantics {}
            .focusProperties { canFocus = false }.clickable(onClick = onPlay))
        Row(
            Modifier.fillMaxWidth().padding(start = CARD_INSET, top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrackArtwork(row.rowCover(), CoverUse.Page, size = 44.dp) {
                MarkPlaceholder(EntityColors.color(RowDotColor.FEED, isSystemInDarkTheme()))
            }
            Column(Modifier.weight(1f)) {
                ExplicitTitle(row.title, row.isExplicit, Modifier.padding(end = TEXT_END_INSET))
                row.lines.forEach { line ->
                    if (line.parts.singleOrNull() is RowPart.FeedName) {
                        RowTextLine(line, feedLink = { LiveFeedLink(it, onOpen, Modifier.padding(end = TEXT_END_INSET)) })
                    }
                }
                val status: @Composable () -> Unit = {
                    row.lines.forEach { line ->
                        if (line.parts.singleOrNull() !is RowPart.FeedName) RowTextLine(line)
                    }
                }
                val controls: @Composable () -> Unit = {
                    if (canPlay) LivePlayButton(row.title, onPlay)
                    if (push != null) {
                        LiveFeedBell(push, row.feedGuid, row.group, showName ?: row.title, onNotifications)
                    }
                    LiveAddControl(showName ?: row.title, row.added, adding, onAdd)
                }
                if (stacked) {
                    Box(Modifier.padding(end = TEXT_END_INSET)) { status() }
                    Row(Modifier.align(Alignment.End)) { controls() }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).padding(end = 4.dp)) { status() }
                        controls()
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveFeedLink(name: String, onOpen: () -> Unit, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val linkText = buildAnnotatedString {
        withLink(LinkAnnotation.Clickable(name) { onOpen() }) { append(name) }
    }
    Row(
        modifier.compactLinkTarget()
            .clickable(onClick = onOpen)
            .semantics { text = linkText }
            .widthIn(min = TARGET_SIZE)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name, Modifier.weight(1f, fill = false), color = color,
            style = MaterialTheme.typography.bodyMedium,
        )
        Icon(painterResource(R.drawable.chevron_right_default), null, Modifier.size(16.dp), tint = color)
    }
}

@Composable
internal fun LivePlayButton(title: String, onClick: () -> Unit, control: MainControl = MainControl.PLAY) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(TARGET_SIZE).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp).background(colors.primary, CircleShape), Alignment.Center) {
            Icon(
                painterResource(controlIcon(control)),
                stringResource(when (control) {
                    MainControl.PLAY -> R.string.play_named
                    MainControl.PAUSE -> R.string.pause_named
                    MainControl.STOP -> R.string.stop_named
                }, title),
                tint = colors.onPrimary,
            )
        }
    }
}

@Composable
private fun LiveAddControl(name: String, added: Boolean, adding: Boolean, onAdd: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val action = if (added || adding) {
        Modifier.pointerInput(Unit) { detectTapGestures(onTap = {}) }
    } else {
        Modifier.clickable(role = Role.Button, onClick = onAdd)
    }
    val label = stringResource(if (added) R.string.live_added_named else R.string.live_add_named, name)
    Box(Modifier.size(TARGET_SIZE).then(action).semantics {
        contentDescription = label
        if (adding && !added) {
            disabled()
            role = Role.Button
        }
    }, Alignment.Center) {
        Icon(
            painterResource(if (added) R.drawable.check_default else R.drawable.add_default),
            null, tint = if (added) colors.primary else colors.onSurfaceVariant,
        )
    }
}

/** The target extends above and below the space that the link uses in the column. */
private fun Modifier.compactLinkTarget() = layout { measurable, constraints ->
    val visibleHeight = measurable.minIntrinsicHeight(constraints.maxWidth)
    val targetHeight = maxOf(visibleHeight, TARGET_SIZE.roundToPx())
        .coerceIn(constraints.minHeight, constraints.maxHeight)
    val target = measurable.measure(constraints.copy(minHeight = targetHeight))
    val height = minOf(visibleHeight, target.height)
    layout(target.width, height) {
        target.placeRelative(0, (height - target.height) / 2)
    }
}
