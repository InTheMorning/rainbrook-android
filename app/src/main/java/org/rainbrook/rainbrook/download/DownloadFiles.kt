package org.rainbrook.rainbrook.download

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import org.rainbrook.rainbrook.library.AtomicFiles
import uniffi.musicindex_ffi.*

class DownloadFiles(val folder: File) {
    init { check(folder.isDirectory || folder.mkdirs()) }
    private val atomic = AtomicFiles(folder)
    fun read(name: String) = atomic.read(name)
    fun write(name: String, bytes: ByteArray) = atomic.write(name, bytes)
    fun guids(): List<String> = folder.listFiles().orEmpty().filter { it.isFile }
        .mapNotNull { downloadTrackGuid(it.name) }.distinct()
    fun file(guid: String): File? = folder.listFiles().orEmpty().firstOrNull {
        it.isFile && downloadTrackGuid(it.name) == guid
    }
    fun temporary(): File = File.createTempFile("download-", ".tmp", folder)
    fun store(temporary: File, job: DownloadJob) {
        Files.move(temporary.toPath(), File(folder, downloadFileName(job.trackGuid, job.audioUrl)).toPath(),
            ATOMIC_MOVE, REPLACE_EXISTING)
    }
    fun delete(guids: List<String>) {
        folder.listFiles().orEmpty().filter { downloadTrackGuid(it.name) in guids }.forEach {
            Files.deleteIfExists(it.toPath())
        }
    }
}
