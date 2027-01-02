package com.goreecloud.dialer

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.telecom.Call
import android.telecom.TelecomManager
import android.text.format.DateFormat
import android.widget.RemoteViews
import android.widget.Toast

/**
 * Android hands missed calls to the phone app with this message. Only Android itself may send it: the manifest asks the sender for a
 * permission that no ordinary app can have.
 */
class MissedCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION) return
        // Zero means that they were seen.
        if (intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT, 0) <= 0) { MissedNotice.clear(context); return }
        Widgets.later(this) { MissedNotice.show(context.applicationContext) }
        Widgets.refreshMissed(context)
    }
}

/** Who called and was not spoken to, with a way to call back. Made on this phone from its own call history. */
internal object MissedNotice {
    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
    private fun showing(context: Context) = runCatching { manager(context).activeNotifications.any { it.id == CallNotice.MISSED_ID } }.getOrDefault(false)

    /** Reads the call history, so never on the main thread. [again] is the one reminder. */
    fun show(context: Context, again: Boolean = false) {
        val look = CallLook(context)
        if (!look.missedNotice) return
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        var state = WidgetData.missed(context, named = true)
        // Android may still be writing the call.
        if (state is MissedState.Nobody && !again) { Thread.sleep(1500); state = WidgetData.missed(context, named = true) }
        val missed = state as? MissedState.Somebody ?: return
        CallNotice.channels(context)
        manager(context).notify(CallNotice.MISSED_ID, build(context, missed))
        if (!again && look.remindMinutes > 0) remind(context, look.remindMinutes)
    }

    fun build(context: Context, missed: MissedState.Somebody): Notification {
        val time = DateFormat.getTimeFormat(context).format(java.util.Date(missed.at))
        val detail = (if (missed.repeated) "Last at $time" else "Missed at $time") + if (missed.more > 0) ", and ${missed.more} more" else ""
        val tint = PersonTint.of(missed.name)
        val ground = missed.photo?.let(WidgetArt::beside) ?: if (tint == PersonTint.Unknown) CallNotice.GRAPHITE else tint.dark.toInt()
        val face = round(missed.photo, missed.name?.trim()?.take(1)?.uppercase(), tint, (56 * context.resources.displayMetrics.density).toInt())
        val back = PendingIntent.getActivity(context, 31, Intent(context, WidgetCallActivity::class.java).setAction("notice.back").putExtra(WidgetCallActivity.NUMBER, missed.number)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val message = PendingIntent.getActivity(context, 32, Intent(context, CallMessageActivity::class.java).setAction("notice.message").putExtra(CallMessageActivity.NUMBER, missed.number)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(context, 33, Intent(context, DialerActivity::class.java).setAction("notice.open").putExtra(DialerActivity.EXTRA_TAB, "recents")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val large = RemoteViews(context.packageName, R.layout.notice_missed).apply {
            setInt(R.id.back, "setColorFilter", ground)
            setImageViewBitmap(R.id.face, face)
            setTextViewText(R.id.title, missed.title)
            setTextViewText(R.id.detail, detail)
            setOnClickPendingIntent(R.id.call, back)
            setOnClickPendingIntent(R.id.message, message)
        }
        val small = RemoteViews(context.packageName, R.layout.notice_missed_small).apply {
            setImageViewBitmap(R.id.face, face); setTextViewText(R.id.title, missed.title); setTextViewText(R.id.detail, detail)
        }
        return Notification.Builder(context, CallNotice.MISSED)
            .setSmallIcon(R.drawable.ic_phone).setColor(ground).setGroup("missed")
            .setContentTitle(missed.title).setContentText(detail)
            .setWhen(missed.at).setShowWhen(true)
            .setStyle(Notification.DecoratedCustomViewStyle()).setCustomContentView(small).setCustomBigContentView(large).setCustomHeadsUpContentView(large)
            .setCategory(if (Build.VERSION.SDK_INT >= 31) Notification.CATEGORY_MISSED_CALL else Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(context, CallNotice.MISSED).setSmallIcon(R.drawable.ic_phone).setContentTitle(if (missed.calls == 1) "Missed call" else "${missed.calls} missed calls").build())
            .setContentIntent(open).setAutoCancel(true)
            // Swiping it away also means that it was seen.
            .setDeleteIntent(CallNotice.tell(context, CallActionReceiver.MISSED_SEEN, 34))
            .build()
    }

    private fun alarm(context: Context) = CallNotice.tell(context, CallActionReceiver.MISSED_AGAIN, 35)

    private fun remind(context: Context, minutes: Int) {
        context.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + minutes * 60_000L, alarm(context))
    }

    /** Once more, and only while nobody has looked. */
    fun again(context: Context) { if (showing(context)) show(context, again = true) }

    fun clear(context: Context) {
        manager(context).cancel(CallNotice.MISSED_ID)
        context.getSystemService(AlarmManager::class.java)?.cancel(alarm(context))
    }

    /** The page Calls is open: everything missed was seen. Android forgets its own count too. */
    fun seen(context: Context) {
        PhoneRoleActions.clearMissedCalls(context)
        clear(context)
    }

    /** A round face, or the first letter in the person's color. */
    fun round(photo: Bitmap?, letter: String?, tint: PersonTint, side: Int): Bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).also { made ->
        val canvas = Canvas(made)
        val half = side / 2f
        val small = photo?.let(CallerPhotos::thumb)?.let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
        if (small != null) canvas.drawCircle(half, half, half, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(small, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(side / small.width.toFloat(), side / small.height.toFloat()) }) }
        }) else {
            canvas.drawCircle(half, half, half, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint.light.toInt() })
            val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint.ink.toInt(); textSize = side * .44f; textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD) }
            if (!letter.isNullOrBlank()) canvas.drawText(letter, half, half - (pen.ascent() + pen.descent()) / 2, pen)
            else {
                canvas.save(); canvas.clipPath(android.graphics.Path().apply { addCircle(half, half, half, android.graphics.Path.Direction.CW) })
                pen.color = Color.rgb(0x6A, 0x74, 0x76)
                canvas.drawCircle(half, side * .38f, side * .17f, pen); canvas.drawCircle(half, side * .98f, side * .36f, pen); canvas.restore()
            }
        }
    }
}

/**
 * Opens the messaging app for somebody who calls or called. It never writes or sends anything. A call that still rings is declined
 * first, as the button says. Only Dialer itself can open this.
 */
class CallMessageActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val call = CallSession.callForToken(intent.getStringExtra(CallActionReceiver.EXTRA_CALL_TOKEN))
        val number = (call?.details?.takeIf { it.handlePresentation == TelecomManager.PRESENTATION_ALLOWED }?.handle?.schemeSpecificPart ?: intent.getStringExtra(NUMBER))?.let(PhoneMatcher::cleanNumber)
        if (state == null && number != null) {
            if (call?.state == Call.STATE_RINGING) call.reject(false, null)
            try { startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: RuntimeException) { Toast.makeText(this, "No messaging app is available.", Toast.LENGTH_LONG).show() }
        }
        finish()
    }
    companion object { const val NUMBER = "number" }
}
