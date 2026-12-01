package com.goreecloud.dialer

import android.app.role.RoleManager
import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager

/** Only silence explicitly selected incoming numbers. Never reject or hide calls. */
class LocalCallScreeningService : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        if (Build.VERSION.SDK_INT < 29) {
            respondToCall(details, CallResponse.Builder().build())
            return
        }
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) return
        val silence = runCatching {
            val roleHeld = getSystemService(RoleManager::class.java)
                ?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
            val store = LocalScreeningStore(this)
            val emergencyRelated = details.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) ||
                details.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)
            LocalScreeningPolicy.shouldSilence(
                enabled = roleHeld && store.enabled(),
                incoming = true,
                presentationAllowed = details.handlePresentation == TelecomManager.PRESENTATION_ALLOWED,
                emergencyRelated = emergencyRelated,
                telephoneHandle = details.handle?.scheme == "tel",
                raw = details.handle?.schemeSpecificPart,
                selected = store.numbers()
            )
        }.getOrDefault(false)
        respondToCall(details, CallResponse.Builder().setSilenceCall(silence).build())
    }
}
