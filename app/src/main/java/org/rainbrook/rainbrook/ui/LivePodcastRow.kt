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
import androidx.compose.foundation.layout.sizeIn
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.push.PushCenter
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.LiveTabSection
import uniffi.musicindex_ffi.RowDotColor

private val TARGET_SIZE = 48.dp
private val TEXT_END_INSET = 12.dp

/** The part of the show link that covers the box of the title, so that the target of 48 dp keeps the row compact. */
private val LINK_OVERLAP = 8.dp

@Composable
internal fun LivePodcastRow(
    row: LiveTabRow,
    adding: Boolean,
    onPlay: () -> Unit,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
    push: PushCenter?,
    onNotifications: () -> Unit,
    onBellOn: (String, suspend () -> Unit) -> Unit,
) {
    val showName = row.feedTitle ?: row.title
    val canPlay = row.section == LiveTabSection.LIVE_NOW && row.canPlay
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
                PodcastShowLink(showName, onOpen, Modifier.padding(end = TEXT_END_INSET)
                    .raisedBy(if (stacked) 0.dp else LINK_OVERLAP))
                val status: @Composable () -> Unit = {
                    if (row.section == LiveTabSection.STARTING_SOON) {
                        row.scheduledStart?.let { UpcomingStart(it) }
                    } else if (row.showsLiveDot) {
                        LiveNowLabel()
                    }
                }
                val controls: @Composable () -> Unit = {
                    if (canPlay) PodcastPlayButton(row.title, onPlay)
                    if (push != null) {
                        LiveFeedBell(push, row.feedGuid, row.group, showName, onNotifications, onBellOn)
                    }
                    PodcastAddControl(showName, row.added, adding, onAdd)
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
private fun PodcastShowLink(name: String, onOpen: () -> Unit, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Row(
        modifier.clickable(role = Role.Button, onClick = onOpen)
            .sizeIn(minWidth = TARGET_SIZE, minHeight = TARGET_SIZE),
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
private fun PodcastPlayButton(title: String, onPlay: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(TARGET_SIZE).clickable(role = Role.Button, onClick = onPlay),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp).background(colors.primary, CircleShape), Alignment.Center) {
            Icon(
                painterResource(R.drawable.play_arrow_fill1), stringResource(R.string.play_named, title),
                tint = colors.onPrimary,
            )
        }
    }
}

@Composable
private fun PodcastAddControl(name: String, added: Boolean, adding: Boolean, onAdd: () -> Unit) {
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

private fun Modifier.raisedBy(distance: Dp) = layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    val up = distance.roundToPx()
    layout(content.width, content.height - up) { content.place(0, -up) }
}
