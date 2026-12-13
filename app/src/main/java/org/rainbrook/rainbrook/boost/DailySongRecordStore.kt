package org.rainbrook.rainbrook.boost

import android.util.Log
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import org.rainbrook.rainbrook.library.AtomicFiles
import uniffi.musicindex_ffi.DailySongRecord

class DailySongRecordStore(folder: File, private val executor: Executor = serial) {
    private val files = AtomicFiles(folder)

    fun read(): DailySongRecord = runCatching { files.read(FILE) }.getOrNull()
        ?.let { DailySongRecord.read(it) } ?: DailySongRecord()

    fun write(record: DailySongRecord) {
        val bytes = record.write()
        executor.execute {
            runCatching { files.write(FILE, bytes) }.onFailure { Log.e("Rainbrook", "Cannot save $FILE", it) }
        }
    }

    companion object {
        const val FILE = "auto-boost-songs.json"
        private val serial = Executors.newSingleThreadExecutor()
    }
}
