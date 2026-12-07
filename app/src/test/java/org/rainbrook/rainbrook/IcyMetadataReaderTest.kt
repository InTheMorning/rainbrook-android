package org.rainbrook.rainbrook

import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uniffi.musicindex_ffi.IcyText
import uniffi.musicindex_ffi.SegmentFrame

@UnstableApi
class IcyMetadataReaderTest {
    private fun icy(title: String?) = IcyInfo(ByteArray(0), title, null)
    private fun frame(id: String, value: String, description: String? = null) =
        TextInformationFrame(id, description, listOf(value))

    @Test fun anIcyBlockGivesItsStreamTitle() {
        assertEquals(IcyText("Miles Davis - So What", null, null),
            IcyMetadataReader.icyText(Metadata(icy("Miles Davis - So What"))))
    }

    @Test fun anEmptyStreamTitleIsAnEmptyIcyText() {
        assertEquals("", IcyMetadataReader.icyText(Metadata(icy("")))?.text)
    }

    @Test fun aGroupWithNoTextGivesNoIcyText() {
        assertNull(IcyMetadataReader.icyText(Metadata(icy(null))))
        assertNull(IcyMetadataReader.icyText(Metadata(frame("TALB", "Album"))))
    }

    @Test fun theId3ArtistAndTitleGiveTheIcyText() {
        val text = IcyMetadataReader.icyText(Metadata(frame("TPE1", "Miles Davis"), frame("TIT2", "So What")))
        assertEquals("Miles Davis - So What", text?.text)
        assertEquals("So What", text?.titleAlone)
        assertEquals("Miles Davis - So What", IcyMetadataReader.icyText(
            Metadata(frame("TP1", "Miles Davis"), frame("TT2", "So What")))?.text)
    }

    @Test fun theFirstMusicindexFrameGivesTheSegmentFrame() {
        val text = IcyMetadataReader.icyText(Metadata(
            frame("TIT2", "So What"),
            frame("TXXX", "not a frame", "other"),
            frame("TXXX", """{"schema":"musicindex.hls/2","playId":"ls-1"}""", "musicindex"),
            frame("TXXX", """{"schema":"musicindex.hls/2","playId":"ls-2"}""", "musicindex"),
        ))
        assertEquals(SegmentFrame("ls-1"), text?.segmentFrame)
    }
}
