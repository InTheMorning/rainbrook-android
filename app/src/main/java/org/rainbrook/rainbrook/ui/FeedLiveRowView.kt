package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.page.PageDates
import org.rainbrook.rainbrook.player.firstSource
import org.rainbrook.rainbrook.player.playableCandidates
import uniffi.musicindex_ffi.FeedLiveRow
import uniffi.musicindex_ffi.FeedPageHeader
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.LiveTabSection
import uniffi.musicindex_ffi.MainControl
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.StationKind
import uniffi.musicindex_ffi.StationRow
import uniffi.musicindex_ffi.StationRowState
import uniffi.musicindex_ffi.StationState
import uniffi.musicindex_ffi.stationLiveNowText
import uniffi.musicindex_ffi.stationNextText

internal fun playsLiveItem(
    feedGuid: String,
    row: FeedLiveRow,
    playbackIsPlaying: Boolean,
    mediaId: String?,
    liveFeedGuid: String?,
    station: StationRow?,
    playingCandidates: List<MediaCandidate>,
): Boolean {
    if (!playbackIsPlaying || mediaId == null) return false
    if (mediaId.startsWith("live:")) return mediaId == "live:${row.liveItemGuid}" && liveFeedGuid == feedGuid
    val kind = station?.kind as? StationKind.Feed ?: return false
    if (station.id != mediaId || kind.feedGuid != feedGuid) return false
    val rowCandidates = row.stream?.let { playableCandidates(it.candidates) }.orEmpty()
    return (rowCandidates.isNotEmpty() && playingCandidates == rowCandidates) ||
        (station.liveItemGuid == row.liveItemGuid && playingCandidates == playableCandidates(station.candidates))
}

internal fun FeedLiveRow.playableLiveTabRow(
    feedGuid: String,
    group: MediumGroup,
    header: FeedPageHeader,
): LiveTabRow? {
    if (state != StationRowState.LiveNow) return null
    val stream = stream ?: return null
    val streamUrl = firstSource(playableCandidates(stream.candidates)) ?: return null
    return LiveTabRow(
        isExplicit = header.isExplicit, group = group, status = (stream.state as? StationState.Ready)?.status.orEmpty(),
        added = false, id = liveItemGuid, section = LiveTabSection.LIVE_NOW, feedGuid = feedGuid, title = title,
        feedTitle = header.title, imageUrl = header.imageUrl, scheduledStart = null, scheduledEnd = null,
        streamUrl = streamUrl, candidates = stream.candidates, versions = stream.versions, liveValues = stream.liveValues,
        showsLiveDot = true, canPlay = true,
    )
}

@Composable
internal fun FeedLiveRowView(
    row: FeedLiveRow,
    feedGuid: String,
    group: MediumGroup,
    header: FeedPageHeader,
    playingControl: MainControl?,
    onPlay: (LiveTabRow) -> Unit,
    onMainAction: () -> Unit,
) {
    val state = row.state
    if (state != StationRowState.LiveNow && state !is StationRowState.Next) return
    val colors = MaterialTheme.colorScheme
    val muted = SuiteColors.value("text-muted", isSystemInDarkTheme())
    val labelStyle = MaterialTheme.typography.bodySmall
    val language = stringResource(R.string.language_tag)
    val item = remember(row, feedGuid, group, header) { row.playableLiveTabRow(feedGuid, group, header) }
    CardRow(Modifier.padding(top = 24.dp)) {
        Row(
            Modifier.cardRowContent(verticalPadding = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                when {
                    // The accent for small text on a card. The usual accent has a contrast of less than 4.5 to 1 there.
                    playingControl != null -> Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.equalizer_default), null, Modifier.size(14.dp), tint = colors.onPrimaryContainer)
                        Text(stringResource(R.string.station_playing), style = labelStyle, color = colors.onPrimaryContainer)
                    }
                    state == StationRowState.LiveNow ->
                        LiveNowLabel(style = labelStyle, color = muted, label = stationLiveNowText(language))
                    state is StationRowState.Next -> {
                        val start = PageDates.startTime(state.startUnix, minuteClock(), labelLocale())
                        Text(stationNextText(start, language), style = labelStyle, color = muted)
                    }
                }
                Text(row.title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
            }
            // The stream that plays keeps its control, also after the page has no stream for the item.
            if (playingControl != null) PodcastPlayButton(row.title, onMainAction, playingControl)
            else if (item != null) PodcastPlayButton(row.title, { onPlay(item) })
        }
    }
}
