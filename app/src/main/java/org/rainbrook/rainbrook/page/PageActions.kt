package org.rainbrook.rainbrook.page

import uniffi.musicindex_ffi.PageAction

object PageActions {
    val supported = setOf(PageAction.LIBRARY, PageAction.PLAY, PageAction.SUPPORT_LINKS)
    fun shown(actions: List<PageAction>): List<PageAction> = actions.filter { it in supported }
}
