package org.rainbrook.rainbrook.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.page.PageModels
import uniffi.musicindex_ffi.FeedPageView
import uniffi.musicindex_ffi.LibraryAddTarget
import uniffi.musicindex_ffi.ListState

data class RowFailure(val item: LibraryItem, val text: String?)

class LibraryRowModel(private val library: LibraryContent, private val pages: PageModels) : ViewModel() {
    val saved = library.saved
    private val mutableFailure = MutableStateFlow<RowFailure?>(null)
    val failure = mutableFailure.asStateFlow()
    private val adding = mutableMapOf<LibraryItem, Job>()

    fun clearFailure() { mutableFailure.value = null }

    fun add(item: LibraryItem) {
        clearFailure()
        if (item in adding) return
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val page = pages.readRelease(item.feedGuid) {
                    it.canAdd(item) || it.state is ListState.Failed || (it.state == ListState.Idle && it.header != null)
                }
                val target = when (item) {
                    is LibraryItem.Release -> LibraryAddTarget.ReleaseFeed(item.feedGuid)
                    is LibraryItem.Track -> LibraryAddTarget.Track(item.feedGuid, item.trackGuid)
                }
                if (!page.canAdd(item) || !library.add(target, page)) {
                    mutableFailure.value = RowFailure(item, (page.state as? ListState.Failed)?.text)
                }
            } finally {
                if (adding[item] == coroutineContext[Job]) adding.remove(item)
            }
        }
        adding[item] = job
        job.start()
    }

    fun remove(item: LibraryItem) {
        clearFailure()
        // An addition of the same feed that still reads its page must not put the item back.
        adding.filterKeys { it.feedGuid == item.feedGuid }.values.forEach { it.cancel() }
        when (item) {
            is LibraryItem.Release -> library.removeRelease(item.feedGuid)
            is LibraryItem.Track -> library.removeTrack(item.trackGuid)
        }
    }
}

private fun FeedPageView.canAdd(item: LibraryItem): Boolean = state !is ListState.Failed && when (item) {
    is LibraryItem.Release -> canAddRelease
    is LibraryItem.Track -> rows.any { it.item?.let { track -> track.trackGuid == item.trackGuid && track.feedGuid == item.feedGuid } == true }
}
