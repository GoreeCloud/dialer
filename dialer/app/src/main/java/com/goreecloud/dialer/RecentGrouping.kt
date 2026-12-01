package com.goreecloud.dialer

/** Group consecutive, same-kind, same-day visible numbers without merging hidden callers. */
internal object RecentGrouping {
    data class Key(val number: String, val type: Int, val day: String)
    fun <T> group(entries: List<T>, key: (T) -> Key?): List<List<T>> {
        val groups = mutableListOf<MutableList<T>>()
        var previous: Key? = null
        for (entry in entries) {
            val current = key(entry)
            if (current != null && current == previous && groups.isNotEmpty()) groups.last().add(entry)
            else groups.add(mutableListOf(entry))
            previous = current
        }
        return groups.map { it.toList() }
    }
}
