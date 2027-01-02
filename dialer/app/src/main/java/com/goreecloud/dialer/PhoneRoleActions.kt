package com.goreecloud.dialer

import android.annotation.SuppressLint
import android.content.Context
import android.telecom.TelecomManager

/** Telecom permits the default phone app to silence ringing without MODIFY_PHONE_STATE. */
internal object PhoneRoleActions {
    // Lint models the privileged permission, not Telecom's documented default-dialer
    // alternative. Check the role at the call site; Telecom still enforces it.
    @SuppressLint("MissingPermission")
    fun silenceRinger(context: Context): Boolean = try {
        val telecom = context.getSystemService(TelecomManager::class.java)
        if (telecom == null || telecom.defaultDialerPackage != context.packageName) false
        else {
            telecom.silenceRinger()
            true
        }
    } catch (_: SecurityException) {
        // The role may have been removed between the check and the request.
        false
    }

    // The Android API also explicitly allows its current default dialer to clear
    // the system missed-call notice; the receiver's privileged sender gate remains.
    @SuppressLint("MissingPermission")
    fun clearMissedCalls(context: Context) {
        try {
            val telecom = context.getSystemService(TelecomManager::class.java)
            if (telecom != null && telecom.defaultDialerPackage == context.packageName) {
                telecom.cancelMissedCallsNotification()
            }
        } catch (_: SecurityException) {
            // The role may have been withdrawn. Leave Android's notice unchanged.
        }
    }
}
