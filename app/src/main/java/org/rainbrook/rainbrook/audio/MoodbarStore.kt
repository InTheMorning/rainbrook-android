package org.rainbrook.rainbrook.audio

import org.rainbrook.rainbrook.library.AtomicFiles
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

internal class MoodbarStore(private val folder: File, private val limit: Long = 20 * MIB) {
    data class Record(val identity: AudioIdentity, val bytes: ByteArray)

    fun read(name: String, playedAt: Long): Record? = disk {
        val file = File(folder, name)
        val size = file.length()
        if (size !in 1..limit) return@disk null
        val record = DataInputStream(file.inputStream().buffered()).use { input ->
            if (input.readInt() != FORMAT) return@disk null
            val length = input.readLong()
            val tag = input.readUTF().ifEmpty { null }
            val modified = input.readUTF().ifEmpty { null }
            val count = input.readInt()
            if (length <= 0 || count <= 0 || count > size - MIN_HEADER) return@disk null
            val bytes = ByteArray(count)
            input.readFully(bytes)
            if (input.read() != -1) return@disk null
            Record(AudioIdentity(length, tag, modified, null), bytes)
        }
        file.setLastModified(playedAt)
        record
    }

    fun write(name: String, record: Record, playedAt: Long, current: String?): Boolean = disk {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeInt(FORMAT)
            output.writeLong(checkNotNull(record.identity.total))
            output.writeUTF(record.identity.tag.orEmpty())
            output.writeUTF(record.identity.modified.orEmpty())
            output.writeInt(record.bytes.size)
            output.write(record.bytes)
        }
        if (bytes.size() > limit || (!folder.isDirectory && !folder.mkdirs())) return@disk false
        AtomicFiles(folder).write(name, bytes.toByteArray())
        File(folder, name).setLastModified(playedAt)
        trim(current)
        true
    } ?: false

    fun remove(name: String) {
        disk { File(folder, name).delete() }
    }

    private fun trim(current: String?) {
        val files = folder.listFiles().orEmpty().filter { it.isFile && it.name.matches(recordName) }
        var size = files.sumOf { it.length() }
        if (size <= limit) return
        for (file in files.filter { it.name != current }.sortedBy { it.lastModified() }) {
            val length = file.length()
            if (file.delete()) size -= length
            if (size <= limit) return
        }
    }

    private inline fun <T> disk(action: () -> T): T? = try {
        action()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private companion object {
        const val FORMAT = 1
        const val MIN_HEADER = 20
        val recordName = Regex("[0-9a-f]{64}")
    }
}
