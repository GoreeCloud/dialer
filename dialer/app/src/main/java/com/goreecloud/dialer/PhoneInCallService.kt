package com.goreecloud.dialer

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.OutcomeReceiver
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import android.telecom.TelecomManager

/**
 * Default-dialer Telecom UI implementation.
 * Android's Telecom framework owns ringing/audio/SIM/emergency decisions.
 */
class PhoneInCallService : InCallService() {
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }

    /** API 34+ endpoint snapshots from Telecom; never synthesize endpoints. */
    var availableEndpoints: List<CallEndpoint> = emptyList()
        private set
    var selectedEndpoint: CallEndpoint? = null
        private set
    var mutedOnModernAndroid = false
        private set

    @android.annotation.TargetApi(34)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: MutableList<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        this.availableEndpoints = availableEndpoints.toList()
        CallSession.changed()
    }

    @android.annotation.TargetApi(34)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        selectedEndpoint = callEndpoint
        CallSession.changed()
    }

    @android.annotation.TargetApi(34)
    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        mutedOnModernAndroid = isMuted
        CallSession.changed()
    }

    @android.annotation.TargetApi(34)
    fun selectEndpoint(endpoint: CallEndpoint, onFailure: () -> Unit) {
        if (CallSession.service !== this) return
        if (endpoint !in availableEndpoints) {
            onFailure()
            return
        }
        requestCallEndpointChange(endpoint, mainExecutor,
            object : OutcomeReceiver<Void, CallEndpointException> {
                override fun onResult(result: Void?) {
                    if (CallSession.service === this@PhoneInCallService) CallSession.changed()
                }
                override fun onError(error: CallEndpointException) {
                    if (CallSession.service === this@PhoneInCallService) onFailure()
                }
            })
    }

    override fun onCreate() {
        super.onCreate()
        CallNotice.channels(this)
        CallSession.bind(this)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallSession.add(this, call)
        // While the phone is in use Android shows a banner. Filling the screen is the person's own choice.
        if (call.state == Call.STATE_RINGING && opensByItself()) startActivity(Intent(this, DialerActivity::class.java)
            .putExtra(DialerActivity.EXTRA_CALL_SCREEN, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    override fun onCallRemoved(call: Call) {
        CallSession.remove(this, call)
        super.onCallRemoved(call)
        Widgets.refreshMissed(this, wait = 2500)
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        CallSession.changed()
    }

    override fun onBringToForeground(showDialpad: Boolean) {
        super.onBringToForeground(showDialpad)
        if (CallSession.service !== this) return
        startActivity(Intent(this, DialerActivity::class.java)
            .putExtra(DialerActivity.EXTRA_CALL_SCREEN, true)
            .putExtra(DialerActivity.EXTRA_DTMF, showDialpad)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    override fun onDestroy() {
        // A replaced Telecom service must not cancel its successor's ongoing
        // notification. CallSession.unbind() applies the same owner guard.
        if (CallSession.service === this) takeDown()
        availableEndpoints = emptyList()
        selectedEndpoint = null
        CallSession.unbind(this)
        super.onDestroy()
    }

    private fun opensByItself(): Boolean = CallLook(this).fullWhenInUse &&
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false && getSystemService(PowerManager::class.java)?.isInteractive == true

    private fun takeDown() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        notifications.cancel(CallNotice.CALL_ID)
    }

    fun refreshNotification() {
        if (CallSession.service !== this) return
        val call = CallSession.foreground()
        if (call == null) { takeDown(); return }
        val ringing = call.state == Call.STATE_RINGING
        val token = CallSession.token(call) ?: return
        val face = callerFor(call, token, ringing)
        val look = CallLook(this)
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false
        val ground = when {
            face?.photo != null -> face.ground.toInt()
            face != null -> PersonTint.of(face.name).dark.toInt()
            locked && !look.showWhenLocked -> CallNotice.TEAL
            else -> CallNotice.GRAPHITE
        }
        val notice = CallNotice(ringing, face?.name,
            if (ringing) CallPresentation.from(face?.label).ifBlank { "Answer or decline" } else "Tap for call controls",
            face?.photo?.let { MissedNotice.round(it, null, PersonTint.Unknown, (72 * resources.displayMetrics.density).toInt()) }, ground,
            if (call.state == Call.STATE_ACTIVE) call.details?.connectTimeMillis ?: 0 else 0, extras(call, token, ringing, look), CallNotice.openCall(this),
            CallNotice.tell(this, CallActionReceiver.DECLINE, 11, token), CallNotice.tell(this, CallActionReceiver.ANSWER, 12, token), CallNotice.tell(this, CallActionReceiver.END, 13, token))
        // Android 14+ user/system may deny full-screen access; the ordinary notification stays.
        val fullScreen = Build.VERSION.SDK_INT < 34 || notifications.canUseFullScreenIntent()
        val covered = ringing && opensByItself()
        try {
            val built = notice.build(this, foreground = true, fullScreen = fullScreen, covered = covered)
            if (Build.VERSION.SDK_INT >= 29) startForeground(CallNotice.CALL_ID, built, ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL) else startForeground(CallNotice.CALL_ID, built)
        } catch (refused: RuntimeException) {
            android.util.Log.w("Dialer", "Android did not let the call keep its own notification: ${refused.javaClass.simpleName}")
            // A revoked permission, or a notification Android refuses, must never end the app during
            // a call. The call screen and Telecom keep working without it.
            try { notifications.notify(CallNotice.CALL_ID, notice.build(this, foreground = false, fullScreen = fullScreen, covered = covered)) }
            catch (_: RuntimeException) { android.util.Log.w("Dialer", "Android refused the call notification.") }
        }
    }

    private fun extras(call: Call, token: String, ringing: Boolean, look: CallLook): List<Notification.Action> {
        if (!ringing) return if (!look.callButtons || call.state != Call.STATE_ACTIVE) emptyList() else buildList {
            add(CallNotice.action(this@PhoneInCallService, if (muted()) R.drawable.call_mic_off else R.drawable.call_mic, if (muted()) "Unmute" else "Mute", CallNotice.tell(this@PhoneInCallService, CallActionReceiver.MUTE, 14, token)))
            speaker()?.let { on -> add(CallNotice.action(this@PhoneInCallService, R.drawable.call_volume, if (on) "Speaker off" else "Speaker", CallNotice.tell(this@PhoneInCallService, CallActionReceiver.SPEAKER, 15, token))) }
        }
        return when (look.extraButton) {
            ExtraButton.None -> emptyList()
            ExtraButton.Silence -> listOf(CallNotice.action(this, R.drawable.ui_bell_off, "Silence", CallNotice.tell(this, CallActionReceiver.SILENCE, 16, token)))
            ExtraButton.Message -> if (call.details?.handlePresentation != TelecomManager.PRESENTATION_ALLOWED || call.details?.handle?.schemeSpecificPart.isNullOrBlank()) emptyList()
                else listOf(CallNotice.action(this, R.drawable.ui_message, "Message", PendingIntent.getActivity(this, 17, Intent(this, CallMessageActivity::class.java)
                    .setData(Uri.parse("goreecloud-dialer://call-action/$token/17")).putExtra(CallActionReceiver.EXTRA_CALL_TOKEN, token)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)))
        }
    }

    private fun muted(): Boolean = if (Build.VERSION.SDK_INT >= 34) mutedOnModernAndroid else callAudioState?.isMuted ?: false

    /** Whether the loudspeaker is on, or null when Android has not said that there is one. */
    private fun speaker(): Boolean? = if (Build.VERSION.SDK_INT >= 34) {
        if (availableEndpoints.none { it.endpointType == CallEndpoint.TYPE_SPEAKER }) null else selectedEndpoint?.endpointType == CallEndpoint.TYPE_SPEAKER
    } else callAudioState?.let { if (it.supportedRouteMask and CallAudioState.ROUTE_SPEAKER == 0) null else it.route == CallAudioState.ROUTE_SPEAKER }

    fun toggleMute() { try { setMuted(!muted()); CallSession.changed() } catch (_: RuntimeException) { } }

    fun toggleSpeaker() {
        val on = speaker() ?: return
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                // Back to earbuds or a headset when there are any, and to the ear otherwise.
                val quiet = listOf(CallEndpoint.TYPE_BLUETOOTH, CallEndpoint.TYPE_WIRED_HEADSET, CallEndpoint.TYPE_EARPIECE)
                val next = if (!on) availableEndpoints.firstOrNull { it.endpointType == CallEndpoint.TYPE_SPEAKER }
                    else quiet.firstNotNullOfOrNull { type -> availableEndpoints.firstOrNull { it.endpointType == type } }
                next?.let { selectEndpoint(it) {} }
            } else {
                setAudioRoute(if (on) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
                CallSession.changed()
            }
        } catch (_: RuntimeException) { }
    }

    /** The saved contact on this call, or null when nobody may be named here. */
    private fun callerFor(call: Call, token: String, ringing: Boolean): CallerFace? {
        val shared = call.details?.handlePresentation == TelecomManager.PRESENTATION_ALLOWED
        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        if (shared && number.isNotBlank()) CallerFaces.request(this, token, number)
        val unlocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
        val named = CallPresentation.nameInNotification(unlocked, ringing, shared, CallLook(this).showWhenLocked)
        return CallerFaces.face(token)?.takeIf { named && it.name != null }
    }
}
