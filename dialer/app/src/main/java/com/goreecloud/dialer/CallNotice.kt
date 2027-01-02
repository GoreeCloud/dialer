package com.goreecloud.dialer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews

/** What the notification of a call says. It carries no number: a banner can be read by anybody near the phone. */
internal class CallNotice(val ringing: Boolean, val name: String?, val detail: String, val thumb: Bitmap?,
    /** The dark color of the photo, or of the person. Android uses it for the whole notification. */
    val ground: Int,
    val connectedAt: Long, val extra: List<Notification.Action>,
    /** On, off, or null when there is no such button. */
    val muted: Boolean?, val speaker: Boolean?, val mute: PendingIntent?, val loud: PendingIntent?,
    val open: PendingIntent, val decline: PendingIntent, val answer: PendingIntent, val end: PendingIntent) {

    /**
     * [foreground] says that a service of the phone app shows this notification. Only then does Android color it completely, and
     * give a running call the style of a call. [covered] is set when the call screen is open, so no banner is needed.
     */
    fun build(context: Context, foreground: Boolean, fullScreen: Boolean, covered: Boolean): Notification {
        val title = name ?: if (ringing) "Incoming phone call" else "Phone call"
        val builder = Notification.Builder(context, if (covered || !ringing) OPENED else CALLS)
            .setSmallIcon(R.drawable.ic_phone)
            .setColor(ground).setColorized(true)
            // Of its own, or Android bundles it with a missed call and hides its buttons.
            .setGroup("call")
            .setContentTitle(title)
            .setContentText(detail)
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setContentIntent(open)
            .setPublicVersion(Notification.Builder(context, CALLS).setSmallIcon(R.drawable.ic_phone).setContentTitle("Phone call").setVisibility(Notification.VISIBILITY_PUBLIC).build())
        if (!ringing && foreground) builder.setShowWhen(false) else if (!ringing && connectedAt > 0) builder.setWhen(connectedAt).setShowWhen(true).setUsesChronometer(true)
        thumb?.let { builder.setLargeIcon(it) }
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (Build.VERSION.SDK_INT >= 31 && CallPresentation.systemCallStyle(Build.VERSION.SDK_INT, ringing, fullScreen, foreground)) {
            val person = Person.Builder().setName(name ?: "Phone call").setImportant(true).apply { thumb?.let { setIcon(Icon.createWithBitmap(it)) } }.build()
            builder.setStyle(Notification.CallStyle.forIncomingCall(person, decline, answer).setAnswerButtonColorHint(ANSWER).setDeclineButtonColorHint(DECLINE))
        } else if (ringing) {
            builder.addAction(action(context, R.drawable.call_phone_down, "Decline", decline))
            builder.addAction(action(context, R.drawable.call_phone_fill, "Answer", answer))
        } else if (foreground) {
            // Without the color of the service these white words could stand on a white notification.
            builder.setStyle(Notification.DecoratedCustomViewStyle()).setLargeIcon(null as Icon?)
                .setCustomContentView(running(context, title, R.layout.notice_call_small)).setCustomBigContentView(running(context, title, R.layout.notice_call))
        } else {
            builder.addAction(action(context, R.drawable.call_phone_down, "End call", end))
            if (muted != null && mute != null) builder.addAction(action(context, R.drawable.call_mic, if (muted) "Unmute" else "Mute", mute))
        }
        // Android shows three buttons at most.
        if (ringing) extra.take(1).forEach(builder::addAction)
        if (ringing && fullScreen && !covered) builder.setFullScreenIntent(open, true)
        return builder.build()
    }

    /** What stands in the notification of a running call, in both heights. */
    private fun running(context: Context, title: String, layout: Int): RemoteViews = RemoteViews(context.packageName, layout).apply {
        setImageViewBitmap(R.id.face, thumb ?: MissedNotice.round(null, name?.trim()?.take(1)?.uppercase(), PersonTint.of(name), (48 * context.resources.displayMetrics.density).toInt()))
        setTextViewText(R.id.title, title)
        val counts = connectedAt > 0
        setViewVisibility(R.id.time, if (counts) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.detail, if (counts) View.GONE else View.VISIBLE)
        if (counts) setChronometer(R.id.time, SystemClock.elapsedRealtime() - (System.currentTimeMillis() - connectedAt).coerceAtLeast(0), null, true) else setTextViewText(R.id.detail, detail)
        setOnClickPendingIntent(R.id.call, end)
        if (layout != R.layout.notice_call) return@apply
        fun toggle(button: Int, icon: Int, words: Int, on: Boolean?, symbol: Int, spoken: String, press: PendingIntent?) {
            setViewVisibility(button, if (on != null && press != null) View.VISIBLE else View.GONE)
            if (on == null || press == null) return
            val ink = if (on) 0xFF0C2024.toInt() else 0xFFFFFFFF.toInt()
            setInt(button, "setBackgroundResource", if (on) R.drawable.notice_white else R.drawable.notice_clear)
            setImageViewResource(icon, symbol); setInt(icon, "setColorFilter", ink); setTextColor(words, ink)
            setContentDescription(button, spoken); setOnClickPendingIntent(button, press)
        }
        toggle(R.id.mute, R.id.mute_icon, R.id.mute_text, muted, if (muted == true) R.drawable.call_mic_off else R.drawable.call_mic, if (muted == true) "Unmute" else "Mute", mute)
        toggle(R.id.speaker, R.id.speaker_icon, R.id.speaker_text, speaker, R.drawable.call_volume, if (speaker == true) "Speaker off" else "Speaker", loud)
    }

    companion object {
        const val CALLS = "calls"
        private const val OPENED = "calls_opened"
        const val MISSED = "missed"
        const val CALL_ID = 3001
        const val TRY_ID = 3002
        const val MISSED_ID = 3003
        const val TEAL = 0xFF064D58.toInt()
        const val GRAPHITE = 0xFF2B3436.toInt()
        private const val ANSWER = 0xFF147A48.toInt()
        private const val DECLINE = 0xFFC62D24.toInt()

        fun action(context: Context, icon: Int, title: String, intent: PendingIntent): Notification.Action =
            Notification.Action.Builder(Icon.createWithResource(context, icon), title, intent).build()

        /** A button of words alone. With a symbol beside them Android would cut the words off. */
        fun words(title: String, intent: PendingIntent): Notification.Action = Notification.Action.Builder(null as Icon?, title, intent).build()

        fun channels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CALLS, "Telephone calls", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Incoming and active phone calls"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setSound(null, null) // Telecom/system owns call ringing.
            })
            manager.createNotificationChannel(NotificationChannel(OPENED, "Calls in progress", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A running call, and a call that already fills the screen. Never a banner or a sound"
                setSound(null, null); enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            })
            manager.createNotificationChannel(NotificationChannel(MISSED, "Missed calls", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Who called while you were busy"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            })
        }

        /** An action on one call, bound to that call by [token]. */
        fun tell(context: Context, action: String, code: Int, token: String = "none"): PendingIntent = PendingIntent.getBroadcast(context, code,
            Intent(context, CallActionReceiver::class.java).setAction(action)
                // Intent extras do not participate in PendingIntent identity; data does.
                .setData(Uri.parse("goreecloud-dialer://call-action/$token/$code"))
                .putExtra(CallActionReceiver.EXTRA_CALL_TOKEN, token),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        fun openCall(context: Context): PendingIntent = PendingIntent.getActivity(context, 0,
            Intent(context, DialerActivity::class.java).putExtra(DialerActivity.EXTRA_CALL_SCREEN, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

/** Shows the banner of a call that does not exist, for 20 seconds. Started only by "Try it with a test call". */
class TryCallService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        CallNotice.channels(this)
        val done = CallNotice.tell(this, CallActionReceiver.TRY_DONE, 21)
        val extra = when (CallLook(this).extraButton) {
            ExtraButton.Message -> listOf(CallNotice.words("Message", done))
            ExtraButton.Silence -> listOf(CallNotice.words("Silence", done))
            ExtraButton.None -> emptyList()
        }
        val open = PendingIntent.getActivity(this, 22, Intent(this, DialerActivity::class.java).setAction("try").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notice = CallNotice(true, "Test call", "Nobody is calling", null, CallNotice.TEAL, 0, extra, null, null, null, null, open, done, done, done)
        // Exactly like a real call, or Android shows only a small sign beside the clock.
        val fullScreen = Build.VERSION.SDK_INT < 34 || getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        val shown = runCatching {
            val built = notice.build(this, foreground = true, fullScreen = fullScreen, covered = false)
            if (Build.VERSION.SDK_INT >= 29) startForeground(CallNotice.TRY_ID, built, ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL) else startForeground(CallNotice.TRY_ID, built)
        }.isSuccess
        // Android lets only the phone app do that. Any other time the same words come without the color.
        if (!shown) {
            getSystemService(NotificationManager::class.java).notify(CallNotice.TRY_ID, notice.build(this, foreground = false, fullScreen = fullScreen, covered = false))
            handler.postDelayed({ getSystemService(NotificationManager::class.java).cancel(CallNotice.TRY_ID) }, SECONDS * 1000)
        }
        handler.postDelayed({ stopSelf() }, SECONDS * 1000)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).cancel(CallNotice.TRY_ID)
        super.onDestroy()
    }

    private companion object { const val SECONDS = 20L }
}
