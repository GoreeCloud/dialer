package com.goreecloud.dialer

/** Display-only links. Require exact name and complete normalized number-set agreement. */
internal object ContactReconciliation {
    data class Profile(val name: String, val numbers: List<String>)
    private data class Key(val name: String, val numbers: Set<String>)
    private fun key(profile: Profile): Key? {
        val name = profile.name.trim()
        if (name.isEmpty() || profile.numbers.isEmpty()) return null
        val numbers = profile.numbers.map { SpeedDialPolicy.number(it) ?: return null }.toSet()
        return Key(name, numbers)
    }
    /** Maps remote profile position to Android contact ID only for unambiguous one-to-one links. */
    fun links(local: Map<Long, Profile>, remote: List<Profile>): Map<Int, Long> {
        val locals = local.entries.mapNotNull { (id, profile) -> key(profile)?.let { it to id } }
            .groupBy({ it.first }, { it.second })
        val remotes = remote.mapIndexedNotNull { i, profile -> key(profile)?.let { it to i } }
            .groupBy({ it.first }, { it.second })
        return remotes.mapNotNull { (key, indices) ->
            val id = locals[key]?.singleOrNull()
            if (id != null && indices.size == 1) indices.single() to id else null
        }.toMap()
    }
}
