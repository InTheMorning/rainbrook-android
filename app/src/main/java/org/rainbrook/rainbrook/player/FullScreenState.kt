package org.rainbrook.rainbrook.player

/** The open state of the full-screen video (musicindex ADR 0165 R-VIDEO-2). */
internal data class FullScreenState(
    val open: Boolean = false,
    private val landscape: Boolean? = null,
    private val hasPicture: Boolean = false,
) {
    /**
     * The state at this position of the phone. Only a turn opens or closes full screen (item 8), so **Close** in
     * landscape stays closed. A null [hasPictureTrack] keeps the last value: a turn makes a new activity, and that
     * activity waits for its media controller.
     */
    fun at(landscape: Boolean, hasPictureTrack: Boolean?): FullScreenState {
        val picture = hasPictureTrack ?: hasPicture
        val turned = this.landscape != null && landscape != this.landscape
        return FullScreenState(picture && if (turned) landscape else open, landscape, picture)
    }

    fun opened() = copy(open = true)

    fun closed() = copy(open = false)

    fun saved(): List<Boolean?> = listOf(open, landscape, hasPicture)

    companion object {
        fun restored(saved: List<Boolean?>) = FullScreenState(saved[0] == true, saved[1], saved[2] == true)
    }
}
