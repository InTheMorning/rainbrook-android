package org.rainbrook.rainbrook.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.FeedPageItem
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PlaybackState
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueResult
import uniffi.musicindex_ffi.UpNextPlace

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PageQueuePlaybackTest {
    @Before fun initialize() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        emptyQueue()
    }

    @After fun emptyQueue() {
        PlaybackCenter.queue(QueueEvent.StartContext(emptyList(), 0u, null, clearUpNext = true))
    }

    @Test fun queueAndPreloadUseTheExplicitSetting() {
        val clean = FeedPageItem(group = MediumGroup.MUSIC, feedGuid = "feed", trackGuid = "clean", title = "Clean",
            audioUrl = "https://audio.example/clean", isExplicit = false, artist = null, imageUrl = null,
            candidates = emptyList(), versions = emptyList(), durationSecs = null)
        val explicit = clean.copy(trackGuid = "explicit", isExplicit = true)
        val last = clean.copy(trackGuid = "last")
        try {
            for (show in listOf(true, false)) {
                emptyQueue()
                PlaybackCenter.updateExplicitItems(show)
                PlaybackCenter.queue(QueueEvent.StartContext(PlaybackCenter.newItems(listOf(explicit, clean)), 0u, null))
                assertEquals(if (show) "explicit" else "clean", PlaybackCenter.queue.value.current?.trackGuid)
                PlaybackCenter.queue(QueueEvent.StartContext(
                    PlaybackCenter.newItems(listOf(clean, explicit, last)), 0u, null))
                assertEquals(if (show) "explicit" else "last", PlaybackCenter.nextItem()?.trackGuid)
                val ids = PlaybackCenter.addToUpNext(listOf(explicit, last), UpNextPlace.END)
                val accepted = PlaybackCenter.queue.value.upNext
                assertEquals(accepted.map { it.id }, ids)
                assertEquals(if (show) listOf("explicit", "last") else listOf("last"), accepted.map { it.trackGuid })
            }
            assertTrue(PlaybackCenter.addToUpNext(listOf(explicit), UpNextPlace.END).isEmpty())
        } finally {
            emptyQueue()
            PlaybackCenter.updateExplicitItems(false)
        }
    }

    @Test fun onlyThePageButtonStartsWhenIdle() {
        val place = UpNextPlace.NEXT
        val tracks = listOf("one", "two").map { id ->
            FeedPageItem(group = MediumGroup.MUSIC, feedGuid = "feed", trackGuid = id, title = id,
                audioUrl = "https://audio.example/$id", isExplicit = false, artist = null, imageUrl = null,
                candidates = emptyList(), versions = emptyList(), durationSecs = null)
        }
        val added = PlaybackCenter.addToUpNext(tracks, place)
        assertEquals(added, PlaybackCenter.queue.value.upNext.map { it.id })
        assertNull(PlaybackCenter.queue.value.current)
        PlaybackCenter.queue(QueueEvent.ClearUpNext)
        assertTrue(PlaybackCenter.queue.value.upNext.isEmpty())

        val (result, ids) = PlaybackCenter.addToUpNext(tracks, place, PlaybackState.Stopped)
        assertEquals(ids.first(), (result as QueueResult.Play).item.id)
        assertEquals("one", result.item.trackGuid)
        assertEquals(result.item, PlaybackCenter.queue.value.current)
        assertEquals(ids.drop(1), PlaybackCenter.queue.value.upNext.map { it.id })
    }
}
