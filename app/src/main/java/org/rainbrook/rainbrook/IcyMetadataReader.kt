package org.rainbrook.rainbrook

import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import uniffi.musicindex_ffi.IcyText
import uniffi.musicindex_ffi.icyTitleIcyText
import uniffi.musicindex_ffi.segmentFrameParse

/**
 * Reads the ICY text of one metadata group that Media3 gives to `Player.Listener.onMetadata`. The example is
 * `IcyMetadataReader.swift`.
 *
 * Media3 decodes the ICY block (`IcyInfo`) and the ID3 frames of an HLS segment (`TextInformationFrame`). This reader
 * only selects the decoded values by frame ID. The crate makes the ICY text (Rainbrook ADR 0025 and ADR 0027) and
 * parses the segment frame (Rainbrook ADR 0030).
 */
@androidx.annotation.OptIn(UnstableApi::class)
object IcyMetadataReader {
    /** Gives the ICY text of the group, or null when the group gives no ICY text. */
    fun icyText(metadata: Metadata): IcyText? {
        val entries = (0 until metadata.length()).map(metadata::get)
        // A StreamTitle with no text is an empty ICY text. A block with no StreamTitle gives no stream title.
        val streamTitle = entries.filterIsInstance<IcyInfo>().firstOrNull()?.title
        val frames = entries.filterIsInstance<TextInformationFrame>()
        fun frame(vararg ids: String) = ids.firstNotNullOfOrNull { id -> frames.firstOrNull { it.id == id } }
            ?.values?.firstOrNull()
        // ID3v2.3 and ID3v2.4 use TPE1 and TIT2. ID3v2.2 uses TP1 and TT2.
        val text = icyTitleIcyText(streamTitle, frame("TPE1", "TP1"), frame("TIT2", "TT2")) ?: return null
        // Rainbrook ADR 0030: the first TXXX value that is a musicindex.hls/2 frame gives the segment frame.
        val segmentFrame = frames.asSequence()
            .filter { it.id == "TXXX" }
            .mapNotNull { frame -> frame.values.firstOrNull()?.let(::segmentFrameParse) }
            .firstOrNull()
        return text.copy(segmentFrame = segmentFrame)
    }
}
