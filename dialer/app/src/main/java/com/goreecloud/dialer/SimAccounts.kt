package com.goreecloud.dialer

import android.annotation.SuppressLint
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager

/** Only enabled, Android-reported cellular accounts. No subscription IDs or numbers persisted. */
internal data class SimChoice(val handle: PhoneAccountHandle, val label: String)

internal object SimAccounts {
    @SuppressLint("MissingPermission") // Activity gates optional READ_PHONE_STATE; failures return no options.
    fun available(telecom: TelecomManager): List<SimChoice> = runCatching {
        telecom.callCapablePhoneAccounts.distinct().mapNotNull { handle ->
            val account = telecom.getPhoneAccount(handle) ?: return@mapNotNull null
            if (!account.isEnabled || !account.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) ||
                !account.supportsUriScheme(PhoneAccount.SCHEME_TEL)) return@mapNotNull null
            SimChoice(handle, account.label?.toString()?.trim()?.take(80).orEmpty().ifBlank { "Cellular account" })
        }.mapIndexed { index, choice -> choice.copy(label = "${index + 1}. ${choice.label}") }
    }.getOrDefault(emptyList())

    @SuppressLint("MissingPermission")
    fun voicemail(telecom: TelecomManager, handle: PhoneAccountHandle): String? =
        runCatching { telecom.getVoiceMailNumber(handle)?.let(PhoneMatcher::cleanNumber) }.getOrNull()
}
