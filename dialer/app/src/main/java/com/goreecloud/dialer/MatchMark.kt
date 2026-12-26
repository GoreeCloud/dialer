package com.goreecloud.dialer

/** Which characters of a name or number the typed keypad digits stand for, so they can be shown. */
internal object MatchMark {
    fun name(typed: String, name: String): IntRange? {
        val wanted = digits(typed)
        if (wanted.isEmpty()) return null
        val keys = name.mapIndexedNotNull { index, char -> PhoneMatcher.t9(char.toString()).firstOrNull()?.let { it to index } }
        val hits = (0..keys.size - wanted.length).filter { start -> wanted.indices.all { keys[start + it].first == wanted[it] } }
        // The start of a word is what a person means. Otherwise the first place that fits.
        val start = hits.firstOrNull { keys[it].second == 0 || !name[keys[it].second - 1].isLetterOrDigit() } ?: hits.firstOrNull() ?: return null
        return keys[start].second..keys[start + wanted.length - 1].second
    }

    fun number(typed: String, number: String): IntRange? {
        val wanted = digits(typed)
        if (wanted.isEmpty()) return null
        val keys = number.mapIndexedNotNull { index, char -> char.takeIf { it in '0'..'9' }?.let { it to index } }
        val start = (0..keys.size - wanted.length).firstOrNull { start -> wanted.indices.all { keys[start + it].first == wanted[it] } } ?: return null
        return keys[start].second..keys[start + wanted.length - 1].second
    }

    private fun digits(typed: String) = typed.filter { it in '0'..'9' }
}
