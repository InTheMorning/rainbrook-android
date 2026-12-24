package org.rainbrook.rainbrook.player

internal data class VideoControls(
    val visible: Boolean = true,
    private val playing: Boolean = false,
    private val dragging: Boolean = false,
    private val touchExploration: Boolean = false,
    private val uses: Int = 0,
) {
    private val canHide: Boolean get() = playing && !dragging && !touchExploration
    val shouldTimeOut: Boolean get() = visible && canHide

    fun withPlayback(playing: Boolean, touchExploration: Boolean): VideoControls =
        copy(playing = playing, touchExploration = touchExploration).showWhenRequired()

    fun withDrag(dragging: Boolean): VideoControls = copy(dragging = dragging).showWhenRequired()

    fun pictureTapped(): VideoControls = copy(visible = !shouldTimeOut)

    fun timedOut(): VideoControls = if (shouldTimeOut) copy(visible = false) else this

    fun controlUsed(): VideoControls = copy(visible = true, uses = uses + 1)

    private fun showWhenRequired(): VideoControls = if (canHide) this else copy(visible = true)
}
