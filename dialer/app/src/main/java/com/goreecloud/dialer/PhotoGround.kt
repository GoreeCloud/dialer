package com.goreecloud.dialer

import kotlin.math.pow

/** The dark color beside a photo, taken from the photo itself so that both belong together. */
internal object PhotoGround {
    private const val FALLBACK = 0xFF1C2628L

    /** [pixels] are ARGB. The result is dark enough for white text: at least 7 to 1. */
    fun of(pixels: IntArray): Long {
        if (pixels.isEmpty()) return FALLBACK
        var red = pixels.sumOf { (it shr 16 and 0xFF).toLong() }.toFloat() / pixels.size
        var green = pixels.sumOf { (it shr 8 and 0xFF).toLong() }.toFloat() / pixels.size
        var blue = pixels.sumOf { (it and 0xFF).toLong() }.toFloat() / pixels.size
        repeat(40) {
            if (whiteContrast(red, green, blue) >= 8f) return@repeat
            red *= .9f; green *= .9f; blue *= .9f
        }
        return 0xFF000000L or (red.toLong() shl 16) or (green.toLong() shl 8) or blue.toLong()
    }

    fun whiteContrast(red: Float, green: Float, blue: Float): Float {
        fun part(value: Float): Float { val v = value / 255f; return if (v <= .03928f) v / 12.92f else ((v + .055f) / 1.055f).pow(2.4f) }
        return 1.05f / (.2126f * part(red) + .7152f * part(green) + .0722f * part(blue) + .05f)
    }
}
