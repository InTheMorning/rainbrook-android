package org.rainbrook.rainbrook.boost

import android.util.Log
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.rainbrook.rainbrook.library.AtomicFiles
import uniffi.musicindex_ffi.BoostHistoryEntry
import uniffi.musicindex_ffi.boostReadHistory
import uniffi.musicindex_ffi.boostWriteHistory

interface BoostHistoryStorage {
    suspend fun read(): List<BoostHistoryEntry>
    fun write(entries: List<BoostHistoryEntry>)
}

class BoostHistoryStore(private val folder: File, private val executor: Executor = serial) : BoostHistoryStorage {
    private val dispatcher = executor.asCoroutineDispatcher()
    private val files = AtomicFiles(folder)
    @Volatile private var writesBlocked = false

    override suspend fun read(): List<BoostHistoryEntry> = withContext(dispatcher) { readFile() }

    private fun readFile(): List<BoostHistoryEntry> {
        val source = File(folder, FILE).toPath()
        val bytes = runCatching {
            files.read(FILE).also { check(it != null || Files.notExists(source)) }
        }.getOrElse {
            writesBlocked = true
            Log.e("Rainbrook", "Cannot read boost history. Writes are blocked.")
            return emptyList()
        } ?: return emptyList()

        val stored = boostReadHistory(bytes)
        if (stored.rewrite) {
            write(stored.entries)
        } else if (stored.entries.isEmpty() && !bytes.contentEquals(boostWriteHistory(emptyList()))) {
            val kept = File(folder, "$FILE.unreadable-${Instant.now().epochSecond}").toPath()
            runCatching { Files.move(source, kept) }.onFailure {
                writesBlocked = true
                Log.e("Rainbrook", "Cannot keep the unreadable boost history. Writes are blocked.")
            }
        }
        return stored.entries
    }

    override fun write(entries: List<BoostHistoryEntry>) {
        executor.execute {
            if (writesBlocked) return@execute
            val bytes = boostWriteHistory(entries)
            if (bytes == null) {
                Log.e("Rainbrook", "Cannot encode boost history.")
                return@execute
            }
            runCatching { files.write(FILE, bytes) }.onFailure {
                Log.e("Rainbrook", "Cannot save boost history.")
            }
        }
    }

    companion object {
        const val FILE = "boost-history.json"
        private val serial = Executors.newSingleThreadExecutor()
    }
}
