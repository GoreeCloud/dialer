package com.goreecloud.dialer

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/** Bounds-check before decoding. Never fetch external URI photos. */
internal object RadicalePhoto {
    fun decode(photo: EmbeddedContactPhoto?): Bitmap? {
        photo ?: return null
        return runCatching {
            val bytes = photo.bytes
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
            if (bounds.outMimeType != photo.mime || bounds.outWidth !in 1..2048 || bounds.outHeight !in 1..2048 ||
                bounds.outWidth.toLong() * bounds.outHeight > 4_000_000) return null
            var sample = 1
            while (maxOf(bounds.outWidth,bounds.outHeight) / sample > 128) sample *= 2
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }
}
