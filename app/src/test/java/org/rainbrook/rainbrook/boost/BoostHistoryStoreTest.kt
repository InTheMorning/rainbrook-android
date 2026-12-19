package org.rainbrook.rainbrook.boost

import java.io.File
import java.time.Instant
import java.util.concurrent.Executor
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.boostWriteHistory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoostHistoryStoreTest {
    @get:Rule val folder = TemporaryFolder(File("build").apply { mkdirs() })
    private val store by lazy { BoostHistoryStore(folder.root, Executor(Runnable::run)) }
    private val file get() = File(folder.root, BoostHistoryStore.FILE)
    private val entries get() = listOf(retryableHistoryEntry())

    @Test fun missingFileGivesEmptyHistoryAndWriteReadsBackEqual() {
        assertTrue(store.read().isEmpty())
        assertFalse(file.exists())
        store.write(entries)
        assertEquals(entries, store.read())
    }

    @Test fun invalidBytesMoveBeforeTheNextWrite() {
        file.writeText("invalid history")
        assertTrue(store.read().isEmpty())
        assertFalse(file.exists())
        val kept = folder.root.listFiles()!!.single { it.name.startsWith("${file.name}.unreadable-") }
        assertEquals("invalid history", kept.readText())
        store.write(entries)
        assertEquals(entries, store.read())
    }

    @Test fun failedMoveBlocksLaterWrites() {
        file.writeText("invalid history")
        val seconds = Instant.now().epochSecond
        for (time in seconds..seconds + 10) {
            folder.newFile("${file.name}.unreadable-$time")
        }
        assertTrue(store.read().isEmpty())
        store.write(entries)
        assertEquals("invalid history", file.readText())
    }

    @Test fun readFailureBlocksLaterWrites() {
        assertTrue(file.mkdir())
        assertTrue(store.read().isEmpty())
        assertTrue(file.delete())
        store.write(entries)
        assertFalse(file.exists())
    }

    @Test fun historyThatNeedsRewriteUsesTheBindingFileForm() {
        file.writeText("[null]")
        assertTrue(store.read().isEmpty())
        assertArrayEquals(boostWriteHistory(emptyList()), file.readBytes())
        assertTrue(store.read().isEmpty())
        assertEquals(listOf(file), folder.root.listFiles()!!.toList())
    }
}
