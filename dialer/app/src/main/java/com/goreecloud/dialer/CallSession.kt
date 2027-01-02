package com.goreecloud.dialer

import android.os.Handler
import android.os.Looper
import android.telecom.Call
import java.util.IdentityHashMap

/** Android Telecom owns the calls; this process only maintains live UI references. */
object CallSession {
    private val handler = Handler(Looper.getMainLooper())
    private val calls = mutableListOf<Call>()
    private val tokens = LiveCallTokens<Call>()
    private val callbacks = IdentityHashMap<Call, Call.Callback>()
    private val listeners = mutableSetOf<() -> Unit>()
    var service: PhoneInCallService? = null
        private set

    /** The call screen is open and in front. A banner would only cover it. */
    var onScreen = false
        set(value) { if (field != value) { field = value; service?.refreshNotification() } }

    fun bind(value: PhoneInCallService) {
        if (service === value) return
        if (service != null) {
            // Telecom can replace a service instance while the previous one
            // is still tearing down. Drop its stale call references and
            // notification tokens; Android will deliver the new service's
            // active calls through onCallAdded with fresh tokens.
            service = null
            clear()
        }
        service = value
        changed()
    }

    fun unbind(value: PhoneInCallService) {
        // Android may recreate InCallService before an old instance finishes
        // teardown. Never let a stale service clear a newer service's calls.
        if (service !== value) return
        service = null
        clear()
    }
    fun add(owner: PhoneInCallService, call: Call) {
        // A superseded service may still receive queued Telecom events.
        if (service !== owner) return
        if (calls.none { it === call }) {
            calls.add(call)
            val token = tokens.register(call)
            val callback = object : Call.Callback() {
                private fun current() = service === owner && tokens.isCurrent(call, token)
                override fun onStateChanged(call: Call, state: Int) { if (current()) changed() }
                override fun onDetailsChanged(call: Call, details: Call.Details) { if (current()) changed() }
                override fun onCallDestroyed(call: Call) { if (current()) remove(owner, call) }
                override fun onChildrenChanged(call: Call, children: MutableList<Call>?) { if (current()) changed() }
            }
            callbacks[call] = callback
            call.registerCallback(callback, handler)
        }
        changed()
    }
    fun remove(owner: PhoneInCallService, call: Call) {
        if (service !== owner) return
        // onCallDestroyed and onCallRemoved can both report this same call.
        val index = calls.indexOfFirst { it === call }
        if (index < 0) return
        calls.removeAt(index)
        tokens.remove(call)
        callbacks.remove(call)?.let { call.unregisterCallback(it) }
        changed()
    }
    private fun clear() {
        val previous = callbacks.entries.map { it.key to it.value }
        calls.clear()
        tokens.clear()
        callbacks.clear()
        previous.forEach { (call, callback) -> call.unregisterCallback(callback) }
        changed()
    }

    fun observe(listener: () -> Unit) { listeners.add(listener) }
    fun stopObserving(listener: () -> Unit) { listeners.remove(listener) }
    fun all(): List<Call> = calls.toList()

    /** A stale or replayed notification action must never act on another call. */
    fun token(call: Call): String? = tokens.token(call)
    fun callForToken(token: String?): Call? =
        tokens.resolve(token)?.takeIf { match -> calls.any { it === match } }

    fun foreground(): Call? =
        calls.firstOrNull { it.state == Call.STATE_RINGING } ?:
        calls.firstOrNull { it.state == Call.STATE_ACTIVE } ?:
        calls.firstOrNull { it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING } ?:
        calls.firstOrNull { it.state == Call.STATE_HOLDING } ?:
        calls.firstOrNull()

    fun changed() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { changed() }
            return
        }
        CallerFaces.retain(calls.mapNotNull { tokens.token(it) }.toSet())
        listeners.toList().forEach { it() }
        service?.refreshNotification()
    }
}
