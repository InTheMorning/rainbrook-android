package org.rainbrook.rainbrook

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Reads the text of a stream URL before playback (Rainbrook ADR 0020 §Stream quality). The example is
 * `RadioPlayer.readMasterText`. An Icecast URL sends audio with no stop, so the read stops at the first byte that is
 * not a playlist.
 */
object MasterPlaylistReader {
    /** The time limit of one read, in milliseconds. */
    const val TIME_LIMIT_MILLISECONDS = 5_000L

    /** The maximum size of a master playlist. A larger response is not a master playlist. */
    const val MAXIMUM_BYTES = 65_536

    private val header = "#EXTM3U".toByteArray(Charsets.US_ASCII)

    /** Stops a read at its deadline. The connect and read timeouts apply to each step only. */
    private val limits: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "master-playlist-limit").apply { isDaemon = true }
    }

    /** Gives the text of [url] when the status is 200 and the text starts with `#EXTM3U`. Else null. Blocks. */
    fun read(url: String): String? {
        val deadline = System.nanoTime() + TIME_LIMIT_MILLISECONDS * 1_000_000
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (_: Exception) {
            return null
        }
        // A disconnect at the deadline stops the connection, the headers and the body read.
        val limit = limits.schedule(connection::disconnect, TIME_LIMIT_MILLISECONDS, TimeUnit.MILLISECONDS)
        return try {
            connection.connectTimeout = TIME_LIMIT_MILLISECONDS.toInt()
            connection.readTimeout = TIME_LIMIT_MILLISECONDS.toInt()
            connection.useCaches = false
            if (connection.responseCode != 200) return null
            connection.inputStream.use { text(it, deadline) }
        } catch (_: Exception) {
            // A disconnect at the deadline can stop the read with an exception that is not an IOException.
            null
        } finally {
            limit.cancel(false)
            connection.disconnect()
        }
    }

    /** Gives the text of [input] when it is a playlist of at most [MAXIMUM_BYTES]. Else null. */
    fun text(input: InputStream, deadline: Long = Long.MAX_VALUE): String? {
        val data = ByteArrayOutputStream()
        val buffer = ByteArray(4_096)
        while (true) {
            if (System.nanoTime() - deadline > 0) return null
            val count = input.read(buffer)
            if (count < 0) break
            for (index in 0 until count) {
                val position = data.size() + index
                if (position < header.size && buffer[index] != header[position]) return null
            }
            data.write(buffer, 0, count)
            if (data.size() > MAXIMUM_BYTES) return null
        }
        if (data.size() < header.size) return null
        return data.toString(Charsets.UTF_8.name())
    }
}
