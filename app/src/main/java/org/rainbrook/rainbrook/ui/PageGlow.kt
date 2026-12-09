package org.rainbrook.rainbrook.ui

object PageGlow {
    const val blur = 90f
    const val saturation = 1.7f
    const val midStop = .55f
    fun safeOpacity(dark: Boolean) = if (dark) .24f else .37f
    fun veilTop(dark: Boolean) = if (dark) .25f else .55f
    fun veilMid(dark: Boolean) = if (dark) .60f else .80f
}
