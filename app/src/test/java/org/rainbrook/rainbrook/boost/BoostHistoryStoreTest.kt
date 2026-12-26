package org.rainbrook.rainbrook.boost

import java.io.File
import java.time.Instant
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.rainbrook.rainbrook.player.AudioClock
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoostHistoryStoreTest {
    @get:Rule val folder = TemporaryFolder(File("build").apply { mkdirs() })
    private val store by lazy { BoostHistoryStore(folder.root, Executor(Runnable::run)) }
    private val file get() = File(folder.root, BoostHistoryStore.FILE)
    private val entries get() = listOf(retryableHistoryEntry())

    @Test fun theBackgroundReadKeepsEntriesAddedBeforeItEnds() = runTest {
        val caller = Thread.currentThread()
        val tasks = ArrayDeque<Runnable>()
        val history = BoostHistoryStore(folder.root, Executor { tasks.addLast(it) })
        val stored = entries.single()
        file.writeBytes(checkNotNull(boostWriteHistory(listOf(stored))))
        val payload = requireNotNull(decodeLiveValue(
            """{"title":"New song","eventGuid":"event","blockGuid":"block","value":{"destinations":[{"type":"lnaddress","address":"artist@merchant.io","split":100}]}}""".toByteArray()))
        val part = retryableHistoryPart().copy(result = BoostPaymentResult.CONFIRMED, failure = null, retry = null)
        val worker = Executors.newSingleThreadExecutor()
        try {
            val model = AutoBoostModel(AudioClock(), FakeSettings(), FakeOverrides(), FakeLimit(),
                DailySongRecordStore(folder.root, Executor(Runnable::run)), logger = {}, walletText = { "wallet" },
                pay = { _, _ -> listOf(part) }, scope = this, history = history)
            val outcome = model.sendManualBoost(ManualBoostTarget.OnDemand("New song", "Artist", payload), 100, "", "")
            val added = model.history.value.single()
            assertEquals(outcome.entryId, added.id)
            assertEquals(1, tasks.size)

            val read = tasks.removeFirst()
            worker.submit {
                assertNotSame(caller, Thread.currentThread())
                read.run()
            }.get()
            testScheduler.runCurrent()
            val expected = boostHistoryMerge(listOf(added), listOf(stored))
            assertEquals(expected, model.history.value)
            worker.submit(tasks.removeFirst()).get()
            assertEquals(expected, store.read())
        } finally {
            while (tasks.isNotEmpty()) worker.submit(tasks.removeFirst()).get()
            worker.shutdown()
        }
    }

    @Test fun missingFileGivesEmptyHistoryAndWriteReadsBackEqual() = runBlocking {
        assertTrue(store.read().isEmpty())
        assertFalse(file.exists())
        store.write(entries)
        assertEquals(entries, store.read())
    }

    @Test fun invalidBytesMoveBeforeTheNextWrite() = runBlocking {
        file.writeText("invalid history")
        assertTrue(store.read().isEmpty())
        assertFalse(file.exists())
        val kept = folder.root.listFiles()!!.single { it.name.startsWith("${file.name}.unreadable-") }
        assertEquals("invalid history", kept.readText())
        store.write(entries)
        assertEquals(entries, store.read())
    }

    @Test fun failedMoveBlocksLaterWrites() = runBlocking {
        file.writeText("invalid history")
        val seconds = Instant.now().epochSecond
        for (time in seconds..seconds + 10) {
            folder.newFile("${file.name}.unreadable-$time")
        }
        assertTrue(store.read().isEmpty())
        store.write(entries)
        assertEquals("invalid history", file.readText())
    }

    @Test fun readFailureBlocksLaterWrites() = runBlocking {
        assertTrue(file.mkdir())
        assertTrue(store.read().isEmpty())
        assertTrue(file.delete())
        store.write(entries)
        assertFalse(file.exists())
    }

    @Test fun historyThatNeedsRewriteUsesTheBindingFileForm() = runBlocking {
        file.writeText("[null]")
        assertTrue(store.read().isEmpty())
        assertArrayEquals(boostWriteHistory(emptyList()), file.readBytes())
        assertTrue(store.read().isEmpty())
        assertEquals(listOf(file), folder.root.listFiles()!!.toList())
    }
}
