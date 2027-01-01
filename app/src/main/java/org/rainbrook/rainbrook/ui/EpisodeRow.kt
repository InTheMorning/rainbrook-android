package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.library.LibraryItem
import uniffi.musicindex_ffi.LinkState
import uniffi.musicindex_ffi.PlayBlock
import uniffi.musicindex_ffi.RowLine
import uniffi.musicindex_ffi.RowListeningLook

internal val EPISODE_COVER_SIZE = 54.dp

@Composable
internal fun EpisodeRow(
    title: String,
    isExplicit: Boolean,
    lines: List<RowLine>,
    listening: RowListeningLook,
    cover: Cover?,
    placeholder: Color,
    item: LibraryItem.Track?,
    modifier: Modifier = Modifier,
    playing: Boolean = false,
    privateMark: String? = null,
    linkState: LinkState? = null,
    inLibraryList: Boolean = false,
    waitReason: String? = trackWaitReason(item),
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    loading: Boolean = false,
    isNew: Boolean = false,
    playBlock: PlayBlock? = null,
    stateIcon: @Composable () -> Unit = { TrackStateIcon(item, waitReason, episode = true, hideSaved = inLibraryList) },
    more: @Composable () -> Unit,
    onClick: (() -> Unit)?,
) {
    val selecting = LocalSelecting.current
    val click = trackClick(playBlock) { onClick?.invoke() }
    val colors = MaterialTheme.colorScheme
    val muted = playBlock?.let { blockedTrackColor() }
    val shownTitle = muted ?: when {
        playing -> colors.primary
        listening.played -> colors.onSurfaceVariant
        else -> titleColor
    }
    Column {
        Row(
            modifier.testTag("episode-row").newTrackLabel(isNew, title, isExplicit, lines, playing, privateMark)
                .fillMaxWidth()
                .then(if (selecting) Modifier else Modifier.clickable(enabled = onClick != null || playBlock != null, onClick = click))
                .blockedTrackSemantics(playBlock)
                .padding(start = 16.dp, end = if (selecting) 16.dp else 0.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.clearNewTrackText(isNew).size(EPISODE_COVER_SIZE).clip(artShape(EPISODE_COVER_SIZE))
                    .testTag("episode-cover"),
                contentAlignment = Alignment.Center,
            ) {
                TrackArtwork(cover, CoverUse.Page, size = EPISODE_COVER_SIZE) { MarkPlaceholder(placeholder) }
                if (playing) ArtworkBars(stringResource(R.string.now_playing), size = EPISODE_COVER_SIZE)
                listening.progress?.let { progress ->
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp)
                        .background(Color.Black.copy(alpha = .7f)).testTag("episode-progress")) {
                        Box(Modifier.fillMaxWidth(progress.toFloat()).fillMaxHeight().background(colors.primary))
                    }
                }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp).clearNewTrackText(isNew)) {
                ExplicitTitle(title, isExplicit, style = MaterialTheme.typography.bodyLarge, color = shownTitle,
                    maxLines = if (wrapsRowText()) Int.MAX_VALUE else 2)
                privateMark?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted ?: colors.onSurfaceVariant) }
                if (loading) CircularProgressIndicator(Modifier.size(16.dp).loadingLabel(), strokeWidth = 2.dp)
                else lines.forEach {
                    RowTextLine(it, style = MaterialTheme.typography.bodySmall, linkState = linkState,
                        partColor = muted, episode = true)
                }
                TrackWaitReasonText(waitReason)
            }
            if (!selecting) {
                stateIcon()
                more()
            }
            if (isNew) NewTrackDot(Modifier.padding(end = 16.dp))
        }
        RowFailureText(item, 82.dp)
    }
}
