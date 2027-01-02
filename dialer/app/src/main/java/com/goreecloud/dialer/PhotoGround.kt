package com.goreecloud.dialer

import kotlin.math.pow

/** The dark color beside a photo, taken from the photo itself so that both belong together. */
internal object PhotoGround {
    private const val FALLBACK = 0xFF1C2628L

    /** [pixels] are ARGB. The result keeps their hue, and is dark enough for white text of any size: at least 12 to 1. */
    fun of(pixels: IntArray): Long {
        if (pixels.isEmpty()) return FALLBACK
        fun mean(shift: Int) = pixels.sumOf { (it shr shift and 0xFF).toLong() }.toFloat() / pixels.size
        val plain = floatArrayOf(mean(16), mean(8), mean(0))
        // Mixing many pixels makes gray. Move each part away from gray again.
        val gray = plain.sum() / 3
        val color = FloatArray(3) { (gray + (plain[it] - gray) * 1.7f).coerceIn(0f, 255f) }
        repeat(60) { if (whiteContrast(color[0], color[1], color[2]) < 13.5f) for (at in color.indices) color[at] *= .92f }
        return 0xFF000000L or (color[0].toLong() shl 16) or (color[1].toLong() shl 8) or color[2].toLong()
    }

    fun whiteContrast(red: Float, green: Float, blue: Float): Float {
        fun part(value: Float): Float { val v = value / 255f; return if (v <= .03928f) v / 12.92f else ((v + .055f) / 1.055f).pow(2.4f) }
        return 1.05f / (.2126f * part(red) + .7152f * part(green) + .0722f * part(blue) + .05f)
    }
}
