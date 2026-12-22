package org.rainbrook.rainbrook.cover

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ArtworkRetryTest {
    @Test fun retryStopsAndStartsAgainWhenTheNetworkOrArtworkChanges() = runTest {
        val load = MutableStateFlow(ArtworkLoad.Missing)
        val networkReturns = MutableStateFlow(0L)
        val loadsAt = mutableListOf<Long>()
        fun restart() {
            loadsAt += testScheduler.currentTime
            load.value = ArtworkLoad.Pending
        }
        fun watch() = launch { retryPlaybackArtwork(load, networkReturns, ::restart) }
        fun failAfter(wait: Long) {
            testScheduler.advanceTimeBy(wait)
            testScheduler.runCurrent()
            load.value = ArtworkLoad.Missing
            testScheduler.runCurrent()
        }
        var retry = watch()
        for (wait in listOf(2_000L, 5_000L, 10_000L, 30_000L)) failAfter(wait)
        testScheduler.advanceTimeBy(60_000)
        assertEquals(listOf(2_000L, 7_000L, 17_000L, 47_000L), loadsAt)

        networkReturns.value++
        testScheduler.runCurrent()
        assertEquals(107_000L, loadsAt.last())
        load.value = ArtworkLoad.Missing
        failAfter(2_000)
        assertEquals(109_000L, loadsAt.last())

        retry.cancel()
        retry = watch()
        failAfter(2_000)
        assertEquals(111_000L, loadsAt.last())
        networkReturns.value++
        testScheduler.runCurrent()
        assertEquals(listOf(2_000L, 7_000L, 17_000L, 47_000L, 107_000L, 109_000L, 111_000L, 111_000L), loadsAt)

        load.value = ArtworkLoad.Image
        testScheduler.runCurrent()
        networkReturns.value++
        testScheduler.runCurrent()
        assertEquals(8, loadsAt.size)
        retry.cancel()
    }
}
