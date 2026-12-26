package com.goreecloud.dialer

internal data class RadicaleBook(val id: String, val name: String)
internal data class RadicaleRead(val books: List<RadicaleBook>, val cards: List<RadicaleCard>)

/** Null means all discovered books; empty means no contact downloads. */
internal object RadicaleBookScope {
    fun select(books: List<RadicaleBook>, selected: Set<String>?): List<RadicaleBook> =
        if (selected == null) books else books.filter { it.id in selected }

    fun valid(user: String, ids: Set<String>): Boolean =
        RadicaleDirectory.validUser(user) && ids.size <= RadicaleDirectory.MAX_BOOKS && ids.all {
            runCatching {
                RadicaleOrigin.relativePath(user, it) == it && it != "/$user/" && it.endsWith("/")
            }.getOrDefault(false)
        }
}
