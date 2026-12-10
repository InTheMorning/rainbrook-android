package org.rainbrook.rainbrook.page

import org.junit.Assert.assertEquals
import org.junit.Test
import uniffi.musicindex_ffi.PageAction

class PageActionsTest {
    @Test fun onlySupportedActionsRemainInBindingOrder() {
        assertEquals(listOf(PageAction.LIBRARY, PageAction.SUPPORT_LINKS, PageAction.PLAY), PageActions.shown(listOf(
            PageAction.LIBRARY, PageAction.SUPPORT_LINKS, PageAction.FOLLOW,
            PageAction.AUTO_BOOST, PageAction.PLAY, PageAction.MORE)))
        assertEquals(setOf(PageAction.LIBRARY, PageAction.PLAY, PageAction.SUPPORT_LINKS), PageActions.supported)
    }
}
