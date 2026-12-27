package org.rainbrook.rainbrook.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.rainbrook.rainbrook.PlaybackStream
import uniffi.musicindex_ffi.HlsVariant
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.QualityEntry
import uniffi.musicindex_ffi.QualityMenu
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
    val quality: QualityMenu? = null,
    val qualityRevision: Long = 0,
    val qualityFailed: Boolean = false,
) {
    fun selection(language: String) =
        sourceSelection(item, candidates, versions, PLAYABLE_TYPES, currentUrl, language, quality)
}

internal class PlayingSources {
    /** Holds the quality until the player starts this media item. */
    class PreparedStation(val mediaId: String, val stream: PlaybackStream, private var quality: QualityMenu?,
        val settings: StreamPlaySettings) {
        fun takeQuality(id: String): QualityMenu? {
            if (id != mediaId) return null
            return quality.also { quality = null }
        }
    }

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
        versions: List<MediaCandidate>, downloaded: Boolean = false, prepared: PreparedStation? = null) {
        clear()
        val first = if (downloaded) null else firstSource(playableCandidates(candidates))
        mutableState.value = PlayingSource(Any(), mediaId, item, candidates, versions, first,
            quality = prepared?.takeQuality(mediaId))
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
        val quality = current.quality
        val menu = if (action.url != current.currentUrl) quality?.copy(variants = emptyList()) else quality
        mutableState.value = current.copy(currentUrl = action.url, quality = menu)
    }

    fun variants(variants: List<HlsVariant>) {
        val current = state.value ?: return
        val quality = current.quality ?: return
        mutableState.value = current.copy(quality = quality.copy(variants = variants))
    }

    fun selectQuality(play: Any, entry: QualityEntry, language: String): Boolean {
        val current = state.value ?: return false
        val quality = current.quality ?: return false
        if (current.play !== play) return false
        val match = current.selection(language).qualityEntries.firstOrNull { it.variant == entry.variant }
        if (match == null || match.isCurrent) return false
        quality.state.select(match.variant)
        mutableState.value = current.copy(qualityRevision = current.qualityRevision + 1)
        return true
    }

    fun qualityFailed(): Boolean {
        val current = state.value ?: return false
        val quality = current.quality ?: return false
        val retry = quality.state.failed()
        mutableState.value = current.copy(qualityRevision = current.qualityRevision + 1, qualityFailed = true)
        return retry
    }

    fun qualitySourceChanged() {
        val current = state.value ?: return
        val quality = current.quality ?: return
        quality.state.sourceChanged()
        mutableState.value = current.copy(qualityRevision = current.qualityRevision + 1)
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
