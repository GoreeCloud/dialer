package com.goreecloud.dialer

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import android.util.DisplayMetrics
import android.view.Display
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Who is on a live call, with the sharpest photo this phone has. */
internal class CallerFace(val name: String?, val label: String?, val photo: Bitmap?) {
    val image: ImageBitmap? by lazy { photo?.asImageBitmap() }
    /** The dark color of the photo itself. */
    val ground: Long by lazy { if (photo == null) 0xFF1C2628L else WidgetArt.beside(photo).toLong() and 0xFFFFFFFFL }
}

/**
 * Looks up one number when a call arrives. Kept in memory for live calls only, keyed by the call's
 * token, and dropped when the call ends. No network, no log, nothing written.
 */
internal object CallerFaces {
    private val main = Handler(Looper.getMainLooper())
    private val worker = BoundedProviderWorker()
    private val faces = mutableMapOf<String, CallerFace>()
    private val asked = mutableSetOf<String>()

    fun face(token: String?): CallerFace? = token?.let { faces[it] }

    fun retain(tokens: Set<String>) {
        faces.keys.retainAll(tokens)
        asked.retainAll { it.substringBefore('/') in tokens }
    }

    /** Asks the phone's own contacts once for each call. Main thread. */
    fun request(context: Context, token: String, number: String) {
        val app = context.applicationContext
        if (app.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return
        if (SpeedDialPolicy.number(number) == null) return
        val job = "$token/phone"
        if (!asked.add(job)) return
        val accepted = worker.post {
            val found = runCatching { find(app, number) }.getOrNull()
            main.post { if (job in asked && found != null) keep(token, found) }
        }
        if (!accepted) asked.remove(job)
    }

    /** Adds what the family address book knows. The larger photo wins, the phone's own name stays. */
    fun offer(context: Context, token: String, name: String, photo: EmbeddedContactPhoto?) {
        val app = context.applicationContext
        val job = "$token/book"
        if (!asked.add(job)) return
        val accepted = worker.post {
            val bitmap = photo?.let { CallerPhotos.decode(app, it.bytes, it.mime) }
            main.post { if (job in asked) keep(token, CallerFace(name, null, bitmap)) }
        }
        if (!accepted) asked.remove(job)
    }

    private fun keep(token: String, found: CallerFace) {
        val before = faces[token]
        fun size(face: CallerFace?) = face?.photo?.let { it.width.toLong() * it.height } ?: 0L
        val phoneFirst = if (before?.label != null) before else if (found.label != null) found else before ?: found
        faces[token] = CallerFace(phoneFirst.name ?: found.name, phoneFirst.label,
            if (size(found) > size(before)) found.photo else before?.photo)
        CallSession.changed()
    }

    fun country(context: Context): String? {
        val phone = context.getSystemService(TelephonyManager::class.java) ?: return null
        return runCatching { phone.networkCountryIso.orEmpty().ifBlank { phone.simCountryIso.orEmpty() } }
            .getOrNull()?.takeIf { it.length == 2 }
    }

    /** One read of the phone's contacts. Never on the main thread. */
    fun find(context: Context, number: String): CallerFace? {
        val country = country(context)
        val key = CallerNumber.key(number, country) ?: return null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val people = mutableListOf<Triple<Long, String, String?>>()
        context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.CONTACT_ID,
            ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.NUMBER,
            ContactsContract.PhoneLookup.TYPE, ContactsContract.PhoneLookup.LABEL), null, null, null)?.use { rows ->
            while (rows.moveToNext() && people.size < 20) {
                val name = rows.getString(1)?.trim()?.takeIf { it.isNotBlank() && it.length <= 200 } ?: continue
                // Android also returns similar numbers. Only the same number counts.
                if (CallerNumber.key(rows.getString(2).orEmpty(), country) != key) continue
                val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(context.resources, rows.getInt(3), rows.getString(4))
                people.add(Triple(rows.getLong(0), name, label?.toString()?.take(40)))
            }
        }
        // Two different people with one number: show the number, not a guess.
        val name = people.map { it.second }.distinct().singleOrNull() ?: return null
        val photo = people.map { it.first }.distinct().take(3).mapNotNull { id ->
            runCatching {
                ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver,
                    ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), true)
                    ?.use { CallerPhotos.read(it) }?.let { CallerPhotos.decode(context, it, null) }
            }.getOrNull()
        }.maxByOrNull { it.width.toLong() * it.height }
        return CallerFace(name, people.first().third ?: "", photo)
    }
}

/** Bounded decoding at the size of this screen, never enlarged. */
internal object CallerPhotos {
    private const val MAX_BYTES = 12 * 1024 * 1024
    private const val MAX_SIDE = 12_000
    private const val MAX_PIXELS = 12_000_000L

    fun read(stream: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            if (out.size() + count > MAX_BYTES) return null
            out.write(buffer, 0, count)
        }
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }

    fun decode(context: Context, bytes: ByteArray, mime: String?): Bitmap? {
        return try { decodeChecked(context, bytes, mime) } catch (_: RuntimeException) { null } catch (_: OutOfMemoryError) { null }
    }

    private fun decodeChecked(context: Context, bytes: ByteArray, mime: String?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..MAX_SIDE || bounds.outHeight !in 1..MAX_SIDE) return null
        if (mime != null && bounds.outMimeType != mime) return null
        val (width, height) = screen(context)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = PhotoFit.sample(bounds.outWidth, bounds.outHeight, width, height, MAX_PIXELS)
        })
    }

    /** A small square from the upper middle, where the face is. */
    fun thumb(photo: Bitmap): Bitmap? = runCatching {
        val side = minOf(photo.width, photo.height)
        val top = ((photo.height - side) * 0.2f).toInt()
        val square = Bitmap.createBitmap(photo, (photo.width - side) / 2, top, side, side)
        if (side <= 256) square else Bitmap.createScaledBitmap(square, 256, 256, true)
    }.getOrNull()

    private fun screen(context: Context): Pair<Int, Int> {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.getRealMetrics(metrics)
        val a = metrics.widthPixels.takeIf { it > 0 } ?: 1080
        val b = metrics.heightPixels.takeIf { it > 0 } ?: 2400
        return minOf(a, b) to maxOf(a, b)
    }
}
