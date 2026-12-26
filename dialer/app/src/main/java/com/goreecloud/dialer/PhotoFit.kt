package com.goreecloud.dialer

import kotlin.math.max
import kotlin.math.min

/**
 * Where a caller's photo goes on the whole screen. A tall photo covers it. A square or wide one
 * would lose the sides of the face that way, so at most two fifths of its width are cut; it
 * then fills the screen from the top, and the call screen continues in the photo's own darkness.
 */
internal object PhotoFit {
    private const val WIDEST = 1.67f
    data class Placement(val scale: Float, val left: Float, val width: Float, val height: Float)

    fun place(photoWidth: Int, photoHeight: Int, screenWidth: Float, screenHeight: Float): Placement {
        require(photoWidth > 0 && photoHeight > 0 && screenWidth > 0f && screenHeight > 0f)
        val fillWidth = screenWidth / photoWidth
        val cover = max(fillWidth, screenHeight / photoHeight)
        val scale = min(cover, fillWidth * WIDEST)
        val width = photoWidth * scale
        return Placement(scale, (screenWidth - width) / 2f, width, photoHeight * scale)
    }

    /** Largest power of two that still leaves at least one photo pixel for each screen pixel. */
    fun sample(photoWidth: Int, photoHeight: Int, screenWidth: Int, screenHeight: Int, maxPixels: Long): Int {
        val scale = place(photoWidth, photoHeight, screenWidth.toFloat(), screenHeight.toFloat()).scale
        var sample = 1
        while (scale * sample * 2 <= 1f) sample *= 2
        while (photoWidth.toLong() / sample * (photoHeight / sample) > maxPixels) sample *= 2
        return sample
    }
}
