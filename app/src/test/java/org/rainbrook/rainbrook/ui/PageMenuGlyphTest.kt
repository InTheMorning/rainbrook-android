package org.rainbrook.rainbrook.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.page.PageMenu
import uniffi.musicindex_ffi.PageMenuItem
import uniffi.musicindex_ffi.TrackRowAction

class PageMenuGlyphTest {
    @Test fun shownPageActionsHaveGlyphsExceptDeletePlaylist() {
        PageMenu.shown(PageMenuItem.entries).forEach { item ->
            if (item == PageMenuItem.DELETE_PLAYLIST) assertNull(item.menuGlyph())
            else assertNotNull(item.name, item.menuGlyph())
        }
        assertEquals(R.drawable.bolt_default, PageMenuItem.AUTO_BOOST.menuGlyph())
        assertEquals(R.drawable.link_default, PageMenuItem.SUPPORT_LINKS.menuGlyph())
        assertEquals(R.drawable.check_circle_default, PageMenuItem.SELECT.menuGlyph())
        assertEquals(R.drawable.swap_vert_default, PageMenuItem.REVERSE_ORDER.menuGlyph())
        assertEquals(R.drawable.stop_fill1, PageMenuItem.STOP_DOWNLOADS.menuGlyph())
        assertEquals(Removal.LIBRARY.drawable(), PageMenuItem.REMOVE_FROM_LIBRARY.menuGlyph())
    }

    @Test fun sharedActionsUseTheTrackRowGlyphs() {
        val shared = mapOf(
            PageMenuItem.PLAY_NEXT to TrackRowAction.PLAY_NEXT,
            PageMenuItem.ADD_TO_QUEUE to TrackRowAction.ADD_TO_QUEUE,
            PageMenuItem.ADD_TO_LIBRARY to TrackRowAction.ADD_TO_LIBRARY,
            PageMenuItem.DOWNLOAD to TrackRowAction.DOWNLOAD,
            PageMenuItem.REMOVE_DOWNLOADS to TrackRowAction.REMOVE_DOWNLOAD,
            PageMenuItem.ADD_TO_PLAYLIST to TrackRowAction.ADD_TO_PLAYLIST,
            PageMenuItem.REPORT to TrackRowAction.REPORT,
        )
        shared.forEach { (page, track) ->
            assertEquals(page.name, track.glyph().drawable, page.menuGlyph())
        }
        assertEquals(R.drawable.content_copy_default, TrackRowAction.COPY_RSS_URL.glyph().drawable)
    }

    @Test fun followGlyphShowsTheCurrentState() {
        assertEquals(R.drawable.person_add_default, followGlyph(false))
        assertEquals(R.drawable.person_fill1, followGlyph(true))
        assertEquals(R.drawable.person_add_default, PageMenuItem.FOLLOW.menuGlyph(following = false))
        assertEquals(R.drawable.person_fill1, PageMenuItem.FOLLOW.menuGlyph(following = true))
    }
}
