package com.goreecloud.dialer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.CancellationSignal
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Somebody in the widget Call someone. With [several] numbers a tap opens the keypad instead of calling. */
internal class WidgetPerson(val name: String, val number: String, val several: Boolean, val photo: Bitmap?)

/**
 * The favorites that the widget shows. Dialer writes them only while such a widget is on the home screen, in its own
 * storage, and erases them with the last widget. They stay on this phone and are left out of backups.
 */
internal class WidgetPeople(context: Context) {
    private val folder = File(context.applicationContext.filesDir, "widget")

    @Synchronized fun save(people: List<WidgetPerson>) {
        clear()
        folder.mkdirs()
        val list = JSONArray()
        people.take(MOST).forEachIndexed { index, person ->
            person.photo?.let(::small)?.let { photo -> runCatching { File(folder, "$index.jpg").outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 90, it) } } }
            list.put(JSONObject().put("name", person.name).put("number", person.number).put("several", person.several))
        }
        File(folder, LIST).writeText(list.toString())
    }

    /** Large enough for a tile on any home screen, and no larger. */
    private fun small(photo: Bitmap): Bitmap {
        val scale = 720f / maxOf(photo.width, photo.height)
        return if (scale >= 1f) photo else Bitmap.createScaledBitmap(photo, (photo.width * scale).toInt().coerceAtLeast(1), (photo.height * scale).toInt().coerceAtLeast(1), true)
    }

    /** Null while Dialer has not written anything yet. */
    @Synchronized fun read(): List<WidgetPerson>? = runCatching {
        val list = JSONArray(File(folder, LIST).takeIf { it.isFile }?.readText() ?: return null)
        (0 until list.length()).map { index ->
            val one = list.getJSONObject(index)
            WidgetPerson(one.getString("name"), one.getString("number"), one.getBoolean("several"), BitmapFactory.decodeFile(File(folder, "$index.jpg").path))
        }
    }.getOrNull()

    @Synchronized fun clear() { folder.deleteRecursively() }

    companion object { const val MOST = 4; private const val LIST = "people.json" }
}

internal sealed interface MissedState {
    data object NotAllowed : MissedState
    data object Nobody : MissedState
    /** [name] is null for a number nobody knows, and always while names are kept out of widgets. */
    class Somebody(val title: String, val at: Long, val number: String, val more: Int, val calls: Int, val name: String?, val photo: Bitmap?, val repeated: Boolean = false) : MissedState
}

/** Reads what the widgets need when Dialer itself is not open. Never on the main thread, nothing is sent anywhere. */
internal object WidgetData {
    private fun allowed(context: Context, permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** The favorites kept on the phone, in the order of their names. */
    fun phoneFavorites(context: Context): List<WidgetPerson> {
        if (!allowed(context, Manifest.permission.READ_CONTACTS)) return emptyList()
        val ids = FavoritesStore(context).all().mapNotNull { it.toLongOrNull() }.take(100)
        if (ids.isEmpty()) return emptyList()
        val rows = mutableMapOf<Long, Pair<String, MutableSet<String>>>()
        runCatching {
            context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} IN (${ids.joinToString(",")})", null, null)?.use { row ->
                while (row.moveToNext() && rows.size <= 100) {
                    val name = row.getString(1)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                    val number = PhoneMatcher.cleanNumber(row.getString(2).orEmpty()) ?: continue
                    rows.getOrPut(row.getLong(0)) { name to mutableSetOf() }.second.add(number)
                }
            }
        }
        return rows.values.sortedBy { it.first.lowercase(java.util.Locale.ROOT) }.take(WidgetPeople.MOST).map { (name, numbers) ->
            WidgetPerson(name, numbers.first(), numbers.size > 1, CallerFaces.find(context, numbers.first())?.photo)
        }
    }

    fun missed(context: Context, now: Long = System.currentTimeMillis(), named: Boolean = CallLook(context).widgetNames): MissedState {
        if (!allowed(context, Manifest.permission.READ_CALL_LOG)) return MissedState.NotAllowed
        val country = CallerFaces.country(context)
        class Row(val number: String, val type: Int, val at: Long)
        val rows = try {
            val signal = CancellationSignal()
            SnapshotCursorReader.read(context.contentResolver.query(CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.NUMBER_PRESENTATION),
                "${CallLog.Calls.DATE} > ?", arrayOf((now - (MissedFirst.DAYS + 1) * 24 * 60 * 60 * 1000).toString()), "${CallLog.Calls.DATE} DESC", signal), signal, 150) { row ->
                Row(if (row.getInt(3) == CallLog.Calls.PRESENTATION_ALLOWED) row.getString(0).orEmpty() else "", row.getInt(1), row.getLong(2))
            }.filter { it.type != CallLog.Calls.BLOCKED_TYPE && it.at <= now }
        } catch (_: RuntimeException) { return MissedState.Nobody }
        val store = LocalScreeningStore(context)
        val quiet = (store.numbers() + store.rejected()).mapNotNull { CallerNumber.key(it, country) }.toSet()
        val waiting = MissedFirst.all(rows.map { MissedFirst.Item(CallerNumber.key(it.number, country), it.type == CallLog.Calls.MISSED_TYPE, it.at) }, now, quiet)
        val first = waiting.firstOrNull() ?: return MissedState.Nobody
        val row = rows[first.index]
        val face = if (named && allowed(context, Manifest.permission.READ_CONTACTS)) runCatching { CallerFaces.find(context, row.number) }.getOrNull() else null
        val written = runCatching { android.telephony.PhoneNumberUtils.formatNumber(row.number, country?.uppercase(java.util.Locale.ROOT) ?: "") }.getOrNull() ?: row.number
        return MissedState.Somebody(MissedFirst.title(face?.name?.substringBefore(' ') ?: written, first.count), row.at, row.number, waiting.size - 1, waiting.sumOf { it.count },
            if (named) face?.name else null, face?.photo, first.count > 1)
    }

    fun namesShown(context: Context) = CallLook(context).widgetNames

    fun isPhoneApp(context: Context) = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == context.packageName
}
