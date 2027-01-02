package com.goreecloud.dialer

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.View
import android.widget.RemoteViews
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** The favorites as faces. One tap calls. */
class PeopleWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.later(this) { ids.forEach { Widgets.people(context, manager, it) } }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = Widgets.later(this) { Widgets.people(context, manager, id) }
    override fun onDisabled(context: Context) = Widgets.later(this) { WidgetPeople(context).clear() }
}

/** Who called and was not spoken to since, as on top of the page Calls. */
class MissedWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.later(this) { ids.forEach { Widgets.missed(context, manager, it) } }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = Widgets.later(this) { Widgets.missed(context, manager, id) }
}

/**
 * Starts the call that was tapped on a widget. Only Dialer itself can open it. The number is checked again, and unless Dialer is
 * the phone app and may call, it only fills the keypad, where the person decides.
 */
class WidgetCallActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val number = intent.getStringExtra(NUMBER)?.let(PhoneMatcher::cleanNumber)
        if (state == null && number != null) {
            val uri = Uri.fromParts("tel", number, null)
            val direct = !intent.getBooleanExtra(ASK, false) && WidgetData.isPhoneApp(this) && checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
            val calling = direct && try { getSystemService(TelecomManager::class.java)?.placeCall(uri, Bundle()) != null } catch (_: SecurityException) { false }
            if (!calling) startActivity(Intent(Intent.ACTION_DIAL, uri).setClass(this, DialerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }
    companion object { const val NUMBER = "number"; const val ASK = "ask" }
}

internal object Widgets {
    private val worker: ExecutorService = Executors.newSingleThreadExecutor()

    fun later(receiver: BroadcastReceiver, work: () -> Unit) {
        val pending = receiver.goAsync()
        worker.execute { try { runCatching(work) } finally { pending.finish() } }
    }

    private fun placed(context: Context, kind: Class<*>): IntArray =
        runCatching { AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, kind)) }.getOrNull() ?: intArrayOf()

    fun showsPeople(context: Context): Boolean = placed(context, PeopleWidget::class.java).isNotEmpty()

    /** After the favorites changed. Null keeps what is saved and only draws again. */
    fun refreshPeople(context: Context, people: List<() -> WidgetPerson>?) {
        val app = context.applicationContext
        val ids = placed(app, PeopleWidget::class.java)
        if (ids.isEmpty()) return
        worker.execute { runCatching {
            if (people != null) WidgetPeople(app).save(people.map { it() })
            ids.forEach { people(app, AppWidgetManager.getInstance(app), it) }
        } }
    }

    /** After a call, or when Dialer was opened. [wait] leaves Android time to write its call history. */
    fun refreshMissed(context: Context, wait: Long = 0) {
        val app = context.applicationContext
        if (placed(app, MissedWidget::class.java).isEmpty()) return
        val work = Runnable { worker.execute { runCatching { placed(app, MissedWidget::class.java).forEach { missed(app, AppWidgetManager.getInstance(app), it) } } } }
        if (wait == 0L) work.run() else android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(work, wait)
    }

    // What a widget shows

    /** Its size in dp as it stands now, held upright. */
    private fun size(manager: AppWidgetManager, id: Int): Pair<Int, Int> {
        val options = manager.getAppWidgetOptions(id)
        val wide = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 320
        val high = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 150
        return wide.coerceIn(90, 700) to high.coerceIn(60, 420)
    }

    fun people(context: Context, manager: AppWidgetManager, id: Int) {
        val (wide, high) = size(manager, id)
        val saved = WidgetPeople(context).read() ?: WidgetData.phoneFavorites(context).also { WidgetPeople(context).save(it) }
        manager.updateAppWidget(id, peopleView(context, saved, WidgetData.namesShown(context), wide, high))
    }

    fun peopleView(context: Context, people: List<WidgetPerson>, named: Boolean, wide: Int, high: Int): RemoteViews {
        if (people.isEmpty()) return note(context, R.drawable.widget_amber, R.drawable.ui_star, 0xFF8A5300.toInt(), 0xFF2B1C00.toInt(), 0xFF2B1C00.toInt(), "Pick favorites", "In Dialer", open(context, "contacts"))
        val shown = people.take((wide / 82).coerceIn(1, WidgetPeople.MOST))
        val density = context.resources.displayMetrics.density
        val width = ((wide - 3 * (shown.size - 1)) * density / shown.size).toInt().coerceAtLeast(1)
        val views = RemoteViews(context.packageName, R.layout.widget_people)
        // A home screen keeps the old tiles when it refreshes a widget. Without this, each refresh would add four more.
        views.removeAllViews(android.R.id.background)
        shown.forEachIndexed { index, person ->
            // Hidden favorites must not show a face, initial or name-derived color: only a figure and their place in the row.
            val tint = if (named) PersonTint.of(person.name) else PersonTint.Unknown
            val photo = if (named) person.photo else null
            val tile = RemoteViews(context.packageName, R.layout.widget_person)
            val height = (high * density).toInt()
            val round = 28 * density
            val first = index == 0
            val last = index == shown.lastIndex
            val art = if (named) WidgetArt.tile(photo, person.name.trim().take(1).uppercase(), tint, width, height, round, first, last)
                else WidgetArt.somebody(width, height, round, first, last)
            tile.setImageViewBitmap(R.id.art, art)
            tile.setTextViewText(R.id.name, if (named) person.name.substringBefore(' ') else "${index + 1}")
            tile.setTextViewTextSize(R.id.name, android.util.TypedValue.COMPLEX_UNIT_SP, if (named) 15f else 17f)
            tile.setTextColor(R.id.name, if (photo != null || !named) Color.WHITE else tint.ink.toInt())
            tile.setContentDescription(R.id.person, if (named) "Call ${person.name}" else "Show favorite ${index + 1} in Dialer")
            // Nobody should call someone whose name they cannot see: a hidden favorite comes up on the keypad first.
            tile.setOnClickPendingIntent(R.id.person, call(context, person.number, person.several || !named, "person$index"))
            views.addView(android.R.id.background, tile)
        }
        return views
    }

    fun missed(context: Context, manager: AppWidgetManager, id: Int) {
        val (wide, high) = size(manager, id)
        manager.updateAppWidget(id, missedView(context, WidgetData.missed(context), WidgetData.namesShown(context), wide, high))
    }

    fun missedView(context: Context, state: MissedState, named: Boolean, wide: Int, high: Int): RemoteViews {
        fun color(id: Int) = context.getColor(id)
        return when (state) {
            MissedState.NotAllowed -> note(context, R.drawable.widget_field, R.drawable.call_lock, color(R.color.widget_soft), color(R.color.widget_text), color(R.color.widget_soft),
                "Not allowed yet", "Tap to set it up", open(context, "recents"), themed = true)
            MissedState.Nobody -> note(context, R.drawable.widget_teal, R.drawable.ui_check, 0xFF8BE7F1.toInt(), Color.WHITE, 0xFFD6F1F4.toInt(), "All caught up", "No missed calls", open(context, "recents"))
            is MissedState.Somebody -> if (!named || wide < 190 || high < 110) note(context, R.drawable.widget_plain, R.drawable.ui_phone_missed, color(R.color.widget_brand), color(R.color.widget_text), color(R.color.widget_soft),
                if (state.calls == 1) "1 missed call" else "${state.calls} missed calls", if (named) "Tap to see who" else "Names are hidden", open(context, "recents"), themed = true)
            else somebody(context, state, wide, high)
        }
    }

    private fun somebody(context: Context, state: MissedState.Somebody, wide: Int, high: Int): RemoteViews {
        val density = context.resources.displayMetrics.density
        val tint = PersonTint.of(state.name)
        val photo = state.photo?.takeIf { wide >= 250 }
        val unknown = tint == PersonTint.Unknown
        val ink = if (photo != null || unknown) Color.WHITE else tint.ink.toInt()
        val at = java.util.Date(state.at)
        val time = DateFormat.getTimeFormat(context).format(at)
        return RemoteViews(context.packageName, R.layout.widget_missed).apply {
            setImageViewBitmap(R.id.art, WidgetArt.missed(photo, state.name?.trim()?.take(1)?.uppercase(), tint, (wide * density).toInt(), (high * density).toInt(), 28 * density))
            setTextViewText(R.id.title, if (photo != null) state.title.replaceFirst(" called", "\ncalled") else state.title)
            setTextViewText(R.id.detail, if (DateUtils.isToday(state.at)) "Missed at $time" else "Missed yesterday at $time".takeIf { DateUtils.isToday(state.at + DateUtils.DAY_IN_MILLIS) } ?: "Missed ${DateFormat.getMediumDateFormat(context).format(at)}")
            setTextViewText(R.id.more, if (state.more > 0) "${state.more} more" else "")
            for (id in listOf(R.id.title, R.id.detail, R.id.more)) setTextColor(id, ink)
            setViewVisibility(R.id.detail, if (high < 130) View.GONE else View.VISIBLE)
            setContentDescription(R.id.call, "Call ${state.name ?: state.number} back")
            setOnClickPendingIntent(R.id.call, call(context, state.number, false, "back"))
            setOnClickPendingIntent(android.R.id.background, open(context, "recents"))
        }
    }

    /** [themed] colors come from the phone's light or dark look, and change with it. */
    private fun note(context: Context, back: Int, icon: Int, iconColor: Int, text: Int, soft: Int, title: String, detail: String, tap: PendingIntent, themed: Boolean = false) =
        RemoteViews(context.packageName, R.layout.widget_note).apply {
            setInt(android.R.id.background, "setBackgroundResource", back)
            setImageViewResource(R.id.icon, icon)
            setInt(R.id.icon, "setColorFilter", iconColor)
            setTextViewText(R.id.title, title); setTextViewText(R.id.detail, detail)
            setTextColor(R.id.title, text); setTextColor(R.id.detail, soft)
            if (themed && android.os.Build.VERSION.SDK_INT >= 31) {
                setColor(R.id.title, "setTextColor", R.color.widget_text); setColor(R.id.detail, "setTextColor", R.color.widget_soft)
                setColor(R.id.icon, "setColorFilter", if (icon == R.drawable.call_lock) R.color.widget_soft else R.color.widget_brand)
            }
            setOnClickPendingIntent(android.R.id.background, tap)
        }

    private fun open(context: Context, tab: String): PendingIntent = PendingIntent.getActivity(context, 0,
        Intent(context, DialerActivity::class.java).setAction("widget.$tab").putExtra(DialerActivity.EXTRA_TAB, tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun call(context: Context, number: String, ask: Boolean, place: String): PendingIntent = PendingIntent.getActivity(context, 0,
        Intent(context, WidgetCallActivity::class.java).setAction("widget.$place").putExtra(WidgetCallActivity.NUMBER, number).putExtra(WidgetCallActivity.ASK, ask)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

/** The pictures in the widgets. A launcher can only show ready pictures, so photo, shade and round corners are drawn here. */
internal object WidgetArt {
    private const val NIGHT = 0x04141A
    const val SOMEBODY = 0xFF064D58.toInt()
    const val FIGURE = 0xFF11707F.toInt()
    private fun night(alpha: Float) = (alpha * 255).toInt() shl 24 or NIGHT

    private fun draw(width: Int, height: Int, left: Float, right: Float, paint: Canvas.() -> Unit): Bitmap =
        Bitmap.createBitmap(width.coerceIn(1, 2400), height.coerceIn(1, 1600), Bitmap.Config.ARGB_8888).also { bitmap ->
            Canvas(bitmap).apply {
                clipPath(Path().apply { addRoundRect(RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()), floatArrayOf(left, left, right, right, right, right, left, left), Path.Direction.CW) })
                paint()
            }
        }

    /** Fills [into] with the photo. The face is in the upper part, so less is cut there. */
    private fun Canvas.photo(photo: Bitmap, into: RectF, upper: Float) {
        val scale = maxOf(into.width() / photo.width, into.height() / photo.height)
        save(); clipRect(into)
        drawBitmap(photo, Matrix().apply { setScale(scale, scale); postTranslate(into.left + (into.width() - photo.width * scale) / 2, into.top + (into.height() - photo.height * scale) * upper) },
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        restore()
    }

    private fun Canvas.letter(letter: String?, ink: Long, middle: Float) {
        if (letter.isNullOrBlank()) return
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.toInt(); alpha = 31; typeface = Typeface.create("sans-serif", Typeface.BOLD); textSize = height * 1.15f; textAlign = Paint.Align.CENTER }
        drawText(letter, middle, height / 2f - (pen.ascent() + pen.descent()) / 2, pen)
    }

    fun tile(photo: Bitmap?, initial: String, tint: PersonTint, width: Int, height: Int, round: Float, first: Boolean, last: Boolean): Bitmap =
        draw(width, height, if (first) round else 0f, if (last) round else 0f) {
            val all = RectF(0f, 0f, this.width.toFloat(), this.height.toFloat())
            if (photo == null) { drawColor(tint.light.toInt()); letter(initial, tint.ink, all.width() * .56f) }
            else {
                photo(photo, all, .3f)
                drawRect(all, Paint().apply { shader = LinearGradient(0f, all.height() * .54f, 0f, all.height(), intArrayOf(night(0f), night(.66f), night(.86f)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP) })
            }
        }

    /** Somebody, and not who: the figure of Dialer, the same for everybody. Drawn for this widget, approved January 1, 2027. */
    fun somebody(width: Int, height: Int, round: Float, first: Boolean, last: Boolean): Bitmap =
        draw(width, height, if (first) round else 0f, if (last) round else 0f) {
            val wide = this.width.toFloat(); val high = this.height.toFloat()
            // The drawing is 90 wide and 150 high. In a tall tile the figure stands on its lower edge.
            val unit = minOf(wide / 90f, high / 110f)
            val body = minOf(high, 150f * unit)
            val top = high - body; val middle = wide / 2
            val figure = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = FIGURE }
            drawColor(SOMEBODY)
            drawCircle(middle, top + body * .36f, 21f * unit, figure)
            drawPath(Path().apply {
                moveTo(middle - 48f * unit, high)
                cubicTo(middle - 48f * unit, top + body * .72f, middle - 27f * unit, top + body * .58f, middle, top + body * .58f)
                cubicTo(middle + 27f * unit, top + body * .58f, middle + 48f * unit, top + body * .72f, middle + 48f * unit, high)
                close()
            }, figure)
        }

    fun missed(photo: Bitmap?, initial: String?, tint: PersonTint, width: Int, height: Int, round: Float): Bitmap = draw(width, height, round, round) {
        val wide = this.width.toFloat(); val high = this.height.toFloat()
        if (photo == null) {
            if (tint != PersonTint.Unknown) { drawColor(tint.light.toInt()); letter(initial, tint.ink, wide * .84f) }
            else {
                drawColor(0xFF2B3436.toInt())
                val figure = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3A474A.toInt() }
                drawCircle(wide * .84f, high * .4f, high * .21f, figure); drawCircle(wide * .84f, high * 1.17f, high * .48f, figure)
            }
            return@draw
        }
        val ground = beside(photo)
        drawColor(ground)
        photo(photo, RectF(wide * .5f, 0f, wide, high), .25f)
        val clear = ground and 0xFFFFFF
        drawRect(0f, 0f, wide, high, Paint().apply { shader = LinearGradient(0f, 0f, wide, 0f, intArrayOf(ground, ground, clear), floatArrayOf(0f, .54f, .8f), Shader.TileMode.CLAMP) })
    }

    /** The dark color of the photo itself, as on the page Calls. */
    fun beside(photo: Bitmap): Int = runCatching {
        val soft = if (photo.config == Bitmap.Config.HARDWARE) photo.copy(Bitmap.Config.ARGB_8888, false) else photo
        val tiny = Bitmap.createScaledBitmap(soft, 12, 12, true)
        // Beside the face, in the middle of the photo: that is where the color continues.
        IntArray(24).also { around -> for (row in 0 until 6) { tiny.getPixels(around, row * 4, 2, 0, 4 + row, 2, 1); tiny.getPixels(around, row * 4 + 2, 2, 10, 4 + row, 2, 1) } }.let(PhotoGround::of)
    }.getOrDefault(PhotoGround.of(intArrayOf())).toInt()
}
