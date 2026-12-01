package com.goreecloud.dialer

import android.annotation.SuppressLint
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager

/** Only enabled, Android-reported cellular accounts. No subscription IDs or numbers persisted. */
internal data class SimChoice(val handle: PhoneAccountHandle, val label: String)

internal sealed interface SimLookup {
    data class Available(val choices: List<SimChoice>) : SimLookup
    data object Denied : SimLookup
    data object Unavailable : SimLookup
}

internal object SimAccounts {
    @SuppressLint("MissingPermission") // Activity gates optional account-detail permissions.
    fun lookup(telecom: TelecomManager): SimLookup = try {
        SimLookup.Available(telecom.callCapablePhoneAccounts.distinct().mapNotNull { handle ->
            val account = telecom.getPhoneAccount(handle) ?: return@mapNotNull null
            if (!account.isEnabled || !account.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) ||
                !account.supportsUriScheme(PhoneAccount.SCHEME_TEL)) return@mapNotNull null
            SimChoice(handle, account.label?.toString()?.trim()?.take(80).orEmpty().ifBlank { "Cellular account" })
        }.mapIndexed { index, choice -> choice.copy(label = "${index + 1}. ${choice.label}") })
    } catch (_: SecurityException) {
        SimLookup.Denied
    } catch (_: RuntimeException) {
        SimLookup.Unavailable
    }

    @SuppressLint("MissingPermission")
    fun voicemail(telecom: TelecomManager, handle: PhoneAccountHandle): String? =
        runCatching { telecom.getVoiceMailNumber(handle)?.let(PhoneMatcher::cleanNumber) }.getOrNull()
}
