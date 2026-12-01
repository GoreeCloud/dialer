package com.goreecloud.dialer

import android.app.role.RoleManager
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import android.telephony.TelephonyManager

/** Local exact-match policies; do not hide call history or notifications. */
class LocalCallScreeningService : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        if (Build.VERSION.SDK_INT < 29) {
            respondToCall(details, CallResponse.Builder().build())
            return
        }
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) return
        val decision = runCatching {
            val roleHeld = getSystemService(RoleManager::class.java)
                ?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
            val store = LocalScreeningStore(this)
            val emergencyRelated = details.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) ||
                details.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)
            val raw = details.handle?.schemeSpecificPart
            val emergencyCheckClear = if (store.rejectEnabled() && raw != null &&
                LocalScreeningPolicy.normalize(raw) in store.rejected()) {
                runCatching { getSystemService(TelephonyManager::class.java)?.isEmergencyNumber(raw) == false }.getOrDefault(false)
            } else false
            LocalScreeningPolicy.decide(
                enabled = roleHeld && store.enabled(),
                incoming = true,
                presentationAllowed = details.handlePresentation == TelecomManager.PRESENTATION_ALLOWED,
                emergencyRelated = emergencyRelated,
                telephoneHandle = details.handle?.scheme == "tel",
                raw = raw,
                selected = store.numbers(), allowed = store.allowed(), rejected = store.rejected(),
                rejectEnabled = store.rejectEnabled(), emergencyCheckClear = emergencyCheckClear
            )
        }.getOrDefault(ScreeningDecision.ALLOW)
        val response = CallResponse.Builder()
        when (decision) {
            ScreeningDecision.ALLOW -> Unit
            ScreeningDecision.SILENCE -> response.setSilenceCall(true)
            ScreeningDecision.REJECT -> response.setDisallowCall(true).setRejectCall(true)
                .setSkipCallLog(false).setSkipNotification(false)
        }
        respondToCall(details, response.build())
    }
}
