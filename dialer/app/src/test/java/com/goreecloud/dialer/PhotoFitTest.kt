package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class PhotoFitTest {
    @Test fun aTallPhotoCoversTheWholeScreen() {
        val place = PhotoFit.place(1080, 2400, 1080f, 2400f)
        assertEquals(1f, place.scale, .001f)
        val taller = PhotoFit.place(1000, 3000, 1080f, 2400f)
        assertEquals(1080f, taller.width, 1f)
        assertTrue(taller.height >= 2400f)
    }
    @Test fun aPhoneCameraPortraitCoversIt() {
        val place = PhotoFit.place(3000, 4000, 1080f, 2400f)
        assertTrue(place.width >= 1080f && place.height >= 2399f)
        assertTrue(place.left <= 0f)
    }
    @Test fun aSquarePhotoKeepsTheFaceAndFillsTheWidth() {
        val place = PhotoFit.place(720, 720, 1080f, 2400f)
        assertEquals(1803.6f, place.width, 1f)
        assertEquals(-361.8f, place.left, 1f)
        assertTrue(place.height > 2400f * .7f)
    }
    @Test fun neverLoadsFewerPixelsThanTheScreenShowsWhenTheyExist() {
        for ((w, h) in listOf(720 to 720, 1080 to 2400, 3000 to 4000, 4000 to 3000, 6000 to 8000)) {
            val sample = PhotoFit.sample(w, h, 1080, 2400, 12_000_000L)
            val drawn = PhotoFit.place(w, h, 1080f, 2400f)
            if (drawn.width <= w) assertTrue("$w x $h", w / sample >= drawn.width - 1)
            else assertEquals(1, sample)
        }
    }
    @Test fun memoryStaysBounded() {
        for ((w, h) in listOf(12000 to 12000, 12000 to 400, 400 to 12000)) {
            val sample = PhotoFit.sample(w, h, 1440, 3200, 12_000_000L)
            assertTrue((w / sample).toLong() * (h / sample) <= 12_000_000L)
        }
    }
}
