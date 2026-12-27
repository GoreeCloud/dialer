package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class PhotoGroundTest {
    private fun contrast(color: Long) = PhotoGround.whiteContrast((color shr 16 and 0xFF).toFloat(), (color shr 8 and 0xFF).toFloat(), (color and 0xFF).toFloat())

    @Test fun whiteTextIsReadableBesideAnyPhoto() {
        for (color in listOf(0xFFFFFF, 0xFFFF00, 0xF7C79B, 0x00FFFF, 0x808080, 0x000000, 0xFF0000)) {
            val ground = PhotoGround.of(IntArray(4) { color or (0xFF shl 24) })
            assertTrue(color.toString(16), contrast(ground) >= 7f)
            assertEquals(0xFFL, ground shr 24)
        }
    }
    @Test fun theColorOfThePhotoStays() {
        val ground = PhotoGround.of(intArrayOf(0xFFF7C79B.toInt()))
        assertTrue((ground shr 16 and 0xFF) > (ground and 0xFF))
    }
    @Test fun noPixelsStillGiveADarkColor() = assertTrue(contrast(PhotoGround.of(intArrayOf())) >= 7f)
}
