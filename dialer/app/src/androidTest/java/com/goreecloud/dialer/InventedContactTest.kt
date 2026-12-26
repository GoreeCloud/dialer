package com.goreecloud.dialer

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Saves one invented contact with a drawn face, then looks it up the way a call does. It writes to
 * the contacts of the device, so it runs only when the CI script asks for it, and only on an emulator.
 */
@RunWith(AndroidJUnit4::class)
class InventedContactTest {
    @Test fun aCallFindsTheContactAndItsLargePhoto() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("people") == "invented")
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        assertTrue("Emulator only", Build.HARDWARE in setOf("ranchu", "goldfish"))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val face = instrumentation.context.assets.open("nora.jpg").use { it.readBytes() }

        instrumentation.uiAutomation.adoptShellPermissionIdentity(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        try {
            val resolver = context.contentResolver
            val raw = ContentUris.parseId(requireNotNull(resolver.insert(ContactsContract.RawContacts.CONTENT_URI, ContentValues().apply {
                putNull(ContactsContract.RawContacts.ACCOUNT_TYPE); putNull(ContactsContract.RawContacts.ACCOUNT_NAME)
            })))
            fun data(kind: String, vararg values: Pair<String, Any>) = resolver.insert(ContactsContract.Data.CONTENT_URI, ContentValues().apply {
                put(ContactsContract.Data.RAW_CONTACT_ID, raw)
                put(ContactsContract.Data.MIMETYPE, kind)
                values.forEach { (key, value) -> if (value is Int) put(key, value) else put(key, value.toString()) }
            })
            data(ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE, ContactsContract.Data.DATA1 to "Nora Field")
            data(ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, ContactsContract.Data.DATA1 to "(312) 555-0142",
                ContactsContract.Data.DATA2 to ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
            val photo = Uri.withAppendedPath(ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, raw),
                ContactsContract.RawContacts.DisplayPhoto.CONTENT_DIRECTORY)
            requireNotNull(resolver.openAssetFileDescriptor(photo, "rw")).use { file -> file.createOutputStream().use { it.write(face) } }
        } finally { instrumentation.uiAutomation.dropShellPermissionIdentity() }

        // Android stores the photo in the background.
        var found: CallerFace? = null
        for (attempt in 1..20) {
            val token = "test-$attempt"
            instrumentation.runOnMainSync { CallerFaces.request(context, token, "+13125550142") }
            for (wait in 1..10) {
                Thread.sleep(100)
                instrumentation.runOnMainSync { found = CallerFaces.face(token) }
                if (found != null) break
            }
            if (found?.photo != null) break
            Thread.sleep(500)
        }
        instrumentation.runOnMainSync { CallerFaces.retain(emptySet()) }
        val shown = requireNotNull(found) { "The contact was not found by its number" }
        assertEquals("Nora Field", shown.name)
        val size = requireNotNull(shown.photo) { "The contact's photo was not found" }
        android.util.Log.i("DialerTest", "Photo from Android: ${size.width} x ${size.height}")
        assertTrue("${size.width} x ${size.height}", maxOf(size.width, size.height) > 384)
    }
}
