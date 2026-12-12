package org.rainbrook.rainbrook.library

import java.io.File

class LibraryFiles(
    folder: File,
    private val libraryName: String = "library.json",
    private val followsName: String = "follows.json",
) {
    private val files = AtomicFiles(folder)
    fun readPlaylists(): ByteArray? = files.read("playlists.json")
    fun savePlaylists(bytes: ByteArray) = files.write("playlists.json", bytes)
    fun readLibrary(): ByteArray? = files.read(libraryName)
    fun readFollows(): ByteArray? = files.read(followsName)
    fun saveLibrary(bytes: ByteArray) = files.write(libraryName, bytes)
    fun saveFollows(bytes: ByteArray) = files.write(followsName, bytes)
}
