package org.rainbrook.rainbrook.player

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.rainbrook.rainbrook.library.AtomicFiles
import uniffi.musicindex_ffi.*

class PlayerFilesTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun aStoredQueueKeepsItsCompleteViewAndResumePosition() {
        val fixture = File(requireNotNull(System.getProperty("musicindex.iphoneQueue"))).readBytes()
        val files = AtomicFiles(temporary.root)
        PlaybackQueue.read(fixture).use { original ->
            original.update(QueueEvent.SetResumeSeconds(42.5))
            files.write("queue.json", original.toJson())
            PlaybackQueue.read(requireNotNull(AtomicFiles(temporary.root).read("queue.json"))).use { restored ->
                assertEquals(original.view(), restored.view())
                assertEquals(42.5, restored.view().resumeSeconds, 0.0)
            }
        }
        assertEquals(setOf("queue.json"), temporary.root.list()!!.toSet())
    }

    @Test fun logBytesKeepTheDateAndTextAcrossFileReplacement() {
        val files = AtomicFiles(temporary.root)
        PlaybackLog().use { log ->
            log.update(LogEvent.Add(LogEntry(123.25, "Pause")))
            files.write("playback-log.json", log.toJson())
            log.update(LogEvent.Add(LogEntry(124.5, "Resume")))
            files.write("playback-log.json", log.toJson())
            PlaybackLog.read(requireNotNull(AtomicFiles(temporary.root).read("playback-log.json"))).use { restored ->
                assertEquals(log.view(), restored.view())
                assertEquals(log.text(), restored.text())
            }
        }
    }

    @Test fun anInvalidQueueFileGivesAnEmptyQueue() {
        PlaybackQueue.read("bad file".toByteArray()).use { restored ->
            assertNull(restored.view().current)
            assertTrue(restored.view().context.isEmpty())
        }
    }
}
