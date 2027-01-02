package com.goreecloud.dialer

/** Picks the caller that Calls puts on top: the newest missed one that nobody has dealt with. */
internal object MissedFirst {
    data class Item(val key: String?, val missed: Boolean, val at: Long)
    /** Where the call is in the list, and how often this caller was missed since the last real contact. */
    data class Found(val index: Int, val count: Int)

    const val DAYS = 2L

    /**
     * [calls] are the newest first. A caller without a number, one in [quiet] and one that was called,
     * answered or declined since then are passed over. Old calls are left in the list below.
     */
    fun find(calls: List<Item>, now: Long, quiet: Set<String> = emptySet()): Found? = all(calls, now, quiet).firstOrNull()

    /** Everybody who still waits for a call back, the newest first. */
    fun all(calls: List<Item>, now: Long, quiet: Set<String> = emptySet()): List<Found> {
        val done = mutableSetOf<String>()
        val waiting = mutableListOf<Found>()
        for ((index, call) in calls.withIndex()) {
            if (now - call.at > DAYS * 24 * 60 * 60 * 1000) break
            val key = call.key ?: continue
            if (key in quiet || !done.add(key)) continue
            if (call.missed) waiting.add(Found(index, calls.drop(index).filter { it.key == key }.takeWhile { it.missed }.size))
        }
        return waiting
    }

    fun title(name: String, count: Int): String = when (count) {
        1 -> "$name called"
        2 -> "$name called twice"
        else -> "$name called $count times"
    }
}
