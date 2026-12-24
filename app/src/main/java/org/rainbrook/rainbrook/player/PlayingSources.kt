package org.rainbrook.rainbrook.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.SelectionItem
import uniffi.musicindex_ffi.SourceAction
import uniffi.musicindex_ffi.SourceEntry
import uniffi.musicindex_ffi.SourceGroup
import uniffi.musicindex_ffi.TrackMedia
import uniffi.musicindex_ffi.selectedCandidates
import uniffi.musicindex_ffi.selectionStart
import uniffi.musicindex_ffi.sourceSelection

data class PlayingSource(
    val play: Any,
    val mediaId: String,
    val item: SelectionItem,
    val candidates: List<MediaCandidate>,
    val versions: List<MediaCandidate>,
    val currentUrl: String?,
) {
    fun selection(language: String) = sourceSelection(item, candidates, versions, PLAYABLE_TYPES, currentUrl, language)
}

internal class PlayingSources {
    private val mutableState = MutableStateFlow<PlayingSource?>(null)
    val state = mutableState.asStateFlow()
    private var trackPlayId: String? = null
    var selected: SourceEntry? = null
        private set
    var playsVersion = false
        private set
    private var keptPosition: Double? = null

    fun start(mediaId: String, item: QueueItem, downloaded: Boolean) =
        start(mediaId, SelectionItem.TRACK, item.candidates, item.versions, downloaded)

    fun start(mediaId: String, item: SelectionItem, candidates: List<MediaCandidate>,
        versions: List<MediaCandidate>, downloaded: Boolean = false) {
        clear()
        val first = if (downloaded) null else firstSource(playableCandidates(candidates))
        mutableState.value = PlayingSource(Any(), mediaId, item, candidates, versions, first)
    }

    fun clear() {
        trackPlayId = null
        selected = null
        playsVersion = false
        keptPosition = null
        mutableState.value = null
    }

    fun trackPlay(id: String?) {
        trackPlayId = id
    }

    fun trackMedia(playId: String, media: TrackMedia) {
        val current = state.value ?: return
        if (playId != trackPlayId || media.candidates.isEmpty()) return
        mutableState.value = current.copy(candidates = media.candidates, versions = media.versions)
    }

    /**
     * Gives the start in seconds of a source of [group]. Null is the live position. [position] is the position of the
     * source that plays. The binding also gives the position to keep for the next call (musicindex ADR 0165 R-SELECT-3
     * item 2).
     */
    fun startPosition(group: SourceGroup, position: Double): Double? {
        val current = state.value ?: return null
        val result = selectionStart(current.item, group, position, keptPosition)
        keptPosition = result.keptPosition
        return result.start
    }

    fun trying(action: SourceAction.Try) {
        val current = state.value ?: return
        val version = selected?.takeIf { it.group == SourceGroup.VERSION }
        playsVersion = version?.candidate?.sources?.contains(action.url) == true
        mutableState.value = current.copy(currentUrl = action.url)
    }

    fun select(play: Any, entry: SourceEntry, language: String): List<MediaCandidate>? {
        val current = state.value ?: return null
        if (current.play !== play) return null
        val selection = current.selection(language)
        val match = selection.entries.firstOrNull { it.group == entry.group && it.candidate == entry.candidate }
        if (!selection.showsControl || match == null || match.isCurrent) return null
        selected = match
        return selectedCandidates(playableCandidates(current.candidates), match.candidate)
    }
}
