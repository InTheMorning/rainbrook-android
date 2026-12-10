package org.rainbrook.rainbrook.library

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

class LibraryFiles(
    private val folder: File,
    private val libraryName: String = "library.json",
    private val followsName: String = "follows.json",
) {
    fun readLibrary(): ByteArray? = read(libraryName)
    fun readFollows(): ByteArray? = read(followsName)
    fun saveLibrary(bytes: ByteArray) = write(libraryName, bytes)
    fun saveFollows(bytes: ByteArray) = write(followsName, bytes)

    private fun read(name: String): ByteArray? {
        val file = File(folder, name)
        return if (file.exists()) file.readBytes() else null
    }

    private fun write(name: String, bytes: ByteArray) {
        val temporary = Files.createTempFile(folder.toPath(), "$name-", ".tmp")
        try {
            FileOutputStream(temporary.toFile()).use { output ->
                output.write(bytes)
                output.flush()
                output.fd.sync()
            }
            Files.move(temporary, File(folder, name).toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
