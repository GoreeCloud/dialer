package com.goreecloud.dialer

/** Display-only selection. No contact mutations, fuzzy merges or URL navigation. */
internal object RadicaleBrowser {
    fun matches(card: RadicaleCard, term: String): Boolean =
        listOf(card.name, card.nickname, card.organization, card.title, card.bookName)
            .plus(card.phones).plus(card.emails).any { it.contains(term, ignoreCase = true) }

    /** Keep conflicting profiles/photos distinct; identical records in one book may be collapsed. */
    fun unique(cards: List<RadicaleCard>): List<RadicaleCard> {
        val seen = mutableSetOf<Pair<RadicaleCard, String?>>()
        return cards.filter { card ->
            val photo = card.photo?.let {
                it.mime + ":" + java.util.Base64.getEncoder().encodeToString(
                    java.security.MessageDigest.getInstance("SHA-256").digest(it.bytes))
            }
            seen.add(card.copy(photo = null) to photo)
        }
    }

    fun visible(bookId: String?, card: RadicaleCard?): Boolean =
        when (bookId) {
            null -> true
            "" -> card == null
            else -> card?.bookId == bookId
        }
}
