package com.goreecloud.dialer

/** Decides whether the Call button may name a person while only a part of their number, or of their name, was typed. */
internal object DialTarget {
    /** Short numbers that reach a service in some country. They are always called as typed. */
    private val services = setOf("000", "100", "101", "102", "103", "108", "110", "112", "113", "115", "117", "118", "119", "120", "122", "123", "190", "191", "192", "193", "988", "999")

    /**
     * [number] is the only number that fits [typed]. True when calling it is what somebody means. Everything that could be a
     * number of its own is left alone: emergency and service numbers, codes with star or pound, and complete local numbers.
     */
    fun means(typed: String, number: String, emergency: Boolean): Boolean {
        if (emergency || typed.any { it == '*' || it == '#' }) return false
        val digits = typed.filter(Char::isDigit)
        val whole = number.filter(Char::isDigit)
        return when {
            digits.length < 3 || whole.length < 7 -> false
            digits.length == 3 -> digits !in services && !digits.endsWith("11")
            digits.length == 7 || digits.length >= 10 -> whole.endsWith(digits) || digits.endsWith(whole)
            else -> true
        }
    }
}
