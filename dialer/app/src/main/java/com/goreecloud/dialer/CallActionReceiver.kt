package com.goreecloud.dialer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.Call
import android.telecom.TelecomManager
import android.telecom.VideoProfile

/** Only explicit, non-exported notification actions reach this receiver. */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            TRY_DONE -> { context.stopService(Intent(context, TryCallService::class.java)); return }
            MISSED_SEEN -> { MissedNotice.clear(context); return }
            MISSED_AGAIN -> { Widgets.later(this) { MissedNotice.again(context.applicationContext) }; return }
        }
        // PendingIntent identity is bound to a per-call token; ignore stale actions.
        val call = CallSession.callForToken(intent.getStringExtra(EXTRA_CALL_TOKEN)) ?: return
        when (intent.action) {
            ANSWER -> if (call.state == Call.STATE_RINGING) call.answer(VideoProfile.STATE_AUDIO_ONLY)
            DECLINE -> if (call.state == Call.STATE_RINGING) call.reject(false, null)
            END -> if (call.state != Call.STATE_DISCONNECTED) call.disconnect()
            SILENCE -> if (call.state == Call.STATE_RINGING) try { context.getSystemService(TelecomManager::class.java)?.silenceRinger() } catch (_: SecurityException) { }
            MUTE -> if (CallSession.foreground() === call) CallSession.service?.toggleMute()
            SPEAKER -> if (CallSession.foreground() === call) CallSession.service?.toggleSpeaker()
        }
    }

    companion object {
        const val EXTRA_CALL_TOKEN = "com.goreecloud.dialer.extra.CALL_TOKEN"
        const val ANSWER = "com.goreecloud.dialer.action.ANSWER"
        const val DECLINE = "com.goreecloud.dialer.action.DECLINE"
        const val END = "com.goreecloud.dialer.action.END"
        const val SILENCE = "com.goreecloud.dialer.action.SILENCE"
        const val MUTE = "com.goreecloud.dialer.action.MUTE"
        const val SPEAKER = "com.goreecloud.dialer.action.SPEAKER"
        const val TRY_DONE = "com.goreecloud.dialer.action.TRY_DONE"
        const val MISSED_SEEN = "com.goreecloud.dialer.action.MISSED_SEEN"
        const val MISSED_AGAIN = "com.goreecloud.dialer.action.MISSED_AGAIN"
    }
}
